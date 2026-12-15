package org.ece.blackrose.fleet.asset;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.ece.blackrose.common.ListFilters;
import org.ece.blackrose.common.completeness.CompletenessService;
import org.ece.blackrose.common.completeness.CompletenessTypes.MissingItem;
import org.ece.blackrose.common.completeness.CompletenessTypes.Subject;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.ece.blackrose.finance.service.AccountAccess;
import org.ece.blackrose.finance.service.CompanyIdentityRule;
import org.ece.blackrose.finance.service.LedgerDescriptions;
import org.ece.blackrose.finance.service.LedgerService;
import org.ece.blackrose.finance.service.LedgerService.Posting;
import org.ece.blackrose.fleet.asset.AssetDtos.AssetResponse;
import org.ece.blackrose.fleet.asset.AssetDtos.AssignAssetRequest;
import org.ece.blackrose.fleet.asset.AssetDtos.AssignmentResponse;
import org.ece.blackrose.fleet.asset.AssetDtos.CloseAssignmentRequest;
import org.ece.blackrose.fleet.asset.AssetDtos.ReverseDeductionRequest;
import org.ece.blackrose.fleet.asset.AssetDtos.SaveAssetRequest;
import org.ece.blackrose.fleet.asset.AssetRepositories.FleetAssetAssignmentRepository;
import org.ece.blackrose.fleet.asset.AssetRepositories.FleetAssetRepository;
import org.ece.blackrose.fleet.asset.AssetTypes.AssetStatus;
import org.ece.blackrose.fleet.asset.AssetTypes.AssignmentStatus;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.Branch;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyIdentityService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Demirbaş ve zimmet (P7-B7, 8.1–8.3). Zimmet adedi eldeki stoktan (toplam − etkin zimmetler)
 * verilir; seri numaralı kalem aynı anda tek yerdedir. Kapanış iade, kayıp ya da hurdadır; kayıp ve
 * hurda adedi toplam stoktan düşer. Stok yazımı kart satırı kilitlenerek yapılır. Kayıt silinmez:
 * kart pasife alınır, zimmet kapanır. Demirbaş değeri yalnız bilgidir; tek finans yazımı
 * kayıp/hurda kapanışında işaretlenen kesintinin sürücü carisine borcudur ({@link LedgerService},
 * kaynak {@code ASSET_LOSS}/zimmet; kapanış bir kez olduğundan tek kez).
 */
@Service
public class FleetAssetService {

  /** Araç/sürücü başına zimmet listesinin üst sınırı. */
  static final int PER_TARGET_LIMIT = 500;

  private static final Map<String, String> ASSET_SORTABLE =
      Map.of(
          "name", "name",
          "category", "category",
          "code", "code",
          "serialNo", "serialNo",
          "quantity", "quantity",
          "endDate", "endDate",
          "value", "valueAmount");

  private static final Map<String, String> ASSIGNMENT_SORTABLE =
      Map.of(
          "assignedOn", "assignedOn",
          "date", "assignedOn",
          "closedOn", "closedOn",
          "status", "status",
          "quantity", "quantity");

  /** Demirbaş liste süzgeci; boş alanlar süzmez. */
  @Schema(name = "FleetAssetListQuery")
  public record AssetQuery(
      List<String> categories,
      UUID companyId,
      List<UUID> branchIds,
      List<AssetStatus> statuses,
      Boolean assigned,
      String search) {}

  /** Tarihi yaklaşan ya da geçen demirbaş kalemi (günlük hatırlatma, uyarı merkezi). */
  public record AssetReminder(
      UUID id,
      UUID branchId,
      String name,
      String category,
      String serialNo,
      LocalDate endDate,
      boolean overdue) {}

  /** Kesintinin cari kaynak türü (zimmet başına tek kayıt). */
  static final String LOSS_SOURCE = "ASSET_LOSS";

  /** Araç masrafıyla birlikte açılan demirbaş ve zimmet kimlikleri. */
  public record AssetLink(UUID assetId, UUID assignmentId) {}

