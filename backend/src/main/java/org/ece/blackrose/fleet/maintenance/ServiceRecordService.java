package org.ece.blackrose.fleet.maintenance;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.ListFilters;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleExpense;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.CreateServiceRequest;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.PartRequest;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.PartResponse;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.ServiceResponse;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.SuggestionResponse;
import org.ece.blackrose.fleet.maintenance.MaintenanceRepositories.ServiceRecordRepository;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.ServiceType;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.service.VehicleExpenseService;
import org.ece.blackrose.fleet.web.FleetDtos.SaveVehicleExpenseRequest;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Servis kaydı (P7-B5, 7.9/7.14). Kayıt bir araç masrafı üretir ({@link
 * VehicleExpenseService#create}; tür servis türünden, km ve sonraki bakım planı dahil) ve ona
 * bağlanır; finans etkisi yalnız o masrafın yazımıdır, km geçmişine masraf yolundan düşer. İptal
 * masrafı ters kayıtla kapatır. Ayrı defter yolu yoktur.
 */
@Service
public class ServiceRecordService {

  private static final Pageable FIRST = PageRequest.of(0, 1);

  private static final Map<String, String> SORTABLE =
      Map.of(
          "date", "serviceDate",
          "serviceDate", "serviceDate",
          "odometerKm", "odometerKm",
          "type", "type",
          "amount", "amount");

  /** Liste süzgeci; boş alanlar süzmez. */
  @Schema(name = "ServiceRecordListQuery")
  public record ListQuery(
      List<ServiceType> types,
      List<UUID> vehicleIds,
      List<UUID> branchIds,
      LocalDate from,
      LocalDate to,
      String search) {}

  private final ServiceRecordRepository services;
  private final VehicleExpenseService expenses;
  private final VehicleRepository vehicles;
  private final BranchScopeService scope;
  private final TenantClock clock;

  public ServiceRecordService(
      ServiceRecordRepository services,
      VehicleExpenseService expenses,
      VehicleRepository vehicles,
      BranchScopeService scope,
      TenantClock clock) {
    this.services = services;
    this.expenses = expenses;
    this.vehicles = vehicles;
    this.scope = scope;
    this.clock = clock;
  }

  // --- okuma

  @Transactional(readOnly = true)
  public Page<ServiceResponse> list(ListQuery query, Pageable pageable) {
    Page<ServiceRecord> page =
        services.search(
            query.types(),
            query.vehicleIds(),
            scope.filter(null, query.branchIds()),
            query.from(),
            query.to(),
            ListFilters.likeTerm(query.search()),
            sorted(pageable));
    Map<UUID, String> plates = plates(page.getContent());
    // Önceki periyodik bakım satır başına sorgu yerine sayfadaki araçlar için tek sorguyla.
    Map<UUID, List<ServiceRecord>> periodic = new HashMap<>();
    if (!page.isEmpty()) {
      Set<UUID> vehicleIds = new HashSet<>();
      page.forEach(s -> vehicleIds.add(s.getVehicleId()));
      services
          .periodicOf(vehicleIds)
          .forEach(p -> periodic.computeIfAbsent(p.getVehicleId(), k -> new ArrayList<>()).add(p));
    }
    return new PageImpl<>(
        page.getContent().stream()
            .map(
                s ->
                    toResponse(
                        s,
                        false,
                        List.of(),
                        plates,
                        previousIn(periodic.getOrDefault(s.getVehicleId(), List.of()), s)))
            .toList(),
        page.getPageable(),
        page.getTotalElements());
  }

  @Transactional(readOnly = true)
  public ServiceResponse get(UUID id) {
    return toResponse(visible(id), false, List.of());
  }

  /** Yeni servis formu önerisi: önceki periyodik bakım, aradaki km, sonraki bakım, garanti. */
  @Transactional(readOnly = true)
  public SuggestionResponse suggest(UUID vehicleId, BigDecimal km, LocalDate date) {
    Vehicle vehicle = vehicle(vehicleId);
    scope.requireVisible(vehicle.getBranchId());
    LocalDate on = date != null ? date : clock.today();
    ServiceRecord previous = previous(vehicleId, km);
    LocalDate warranty = MaintenanceRules.warrantyOrDefault(null, on);
    if (previous == null) {
      return new SuggestionResponse(null, null, null, null, null, warranty);
    }
    return new SuggestionResponse(
        previous.getId(),
        previous.getServiceDate(),
        previous.getOdometerKm(),
        km.subtract(previous.getOdometerKm()),
        MaintenanceRules.suggestNextKm(km, previous.getOdometerKm(), previous.getNextDueKm()),
        warranty);
  }

  // --- yazım

  /**
   * Servisi kaydeder: önce araç masrafı (ödeyene göre cari/kasa yazımı, km ve sonraki bakım planı
   * dahil), sonra ona bağlı servis kaydı. Herhangi bir adım başarısızsa hiçbir şey yazılmaz.
   */
  @Transactional
  public ServiceResponse create(CreateServiceRequest request) {
    scope.requireNew(request.branchId());
    validate(request);
    Vehicle vehicle = vehicle(request.vehicleId());
    List<ServiceRecord.Part> parts = parts(request);
    BigDecimal nextKm = request.nextDueKm();
    boolean suggested = false;
    if (nextKm == null && request.type() == ServiceType.PERIODIC_MAINTENANCE) {
      ServiceRecord previous = previous(vehicle.getId(), request.odometerKm());
      if (previous != null) {
        nextKm =
            MaintenanceRules.suggestNextKm(
                request.odometerKm(), previous.getOdometerKm(), previous.getNextDueKm());
        suggested = nextKm != null;
      }
    }
    VehicleExpense expense =
        expenses.create(
            vehicle.getId(),
            new SaveVehicleExpenseRequest(
                request.type().expenseKind(),
                request.date(),
                request.odometerKm(),
                describe(request),
                request.money(),
                request.branchId(),
                request.supplierAccountId(),
                request.fundAccountId(),
                request.exchangeRate(),
                null,
                null,
                null,
                request.nextDueDate(),
                nextKm,
                null,
                null,
                request.paidBy(),
                request.driverId(),
                null,
                null,
                blankToNull(request.documentNo()),
                null,
                null,
                null,
                null));
    ServiceRecord record =
        services.save(
            new ServiceRecord(
                expense.getCompanyId(),
                request.branchId(),
                new ServiceRecord.Details(
                    vehicle.getId(),
                    request.type(),
                    request.date(),
                    request.odometerKm(),
                    blankToNull(request.serviceName()),
                    request.money(),
                    nextKm,
                    request.nextDueDate(),
                    blankToNull(request.description())),
                parts,
                expense.getId()));
    return toResponse(record, suggested, expense.getWarnings());
  }

  /** İptal: bağlı masraf (ve payları) ters kayıtla kapanır, kayıt REVERSED olur. */
  @Transactional
  public ServiceResponse reverse(UUID id, LocalDate date) {
    ServiceRecord record = visible(id);
    if (!record.isActive()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "SERVICE_REVERSED", "İptal edilmiş servis kaydı değiştirilemez.");
    }
    LocalDate on = date != null ? date : clock.today();
    // Önce kayıt kapanır: masraf koruması (ServiceExpenseReverseGuard) etkin kaydı arar.
    record.reverse(on);
    services.flush();
    expenses.reverse(record.getVehicleExpenseId(), on);
    return toResponse(record, false, List.of());
  }

  // --- yardımcılar

  private void validate(CreateServiceRequest request) {
    if (request.date().isAfter(clock.today())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "SERVICE_DATE_FUTURE",
          "İleri tarihli servis kaydı girilemez.");
    }
    if (request.nextDueKm() != null && request.nextDueKm().compareTo(request.odometerKm()) <= 0) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "NEXT_DUE_KM_INVALID",
          "Sonraki bakım km'si servis km'sinden büyük olmalıdır.");
    }
    if (request.nextDueDate() != null && !request.nextDueDate().isAfter(request.date())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "NEXT_DUE_DATE_INVALID",
          "Sonraki bakım tarihi servis tarihinden sonra olmalıdır.");
    }
    BigDecimal partsTotal = BigDecimal.ZERO;
    for (PartRequest part : request.parts() == null ? List.<PartRequest>of() : request.parts()) {
      partsTotal = partsTotal.add(part.quantity().multiply(part.unitPrice()));
      if (part.warrantyUntil() != null && part.warrantyUntil().isBefore(request.date())) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "WARRANTY_DATE_INVALID",
            "Garanti bitişi servis tarihinden önce olamaz.");
      }
    }
    if (partsTotal.compareTo(request.money().amount()) > 0) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "PARTS_EXCEED_TOTAL",
          "Parça toplamı servis tutarını aşamaz.");
    }
  }

  private static List<ServiceRecord.Part> parts(CreateServiceRequest request) {
    if (request.parts() == null) {
      return List.of();
    }
    return request.parts().stream()
        .map(
            p ->
                new ServiceRecord.Part(
                    p.name().trim(),
                    p.quantity(),
                    p.unitPrice(),
                    MaintenanceRules.warrantyOrDefault(p.warrantyUntil(), request.date())))
        .toList();
  }

  private ServiceRecord previous(UUID vehicleId, BigDecimal km) {
    return services.previousPeriodic(vehicleId, km, FIRST).stream().findFirst().orElse(null);
  }

  private ServiceRecord visible(UUID id) {
    ServiceRecord record =
        services
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "SERVICE_NOT_FOUND", "Servis kaydı bulunamadı."));
    scope.requireVisible(record.getBranchId());
    return record;
  }

  private Vehicle vehicle(UUID id) {
    return vehicles
        .findById(id)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı."));
  }

  /** Beyaz listedeki alanlara göre sıralama; mali izni yoksa tutar sıralaması yok sayılır. */
  static Pageable sorted(Pageable pageable) {
    List<Sort.Order> orders = new ArrayList<>();
    for (Sort.Order order : pageable.getSort()) {
      String property = SORTABLE.get(order.getProperty());
      if (property == null || ("amount".equals(property) && !FinancialMask.visible())) {
        continue;
      }
      orders.add(new Sort.Order(order.getDirection(), property));
    }
    if (orders.isEmpty()) {
      orders.add(Sort.Order.desc("serviceDate"));
    }
    orders.add(Sort.Order.desc("id"));
    return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(orders));
  }

  private static String describe(CreateServiceRequest request) {
    StringBuilder text = new StringBuilder(request.type().label());
    if (request.serviceName() != null && !request.serviceName().isBlank()) {
      text.append(" · ").append(request.serviceName().trim());
    }
    if (request.description() != null && !request.description().isBlank()) {
      text.append(" · ").append(request.description().trim());
    }
    return text.length() > 500 ? text.substring(0, 500) : text.toString();
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private ServiceResponse toResponse(
      ServiceRecord record, boolean suggested, List<String> warnings) {
    // Önceki bakımdan bu yana km her servis türünde son periyodik bakıma göredir.
    return toResponse(
        record,
        suggested,
        warnings,
        plates(List.of(record)),
        previous(record.getVehicleId(), record.getOdometerKm()));
  }

  /** {@link #previous} ile aynı kural, aracın periyodik bakımları üzerinde bellekte. */
  static ServiceRecord previousIn(List<ServiceRecord> periodic, ServiceRecord record) {
    return periodic.stream()
        .filter(p -> p.getOdometerKm().compareTo(record.getOdometerKm()) < 0)
        .max(
            Comparator.comparing(ServiceRecord::getOdometerKm)
                .thenComparing(ServiceRecord::getServiceDate))
        .orElse(null);
  }

  private ServiceResponse toResponse(
      ServiceRecord record,
      boolean suggested,
      List<String> warnings,
      Map<UUID, String> plates,
      ServiceRecord previous) {
    LocalDate today = clock.today();
    List<PartResponse> parts =
        record.getParts().stream()
            .map(
                p ->
                    new PartResponse(
                        p.getName(),
                        p.getQuantity(),
                        FinancialMask.value(p.getUnitPrice()),
                        FinancialMask.value(p.total()),
                        p.getWarrantyUntil(),
                        !p.getWarrantyUntil().isBefore(today)))
            .toList();
    return new ServiceResponse(
        record.getId(),
        record.getVehicleId(),
        plates.get(record.getVehicleId()),
        record.getBranchId(),
        record.getCompanyId(),
        record.getType(),
        record.getServiceDate(),
        record.getOdometerKm(),
        previous == null ? null : previous.getOdometerKm(),
        previous == null ? null : record.getOdometerKm().subtract(previous.getOdometerKm()),
        record.getServiceName(),
        FinancialMask.value(record.getMoney()),
        record.getNextDueKm(),
        suggested,
        record.getNextDueDate(),
        record.getDescription(),
        parts,
        record.getVehicleExpenseId(),
        record.getType().expenseKind(),
        record.getStatus(),
        record.getReversedOn(),
        warnings);
  }

  private Map<UUID, String> plates(Collection<ServiceRecord> list) {
    Set<UUID> ids = new HashSet<>();
    list.forEach(s -> ids.add(s.getVehicleId()));
    Map<UUID, String> plates = new HashMap<>();
    vehicles.findAllById(ids).forEach(v -> plates.put(v.getId(), v.getPlate()));
    return plates;
  }
}
