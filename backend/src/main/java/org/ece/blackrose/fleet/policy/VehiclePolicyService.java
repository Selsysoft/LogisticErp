package org.ece.blackrose.fleet.policy;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.fleet.domain.ComplianceDocument;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleExpense;
import org.ece.blackrose.fleet.policy.PolicyTypes.PolicyStatus;
import org.ece.blackrose.fleet.policy.VehiclePolicyDtos.CreatePolicyRequest;
import org.ece.blackrose.fleet.policy.VehiclePolicyDtos.PolicyResponse;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.service.FleetRegistryService;
import org.ece.blackrose.fleet.service.VehicleExpenseService;
import org.ece.blackrose.fleet.tour.FixedCostService;
import org.ece.blackrose.fleet.web.FleetDtos.SaveDocumentRequest;
import org.ece.blackrose.fleet.web.FleetDtos.SaveVehicleExpenseRequest;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Trafik sigortası, kasko ve MTV kaydı (P7-B6, 7.13). Kayıt ödeme tarihinde tek araç masrafı üretir
 * ({@link VehicleExpenseService#create}, tür OTHER; tedarikçi carisine borç ya da banka/kasadan
 * ödeme) ve ona bağlanır; ayrı defter yolu yoktur. Trafik sigortası ve kasko aracın ilgili
 * belgesini poliçe dönemiyle yeniler ({@link FleetRegistryService#addDocument}). İptal masrafı ters
 * kayıtla kapatır ve belgeyi kaldırır; fesih finans yazmaz.
 */
@Service
public class VehiclePolicyService {

  private final VehiclePolicyRepository policies;
  private final VehicleExpenseService expenses;
  private final FleetRegistryService registry;
  private final VehicleRepository vehicles;
  private final BranchScopeService scope;
  private final TenantClock clock;
  private final AuditService audit;
  private final FixedCostService fixedCosts;

  public VehiclePolicyService(
      VehiclePolicyRepository policies,
      VehicleExpenseService expenses,
      FleetRegistryService registry,
      VehicleRepository vehicles,
      BranchScopeService scope,
      TenantClock clock,
      AuditService audit,
      FixedCostService fixedCosts) {
    this.fixedCosts = fixedCosts;
    this.policies = policies;
    this.expenses = expenses;
    this.registry = registry;
    this.vehicles = vehicles;
    this.scope = scope;
    this.clock = clock;
    this.audit = audit;
  }

  /** Aracın kayıtları (iptal edilenler dahil), kullanıcının iş yerleriyle sınırlı. */
  @Transactional(readOnly = true)
  public List<PolicyResponse> list(UUID vehicleId) {
    Vehicle vehicle = vehicle(vehicleId);
    scope.requireVisible(vehicle.getBranchId());
    Set<UUID> allowed = scope.allowedOrNull();
    return policies.findByVehicleIdOrderByStartDateDescIdDesc(vehicleId).stream()
        .filter(p -> allowed == null || allowed.contains(p.getBranchId()))
        .map(p -> toResponse(p, vehicle))
        .toList();
  }

  /** Önce araç masrafı (tek cari/kasa yazımı), sonra belge ve kayıt; adım başarısızsa hiçbiri. */
  @Transactional
  public PolicyResponse create(UUID vehicleId, CreatePolicyRequest request) {
    scope.requireNew(request.branchId());
    if (request.endDate().isBefore(request.startDate())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "POLICY_DATES_INVALID",
          "Bitiş tarihi başlangıç tarihinden önce olamaz.");
    }
    String insurer = blankToNull(request.insurerName());
    if (request.type().insurance() && request.supplierAccountId() == null && insurer == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "POLICY_INSURER_REQUIRED",
          "Sigorta şirketi (cari ya da ad) girilmelidir.");
    }
    Vehicle vehicle = vehicle(vehicleId);
    String policyNo = blankToNull(request.policyNo());
    if (policies.activeDuplicateExists(
        vehicleId,
        request.type(),
        PolicyStatus.ACTIVE,
        policyNo == null ? "" : policyNo,
        request.startDate(),
        request.endDate())) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "POLICY_DUPLICATE",
          "Bu araçta aynı türde, aynı poliçe no ya da aynı dönemli etkin kayıt var.");
    }
    VehicleExpense expense =
        expenses.create(
            vehicleId,
            new SaveVehicleExpenseRequest(
                ExpenseKind.OTHER,
                request.paymentDate(),
                null,
                describe(request, policyNo, insurer),
                request.money(),
                request.branchId(),
                request.supplierAccountId(),
                request.fundAccountId(),
                request.exchangeRate(),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null));
    UUID documentId = null;
    if (request.type().documentType() != null) {
      ComplianceDocument document =
          registry.addDocument(
              SubjectType.VEHICLE,
              vehicleId,
              new SaveDocumentRequest(
                  request.type().documentType(), policyNo, request.startDate(), request.endDate()));
      documentId = document.getId();
    }
    VehiclePolicy policy =
        new VehiclePolicy(
            expense.getCompanyId(),
            request.branchId(),
            vehicleId,
            new VehiclePolicy.Details(
                request.type(),
                policyNo,
                insurer,
                request.supplierAccountId(),
                request.startDate(),
                request.endDate(),
                request.money(),
                request.paymentDate(),
                blankToNull(request.description())),
            expense.getTlAmount(),
            expense.getId(),
            documentId);
    VehiclePolicy saved = policies.save(policy);
    fixedCosts.syncPolicyCreated(
        saved.getId(),
        vehicleId,
        saved.getCompanyId(),
        request.type().name(),
        request.type().label() + (policyNo == null ? "" : " · " + policyNo),
        request.money(),
        request.startDate(),
        request.endDate());
    return toResponse(saved, vehicle);
  }

  /** Fesih: dağıtım bu günde durur; finans yazmaz. Gün dönem içinde olmalı. */
  @Transactional
  public PolicyResponse terminate(UUID id, LocalDate date) {
    VehiclePolicy policy = active(id);
    if (date.isBefore(policy.getStartDate()) || date.isAfter(policy.getEndDate())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "POLICY_TERMINATION_INVALID",
          "Fesih tarihi poliçe dönemi içinde olmalıdır.");
    }
    policy.terminate(date);
    fixedCosts.syncPolicyTerminated(policy.getId(), date);
    return toResponse(policy, vehicle(policy.getVehicleId()));
  }

  /** İptal: kayıt REVERSED, masraf ters kayıtla kapanır, yenilenen belge kaldırılır. */
  @Transactional
  public PolicyResponse reverse(UUID id, LocalDate date) {
    VehiclePolicy policy = active(id);
    LocalDate on = date != null ? date : clock.today();
    policy.reverse(on);
    fixedCosts.syncPolicyReversed(policy.getId());
    // Masraf koruması etkin kayda bakar; durum masraf iptalinden önce yazılır.
    policies.flush();
    expenses.reverse(policy.getVehicleExpenseId(), on);
    if (policy.getComplianceDocumentId() != null) {
      registry.deleteDocument(policy.getComplianceDocumentId());
    }
    audit.record(AuditEvent.EXPENSE_REVERSED, "VEHICLE_POLICY:" + id, "date=" + on);
    return toResponse(policy, vehicle(policy.getVehicleId()));
  }

  private VehiclePolicy active(UUID id) {
    VehiclePolicy policy =
        policies
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "POLICY_NOT_FOUND", "Poliçe kaydı bulunamadı."));
    scope.requireVisible(policy.getBranchId());
    if (!policy.isActive()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "POLICY_REVERSED", "İptal edilmiş kayıt değiştirilemez.");
    }
    return policy;
  }

  private Vehicle vehicle(UUID id) {
    return vehicles
        .findById(id)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı."));
  }

  private static String describe(CreatePolicyRequest request, String policyNo, String insurer) {
    StringBuilder text = new StringBuilder(request.type().label());
    if (policyNo != null) {
      text.append(" · ").append(policyNo);
    }
    if (insurer != null) {
      text.append(" · ").append(insurer);
    }
    text.append(" · ").append(request.startDate()).append("–").append(request.endDate());
    String note = blankToNull(request.description());
    if (note != null) {
      text.append(" · ").append(note);
    }
    return text.length() > 500 ? text.substring(0, 500) : text.toString();
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private static PolicyResponse toResponse(VehiclePolicy p, Vehicle vehicle) {
    return new PolicyResponse(
        p.getId(),
        p.getType(),
        p.getVehicleId(),
        vehicle.getPlate(),
        p.getPolicyNo(),
        p.getInsurerName(),
        p.getSupplierAccountId(),
        p.getStartDate(),
        p.getEndDate(),
        FinancialMask.value(p.getMoney()),
        FinancialMask.value(p.getTlAmount()),
        p.getPaymentDate(),
        p.getDescription(),
        p.getCompanyId(),
        p.getBranchId(),
        p.getVehicleExpenseId(),
        p.getComplianceDocumentId(),
        p.getTerminatedOn(),
        p.getStatus(),
        p.getReversedOn());
  }
}