  /** Zimmet tutanağı PDF'i. */
  public record AssignmentSheet(String fileName, byte[] content) {}

  /** Zimmet liste süzgeci; boş alanlar süzmez. */
  @Schema(name = "FleetAssetAssignmentListQuery")
  public record AssignmentQuery(
      List<UUID> assetIds,
      List<UUID> vehicleIds,
      List<UUID> driverIds,
      List<AssignmentStatus> statuses,
      UUID companyId,
      List<UUID> branchIds,
      String search) {}

  private final FleetAssetRepository assets;
  private final FleetAssetAssignmentRepository assignments;
  private final VehicleRepository vehicles;
  private final DriverRepository drivers;
  private final BranchRepository branches;
  private final BranchScopeService scope;
  private final CompletenessService completeness;
  private final AuditService audit;
  private final LedgerService ledger;
  private final CompanyIdentityService identities;
  private final AccountAccess access;
  private final CompanyIdentityRule identityRule;

  @SuppressWarnings("java:S107")
  public FleetAssetService(
      FleetAssetRepository assets,
      FleetAssetAssignmentRepository assignments,
      VehicleRepository vehicles,
      DriverRepository drivers,
      BranchRepository branches,
      BranchScopeService scope,
      CompletenessService completeness,
      AuditService audit,
      LedgerService ledger,
      CompanyIdentityService identities,
      AccountAccess access,
      CompanyIdentityRule identityRule) {
    this.access = access;
    this.identityRule = identityRule;
    this.ledger = ledger;
    this.identities = identities;
    this.assets = assets;
    this.assignments = assignments;
    this.vehicles = vehicles;
    this.drivers = drivers;
    this.branches = branches;
    this.scope = scope;
    this.completeness = completeness;
    this.audit = audit;
  }

  // --- demirbaş

  @Transactional(readOnly = true)
  public Page<AssetResponse> list(AssetQuery query, Pageable pageable) {
    Page<FleetAsset> page =
        assets.search(
            query.categories(),
            scope.filter(query.companyId(), query.branchIds()),
            query.statuses(),
            query.assigned(),
            ListFilters.likeTerm(query.search()),
            sorted(pageable, ASSET_SORTABLE, Sort.Order.asc("name")));
    Map<UUID, Integer> assigned = assignedQuantities(page.getContent());
    return new PageImpl<>(
        page.getContent().stream()
            .map(a -> toResponse(a, assigned.getOrDefault(a.getId(), 0)))
            .toList(),
        page.getPageable(),
        page.getTotalElements());
  }

  /** Süzgeç seçenekleri: kapsamdaki kartların kategorileri (ada göre). */
  @Transactional(readOnly = true)
  public List<String> categories() {
    var filter = scope.filter(null, null);
    return assets.categories(filter.allBranches(), filter.branchIds());
  }

  @Transactional(readOnly = true)
  public AssetResponse get(UUID id) {
    return toResponse(visibleAsset(id));
  }

  @Transactional
  public AssetResponse create(SaveAssetRequest request) {
    scope.requireNew(request.branchId());
    UUID company = companyOf(request.branchId());
    FleetAsset.Details details = details(request, null);
    FleetAsset asset = assets.save(new FleetAsset(company, request.branchId(), details));
    return toResponse(asset, 0);
  }

  /**
   * Bir araca aynı adlı demirbaşın daha önce verilip verilmediğini döner (en yeni başta);
   * operatöre "daha önce şu tarihte şu kişiye zimmetlendi" uyarısı göstermek içindir.
   */
  @Transactional(readOnly = true)
  public List<AssignmentResponse> vehicleAssetHistory(UUID vehicleId, String assetName) {
    if (vehicleId == null || blankToNull(assetName) == null) {
      return List.of();
    }
    scope.requireVisible(vehicle(vehicleId).getBranchId());
    List<FleetAssetAssignment> rows =
        assignments.findVehicleHistoryByAssetName(vehicleId, assetName.trim());
    return rows.isEmpty() ? List.of() : toResponses(rows);
  }

  /**
   * Araç gideri kaydıyla tek işlemde demirbaş oluşturup araca (ve seçildiyse sürücüye) zimmetler.
   */
  @Transactional
  @SuppressWarnings("java:S107")
  public AssetLink createAndAssignForExpense(
      UUID companyId,
      UUID branchId,
      UUID vehicleId,
      UUID driverId,
      LocalDate date,
      Money value,
      String name,
      String category,
      String serialNo,
      Integer quantity,
      LocalDate endDate,
      String notes) {
    String cleanName = blankToNull(name);
    if (cleanName == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "ASSET_NAME_REQUIRED",
          "Zimmetlenecek ekipman / demirbaş adı zorunludur.");
    }
    int qty = quantity == null ? 1 : quantity;
    if (qty < 1) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "ASSET_QUANTITY_INVALID", "Adet en az 1 olmalıdır.");
    }
    String cleanCategory = blankToNull(category);
    String effectiveCategory = cleanCategory == null ? "Araç ekipmanı" : cleanCategory;
    String serial = blankToNull(serialNo);
    if (serial != null && qty > 1) {
      throw serialQuantity();
    }
    if (serial != null && assets.existsBySerialNoIgnoreCaseAndIdNot(serial, new UUID(0, 0))) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "ASSET_SERIAL_DUPLICATE",
          "Bu seri numarası başka bir demirbaşta kayıtlı.");
    }
    FleetAsset.Details assetDetails =
        new FleetAsset.Details(
            null,
            cleanName,
            effectiveCategory,
            serial,
            qty,
            value,
            endDate,
            blankToNull(notes));
    FleetAsset asset = assets.save(new FleetAsset(companyId, branchId, assetDetails));
    FleetAssetAssignment assignment =
        assignments.save(
            new FleetAssetAssignment(
                asset, vehicleId, driverId, qty, date, blankToNull(notes)));
    return new AssetLink(asset.getId(), assignment.getId());
  }

  /**
   * Araç gideri ters çevrildiğinde bağlı zimmeti iade olarak kapatır ve başka etkin zimmet yoksa
   * demirbaşı pasife alır.
   */
  @Transactional
  public void closeFromReversedExpense(UUID assignmentId, UUID assetId, LocalDate date) {
    if (assignmentId != null) {
      assignments
          .findById(assignmentId)
          .filter(FleetAssetAssignment::isActive)
          .ifPresent(
              a -> {
                LocalDate closeDate =
                    date != null && !date.isBefore(a.getAssignedOn()) ? date : a.getAssignedOn();
                a.close(AssignmentStatus.RETURNED, closeDate, "Araç gideri iptal edildi");
              });
      assignments.flush();
    }
    if (assetId != null && !assignments.existsByAssetIdAndStatus(assetId, AssignmentStatus.ACTIVE)) {
      assets
          .findById(assetId)
          .filter(FleetAsset::isActive)
          .ifPresent(FleetAsset::deactivate);
    }
  }

  /**
   * Kartı günceller. Adet etkin zimmetlerin altına inemez; zimmet görmüş kartın iş yeri değişmez
   * (zimmetler kartın şirket ve iş yerine bağlıdır).
   */
  @Transactional
  public AssetResponse update(UUID id, SaveAssetRequest request) {
    FleetAsset asset = lockedAsset(id);
    scope.requireForUpdate(request.branchId(), asset.getBranchId());
    FleetAsset.Details details = details(request, id);
    int assigned = assignedQuantity(id);
    if (details.quantity() < assigned) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "ASSET_QUANTITY_BELOW_ASSIGNED",
          "Adet zimmetteki adetten (" + assigned + ") az olamaz.");
    }
    if (!request.branchId().equals(asset.getBranchId())) {
      if (assignments.existsByAssetId(id)) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "ASSET_BRANCH_LOCKED",
            "Zimmet görmüş demirbaşın iş yeri değiştirilemez.");
      }
      asset.moveTo(companyOf(request.branchId()), request.branchId());
    }
    asset.apply(details);
    return toResponse(asset, assigned);
  }

  /** Kartı pasife alır (silme yok); etkin zimmeti olan kart alınamaz. */
  @Transactional
  public AssetResponse deactivate(UUID id) {
    FleetAsset asset = lockedAsset(id);
    if (assignments.existsByAssetIdAndStatus(id, AssignmentStatus.ACTIVE)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "ASSET_HAS_ACTIVE_ASSIGNMENTS",
          "Zimmette olan demirbaş pasife alınamaz; önce zimmetleri kapatın.");
    }
    if (asset.isActive()) {
      asset.deactivate();
      audit.record(AuditEvent.ASSET_DEACTIVATED, "ASSET:" + id, asset.getName());
    }
    return toResponse(asset, 0);
  }

  // --- zimmet

  @Transactional
  public AssignmentResponse assign(UUID assetId, AssignAssetRequest request) {
    FleetAsset asset = lockedAsset(assetId);
    if (!asset.isActive()) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY, "ASSET_INACTIVE", "Pasif demirbaş zimmetlenemez.");
    }
    if (request.vehicleId() == null && request.driverId() == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "ASSET_TARGET_REQUIRED", "Araç ya da sürücü seçin.");
    }
    if (request.vehicleId() != null) {
      scope.requireVisible(vehicle(request.vehicleId()).getBranchId());
    }
    if (request.driverId() != null) {
      scope.requireVisible(driver(request.driverId()).getBranchId());
    }
    int quantity = request.quantity() == null ? 1 : request.quantity();
    if (asset.isSerial()) {
      if (quantity != 1) {
        throw serialQuantity();
      }
      if (assignments.existsByAssetIdAndStatus(assetId, AssignmentStatus.ACTIVE)) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "ASSET_ALREADY_ASSIGNED",
            "Seri numaralı demirbaş zaten zimmette; önce mevcut zimmeti kapatın.");
      }
    }
    int available = asset.getQuantity() - assignedQuantity(assetId);
    if (quantity > available) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "ASSET_STOCK_INSUFFICIENT",
          "Eldeki adet yetersiz (eldeki: " + available + ").");
    }
    FleetAssetAssignment assignment =
        assignments.save(
            new FleetAssetAssignment(
                asset,
                request.vehicleId(),
                request.driverId(),
                quantity,
                request.date(),
                blankToNull(request.notes())));
    return toResponses(List.of(assignment)).get(0);
  }

  /** Kapanış: iade stoğa döner; kayıp ve hurda adedi toplam stoktan düşer (denetim olayı). */
  @Transactional
  public AssignmentResponse close(UUID id, CloseAssignmentRequest request) {
    // Zimmet satırı kilitli okunur: eşzamanlı ikinci kapanış ACTIVE denetimini kilit altında yapar
    // ve stok iki kez düşmez.
    FleetAssetAssignment assignment = visibleAssignment(id, true);
    if (request.outcome() == AssignmentStatus.ACTIVE) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "ASSET_CLOSURE_OUTCOME_INVALID",
          "Kapanış iade, kayıp ya da hurda olmalı.");
    }
    if (!assignment.isActive()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "ASSET_ASSIGNMENT_CLOSED", "Zimmet zaten kapanmış.");
    }
    if (request.date().isBefore(assignment.getAssignedOn())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "ASSET_CLOSURE_DATE_INVALID",
          "Kapanış tarihi zimmet tarihinden önce olamaz.");
    }
    Money deduction = deductionOf(request);
    boolean charge = Boolean.TRUE.equals(request.chargeDriver());
    Driver chargeable = charge ? chargeableDriver(assignment, deduction) : null;
    FleetAsset asset = assets.findForUpdate(assignment.getAssetId()).orElseThrow();
    assignment.close(
        request.outcome(), request.date(), blankToNull(request.note()), deduction, charge);
    if (request.outcome().writesOff()) {
      asset.writeOff(assignment.getQuantity());
      audit.record(
          AuditEvent.ASSET_WRITTEN_OFF,
          "ASSET_ASSIGNMENT:" + id,
          request.outcome().name()
              + " "
              + assignment.getQuantity()
              + (deduction == null
                  ? ""
                  : " deduction=" + deduction.amount() + " " + deduction.currency())
              + (charge ? " chargedToDriver" : ""));
    }
    if (chargeable != null) {
      ledger.post(
          new Posting(
              chargeable.getAccountId(),
              assignment.getBranchId(),
              Direction.DEBIT,
              deduction,
              request.date(),
              LedgerDescriptions.fit("Zimmet kaybı kesintisi: " + asset.getName()),
              LOSS_SOURCE,
              assignment.getId(),
              null));
    }
    assignments.flush();
    return toResponses(List.of(assignment)).get(0);
  }

  /**
   * Sürücü carisine yazılmış kayıp kesintisinin iptali (Paket 13 R-BE ORTA-2): kesinti silinmez,
   * {@link LedgerService#reverseSource} ters kaydı verilen tarihle yazılır; iptal tarihi ve gerekçe
   * zimmette saklanır, denetim {@code ASSET_DEDUCTION_REVERSED}. Tekrar çağrı olduğu gibi döner.
   * Sürücüye yazılmamış kesinti 409 {@code ASSET_DEDUCTION_NOT_CHARGED}; tarih kapanıştan önce 422.
   */
  @Transactional
  public AssignmentResponse reverseDeduction(UUID id, ReverseDeductionRequest request) {
    FleetAssetAssignment assignment = visibleAssignment(id, true);
    requireFinancialView();
    if (!assignment.isChargeDriver() || assignment.getDeduction() == null) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "ASSET_DEDUCTION_NOT_CHARGED",
          "Bu zimmette sürücü carisine yazılmış kesinti yok.");
    }
    if (assignment.getDeductionReversedOn() == null) {
      if (request.date().isBefore(assignment.getClosedOn())) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "ASSET_DEDUCTION_REVERSE_DATE_INVALID",
            "İptal tarihi kapanış tarihinden önce olamaz.");
      }
      String reason = blankToNull(request.reason());
      ledger.reverseSource(
          LOSS_SOURCE,
          id,
          request.date(),
          LedgerDescriptions.fit(
              "Zimmet kaybı kesintisi iptali" + (reason == null ? "" : ": " + reason)));
      assignment.reverseDeduction(request.date(), reason);
      Money deduction = assignment.getDeduction();
      audit.record(
          AuditEvent.ASSET_DEDUCTION_REVERSED,
          "ASSET_ASSIGNMENT:" + id,
          "date=" + request.date() + " " + deduction.amount() + " " + deduction.currency());
      assignments.flush();
    }
    return toResponses(List.of(assignment)).get(0);
  }

  private static void requireFinancialView() {
    if (!FinancialMask.visible()) {
      throw new BusinessException(
          HttpStatus.FORBIDDEN,
          "FINANCIAL_VIEW_REQUIRED",
          "Kesinti tutarı girmek için mali alanları görme izni gerekir.");
    }
  }

  /** Kesinti tutarı: yalnız kayıp/hurdada, mali izinle, sıfırdan büyük (iki hane). */
  private Money deductionOf(CloseAssignmentRequest request) {
    Money deduction = request.deduction();
    if (deduction == null) {
      if (Boolean.TRUE.equals(request.chargeDriver())) {
        throw chargeNeedsDeduction();
      }
      return null;
    }
    if (!request.outcome().writesOff()) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "ASSET_DEDUCTION_OUTCOME_INVALID",
          "Kesinti yalnız kayıp ya da hurda kapanışında girilir.");
    }
    requireFinancialView();
    BigDecimal amount = deduction.amount().setScale(2, RoundingMode.HALF_UP);
    if (amount.signum() <= 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "ASSET_DEDUCTION_INVALID",
          "Kesinti tutarı sıfırdan büyük olmalı.");
    }
    return new Money(amount, deduction.currency());
  }

  private static BusinessException chargeNeedsDeduction() {
    return new BusinessException(
        HttpStatus.UNPROCESSABLE_ENTITY,
        "ASSET_CHARGE_NEEDS_DEDUCTION",
        "Sürücüye yazılacak kesinti tutarı girilmeli.");
  }

  /** Borç yazılacak sürücü: zimmette sürücü ve sürücünün carisi olmalı. */
  private Driver chargeableDriver(FleetAssetAssignment assignment, Money deduction) {
    if (deduction == null) {
      throw chargeNeedsDeduction();
    }
    if (assignment.getDriverId() == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "ASSET_CHARGE_DRIVER_REQUIRED",
          "Kesinti sürücü carisine yazılacaksa zimmette sürücü olmalı.");
    }
    Driver driver = driver(assignment.getDriverId());
    if (driver.getAccountId() == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "DRIVER_ACCOUNT_MISSING",
          "Sürücünün carisi yok; sürücü kartını kaydedip yeniden deneyin.");
    }
    // Kesinti demirbaşın şirketi adına yazılır; sürücü başka şirketteyse cari kırılımı bozulur.
    if (driver.getBranchId() != null
        && !companyOf(driver.getBranchId()).equals(assignment.getCompanyId())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "DRIVER_COMPANY_MISMATCH",
          "Sürücü demirbaşın şirketinde çalışmıyor; kesinti sürücü carisine yazılamaz.");
    }
    // İş yeri boş sürücüde de cari kartın şirket kuralı denetlenir (R-BE ORTA-2; SEC-12.1-04
    // kilidi).
    identityRule.require(access.lockShared(driver.getAccountId()), assignment.getCompanyId());
    return driver;
  }

  /** Zimmet ve devir tutanağı (PDF): şirket başlığı, kalem, taraflar, kapanış ve imza alanları. */
  @Transactional(readOnly = true)
  public AssignmentSheet sheet(UUID id) {
    FleetAssetAssignment assignment = visibleAssignment(id);
    AssignmentResponse response = toResponses(List.of(assignment)).get(0);
    byte[] content = AssetAssignmentPdf.render(response, identities.of(assignment.getCompanyId()));
    return new AssignmentSheet(
        "zimmet-tutanagi-" + id.toString().substring(0, 8) + ".pdf", content);
  }

  /**
   * Günlük hatırlatma: etkin, stoğu olan kartlardan bitiş tarihi {@code today + days} içinde ya da
   * geçmiş olanlar (yangın tüpü, takograf kartı gibi). İş yeri kapsamı {@code filter} ile.
   */
  @Transactional(readOnly = true)
  public List<AssetReminder> reminders(LocalDate today, int days, BranchFilter filter) {
    return assets.dueBy(today.plusDays(days), filter.allBranches(), filter.branchIds()).stream()
        .map(
            a ->
                new AssetReminder(
                    a.getId(),
                    a.getBranchId(),
                    a.getName(),
                    a.getCategory(),
                    a.getSerialNo(),
                    a.getEndDate(),
                    a.getEndDate().isBefore(today)))
        .toList();
  }

  @Transactional(readOnly = true)
  public AssignmentResponse getAssignment(UUID id) {
    return toResponses(List.of(visibleAssignment(id))).get(0);
  }

  @Transactional(readOnly = true)
  public Page<AssignmentResponse> listAssignments(AssignmentQuery query, Pageable pageable) {
    Page<FleetAssetAssignment> page =
        assignments.search(
            query.assetIds(),
            query.vehicleIds(),
            query.driverIds(),
            query.statuses(),
            scope.filter(query.companyId(), query.branchIds()),
            ListFilters.likeTerm(query.search()),
            sorted(pageable, ASSIGNMENT_SORTABLE, Sort.Order.desc("assignedOn")));
    return new PageImpl<>(
        toResponses(page.getContent()), page.getPageable(), page.getTotalElements());
  }

  /** Aracın zimmetleri: açıklar önce, sonra en yeni. */
  @Transactional(readOnly = true)
  public List<AssignmentResponse> forVehicle(UUID vehicleId) {
    scope.requireVisible(vehicle(vehicleId).getBranchId());
    return perTarget(List.of(vehicleId), null);
  }

  /** Sürücünün zimmetleri: açıklar önce, sonra en yeni. */
  @Transactional(readOnly = true)
  public List<AssignmentResponse> forDriver(UUID driverId) {
    scope.requireVisible(driver(driverId).getBranchId());
    return perTarget(null, List.of(driverId));
  }

  private List<AssignmentResponse> perTarget(List<UUID> vehicleIds, List<UUID> driverIds) {
    Page<FleetAssetAssignment> page =
        assignments.search(
            null,
            vehicleIds,
            driverIds,
            null,
            scope.filter(null, null),
            "",
            PageRequest.of(0, PER_TARGET_LIMIT, Sort.by(Sort.Order.desc("assignedOn"))));
    List<FleetAssetAssignment> rows = new ArrayList<>(page.getContent());
    rows.sort(Comparator.comparing((FleetAssetAssignment x) -> !x.isActive()));
    return toResponses(rows);
  }

  // --- yardımcılar

  private FleetAsset.Details details(SaveAssetRequest request, UUID id) {
    String serial = blankToNull(request.serialNo());
    if (serial != null && request.quantity() > 1) {
      throw serialQuantity();
    }
    if (serial != null
        && assets.existsBySerialNoIgnoreCaseAndIdNot(serial, id == null ? new UUID(0, 0) : id)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "ASSET_SERIAL_DUPLICATE",
          "Bu seri numarası başka bir demirbaşta kayıtlı.");
    }
    if (request.value() != null && request.value().amount().signum() < 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "ASSET_VALUE_INVALID", "Değer eksi olamaz.");
    }
    return new FleetAsset.Details(
        blankToNull(request.code()),
        request.name().trim(),
        request.category().trim(),
        serial,
        request.quantity(),
        request.value(),
        request.endDate(),
        blankToNull(request.notes()));
  }

  private static BusinessException serialQuantity() {
    return new BusinessException(
        HttpStatus.UNPROCESSABLE_ENTITY,
        "ASSET_SERIAL_QUANTITY",
        "Seri numaralı demirbaşın adedi 1'dir.");
  }

  private UUID companyOf(UUID branchId) {
    return branches.findById(branchId).map(Branch::getCompanyId).orElseThrow();
  }

  private FleetAsset visibleAsset(UUID id) {
    FleetAsset asset = assets.findById(id).orElseThrow(FleetAssetService::assetNotFound);
    scope.requireVisible(asset.getBranchId());
    return asset;
  }

  private FleetAsset lockedAsset(UUID id) {
    FleetAsset asset = assets.findForUpdate(id).orElseThrow(FleetAssetService::assetNotFound);
    scope.requireVisible(asset.getBranchId());
    return asset;
  }

  private FleetAssetAssignment visibleAssignment(UUID id) {
    return visibleAssignment(id, false);
  }

  private FleetAssetAssignment visibleAssignment(UUID id, boolean forUpdate) {
    FleetAssetAssignment assignment =
        (forUpdate ? assignments.findForUpdate(id) : assignments.findById(id))
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "ASSET_ASSIGNMENT_NOT_FOUND",
                        "Zimmet kaydı bulunamadı."));
    scope.requireVisible(assignment.getBranchId());
    return assignment;
  }

  private static BusinessException assetNotFound() {
    return new BusinessException(HttpStatus.NOT_FOUND, "ASSET_NOT_FOUND", "Demirbaş bulunamadı.");
  }

  private Vehicle vehicle(UUID id) {
    return vehicles
        .findById(id)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı."));
  }

  private Driver driver(UUID id) {
    return drivers
        .findById(id)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı."));
  }

  private int assignedQuantity(UUID assetId) {
    return activeQuantities(List.of(assetId)).getOrDefault(assetId, 0);
  }

  private Map<UUID, Integer> assignedQuantities(List<FleetAsset> cards) {
    return activeQuantities(cards.stream().map(FleetAsset::getId).toList());
  }

  private Map<UUID, Integer> activeQuantities(Collection<UUID> ids) {
    Map<UUID, Integer> result = new HashMap<>();
    if (ids.isEmpty()) {
      return result;
    }
    for (Object[] row : assignments.activeQuantities(ids)) {
      result.put((UUID) row[0], ((Number) row[1]).intValue());
    }
    return result;
  }

  /** Beyaz listedeki alanlara göre sıralama; mali izni yoksa değer sıralaması yok sayılır. */
  static Pageable sorted(Pageable pageable, Map<String, String> sortable, Sort.Order fallback) {
    List<Sort.Order> orders = new ArrayList<>();
    for (Sort.Order order : pageable.getSort()) {
      String property = sortable.get(order.getProperty());
      if (property == null || ("valueAmount".equals(property) && !FinancialMask.visible())) {
        continue;
      }
      orders.add(new Sort.Order(order.getDirection(), property));
    }
    if (orders.isEmpty()) {
      orders.add(fallback);
    }
    orders.add(Sort.Order.desc("id"));
    return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(orders));
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private AssetResponse toResponse(FleetAsset asset) {
    return toResponse(asset, assignedQuantity(asset.getId()));
  }

  private static AssetResponse toResponse(FleetAsset asset, int assigned) {
    return new AssetResponse(
        asset.getId(),
        asset.getCode(),
        asset.getName(),
        asset.getCategory(),
        asset.getSerialNo(),
        asset.getQuantity(),
        assigned,
        Math.max(0, asset.getQuantity() - assigned),
        FinancialMask.value(asset.getValue()),
        asset.getEndDate(),
        asset.getNotes(),
        asset.getStatus(),
        asset.getCompanyId(),
        asset.getBranchId());
  }

  private List<AssignmentResponse> toResponses(List<FleetAssetAssignment> list) {
    if (list.isEmpty()) {
      return List.of();
    }
    Map<UUID, FleetAsset> cards =
        assets
            .findAllById(
                list.stream().map(FleetAssetAssignment::getAssetId).collect(Collectors.toSet()))
            .stream()
            .collect(Collectors.toMap(FleetAsset::getId, a -> a));
    Set<UUID> vehicleIds =
        list.stream()
            .map(FleetAssetAssignment::getVehicleId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    Map<UUID, String> plates =
        vehicles.findAllById(vehicleIds).stream()
            .collect(Collectors.toMap(Vehicle::getId, Vehicle::getPlate));
    Set<UUID> driverIds =
        list.stream()
            .map(FleetAssetAssignment::getDriverId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    Map<UUID, String> names =
        drivers.findAllById(driverIds).stream()
            .collect(Collectors.toMap(Driver::getId, Driver::getFullName));
    Map<UUID, List<MissingItem>> missing =
        completeness.missing(
            Subject.ASSET_ASSIGNMENT, list.stream().map(FleetAssetAssignment::getId).toList());
    return list.stream()
        .map(
            x -> {
              FleetAsset card = cards.get(x.getAssetId());
              return new AssignmentResponse(
                  x.getId(),
                  x.getAssetId(),
                  card == null ? null : card.getName(),
                  card == null ? null : card.getCategory(),
                  card == null ? null : card.getSerialNo(),
                  x.getQuantity(),
                  x.getVehicleId(),
                  x.getVehicleId() == null ? null : plates.get(x.getVehicleId()),
                  x.getDriverId(),
                  x.getDriverId() == null ? null : names.get(x.getDriverId()),
                  x.getAssignedOn(),
                  x.getNotes(),
                  x.getStatus(),
                  x.getClosedOn(),
                  x.getClosureNote(),
                  FinancialMask.value(x.getDeduction()),
                  x.isChargeDriver(),
                  x.getDeductionReversedOn(),
                  x.getCompanyId(),
                  x.getBranchId(),
                  missing.getOrDefault(x.getId(), List.of()));
            })
        .toList();
  }
}
