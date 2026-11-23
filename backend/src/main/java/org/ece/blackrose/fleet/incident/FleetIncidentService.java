package org.ece.blackrose.fleet.incident;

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
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.ListFilters;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.costshare.domain.CostShare;
import org.ece.blackrose.costshare.domain.CostShareTypes.Party;
import org.ece.blackrose.costshare.domain.CostShareTypes.SourceType;
import org.ece.blackrose.costshare.repository.CostShareRepositories.CostShareRepository;
import org.ece.blackrose.costshare.service.CostShareService;
import org.ece.blackrose.costshare.web.CostShareDtos.SaveCostSharesRequest;
import org.ece.blackrose.costshare.web.CostShareDtos.ShareLine;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpensePayer;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleDriverAssignment;
import org.ece.blackrose.fleet.domain.VehicleExpense;
import org.ece.blackrose.fleet.incident.FleetIncidentDtos.CreateIncidentRequest;
import org.ece.blackrose.fleet.incident.FleetIncidentDtos.DriverShareRequest;
import org.ece.blackrose.fleet.incident.FleetIncidentDtos.DriverSuggestionResponse;
import org.ece.blackrose.fleet.incident.FleetIncidentDtos.IncidentResponse;
import org.ece.blackrose.fleet.incident.IncidentTypes.IncidentType;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleDriverAssignmentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.service.VehicleExpenseService;
import org.ece.blackrose.fleet.web.FleetDtos.SaveVehicleExpenseRequest;
import org.ece.blackrose.organization.BranchFilter;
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
 * Ceza ve hasar/kaza kaydı (P7-B4, 7.8, 9.26). Olay bir araç masrafı üretir ({@link
 * VehicleExpenseService#create}, tür cezada FINE, kaza/hasarda REPAIR) ve ona bağlanır; finans
 * etkisi yalnız o masrafın yazımıdır. "Sürücüye yaz" masrafın pay takımına sürücü payı koyar
 * ({@link CostShareService#save}, sürücü carisine BORÇ, kaynak COST_SHARE); iptali payı ters
 * kayıtla kapatır. Olay iptali masrafı ters çevirir (paylar dahil). Ayrı defter yolu yoktur.
 */
@Service
public class FleetIncidentService {

  /** İndirimli ödeme gününe kaç gün kala günlük özete düşer. */
  public static final int DISCOUNT_REMINDER_DAYS = 3;

  private static final Map<String, String> SORTABLE =
      Map.of(
          "date", "incidentDate",
          "incidentDate", "incidentDate",
          "discountDeadline", "discountDeadline",
          "type", "type",
          "amount", "amount");

  /** Liste süzgeci; boş alanlar süzmez. */
  @Schema(name = "FleetIncidentListQuery")
  public record ListQuery(
      List<IncidentType> types,
      List<UUID> vehicleIds,
      List<UUID> driverIds,
      List<UUID> branchIds,
      Boolean paid,
      LocalDate from,
      LocalDate to,
      String search) {}

  /** Günlük özet satırı. */
  @Schema(name = "FleetIncidentDiscountReminder")
  public record DiscountReminder(
      String plate, IncidentType type, LocalDate deadline, String driverName) {}

  private final FleetIncidentRepository incidents;
  private final VehicleExpenseService expenses;
  private final CostShareService costShares;
  private final CostShareRepository shares;
  private final VehicleRepository vehicles;
  private final DriverRepository drivers;
  private final VehicleDriverAssignmentRepository assignments;
  private final BranchScopeService scope;
  private final TenantClock clock;

  @SuppressWarnings("java:S107")
  public FleetIncidentService(
      FleetIncidentRepository incidents,
      VehicleExpenseService expenses,
      CostShareService costShares,
      CostShareRepository shares,
      VehicleRepository vehicles,
      DriverRepository drivers,
      VehicleDriverAssignmentRepository assignments,
      BranchScopeService scope,
      TenantClock clock) {
    this.incidents = incidents;
    this.expenses = expenses;
    this.costShares = costShares;
    this.shares = shares;
    this.vehicles = vehicles;
    this.drivers = drivers;
    this.assignments = assignments;
    this.scope = scope;
    this.clock = clock;
  }

  // --- okuma

  @Transactional(readOnly = true)
  public Page<IncidentResponse> list(ListQuery query, Pageable pageable) {
    Page<FleetIncident> page =
        incidents.search(
            query.types(),
            query.vehicleIds(),
            query.driverIds(),
            scope.filter(null, query.branchIds()),
            query.paid(),
            query.from(),
            query.to(),
            ListFilters.likeTerm(query.search()),
            sorted(pageable));
    return new PageImpl<>(
        toResponses(page.getContent()), page.getPageable(), page.getTotalElements());
  }

  @Transactional(readOnly = true)
  public IncidentResponse get(UUID id) {
    return toResponse(visible(id));
  }

  /** O tarihteki araç–sürücü eşlemesi (gün dahil); birden çoksa en geç başlayan. */
  @Transactional(readOnly = true)
  public DriverSuggestionResponse suggestDriver(UUID vehicleId, LocalDate date) {
    Vehicle vehicle = vehicle(vehicleId);
    scope.requireVisible(vehicle.getBranchId());
    VehicleDriverAssignment match =
        assignments.overlappingByVehicle(vehicleId, date, date).stream()
            .max(Comparator.comparing(VehicleDriverAssignment::getValidFrom))
            .orElse(null);
    if (match == null) {
      return new DriverSuggestionResponse(vehicleId, date, null, null, null, null, null);
    }
    String name = drivers.findById(match.getDriverId()).map(Driver::getFullName).orElse(null);
    return new DriverSuggestionResponse(
        vehicleId,
        date,
        match.getDriverId(),
        name,
        match.getId(),
        match.getValidFrom(),
        match.getValidTo());
  }

  /** Günlük özet: ödenmemiş, indirimli ödeme günü bugün ile 3 gün sonrası arasında olanlar. */
  @Transactional(readOnly = true)
  public List<DiscountReminder> discountReminders(LocalDate today, BranchFilter filter) {
    List<FleetIncident> due =
        incidents.discountDue(
            today,
            today.plusDays(DISCOUNT_REMINDER_DAYS),
            filter.allBranches(),
            filter.branchIds());
    Map<UUID, String> plates = plates(due);
    Map<UUID, String> names = driverNames(due);
    return due.stream()
        .map(
            i ->
                new DiscountReminder(
                    plates.get(i.getVehicleId()),
                    i.getType(),
                    i.getDiscountDeadline(),
                    i.getDriverId() == null ? null : names.get(i.getDriverId())))
        .toList();
  }

  // --- yazım

  /**
   * Olayı kaydeder: önce araç masrafı (ödeyene göre cari/kasa yazımı, sürücü ve belge no dahil),
   * sonra ona bağlı olay. Herhangi bir adım başarısızsa hiçbir şey yazılmaz.
   */
  @Transactional
  public IncidentResponse create(CreateIncidentRequest request) {
    scope.requireNew(request.branchId());
    if (request.discountDeadline() != null && request.discountDeadline().isBefore(request.date())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "DISCOUNT_DEADLINE_INVALID",
          "İndirimli ödeme son günü olay tarihinden önce olamaz.");
    }
    Vehicle vehicle = vehicle(request.vehicleId());
    VehicleExpense expense =
        expenses.create(
            vehicle.getId(),
            new SaveVehicleExpenseRequest(
                request.type().expenseKind(),
                request.date(),
                null,
                describe(request),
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
                request.paidBy(),
                request.driverId(),
                null,
                null,
                blankToNull(request.documentNo()),
                null,
                null,
                null,
                null));
    FleetIncident incident =
        new FleetIncident(
            expense.getCompanyId(),
            request.branchId(),
            new FleetIncident.Details(
                request.type(),
                request.date(),
                blankToNull(request.location()),
                vehicle.getId(),
                request.driverId(),
                request.money(),
                request.discountDeadline(),
                blankToNull(request.documentNo()),
                blankToNull(request.description())),
            expense.getId());
    // Kasadan ya da sürücü cebinden ödenen olay ödenmiş sayılır.
    if (expense.getPaidBy() == ExpensePayer.FUND || expense.getPaidBy() == ExpensePayer.DRIVER) {
      incident.markPaid(request.date());
    }
    return toResponse(incidents.save(incident));
  }

  /** Ödendi işareti; finans yazmaz (ödeme cari/kasa yolundan yapılır). Tekrarı etkisizdir. */
  @Transactional
  public IncidentResponse markPaid(UUID id, LocalDate date) {
    FleetIncident incident = active(id);
    incident.markPaid(date != null ? date : clock.today());
    return toResponse(incident);
  }

  /**
   * Sürücüye yaz: masrafın pay takımında sürücü payı {@code amount} (boşsa tamamı), kalan bize ait.
   * Masrafın diğer (müşteri/taşeron) payları korunur. Önceki takım ters kayıtla kapanır.
   */
  @Transactional
  public IncidentResponse assignToDriver(UUID id, DriverShareRequest request) {
    FleetIncident incident = active(id);
    if (incident.getDriverId() == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "INCIDENT_DRIVER_REQUIRED",
          "Sürücüye yazmak için olayda sürücü seçilmelidir.");
    }
    BigDecimal total = incident.getAmount();
    BigDecimal amount = request.amount() != null ? request.amount() : total;
    if (amount.compareTo(total) > 0) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "DRIVER_SHARE_EXCEEDS",
          "Sürücü payı olay tutarını aşamaz.");
    }
    List<ShareLine> lines = preserved(incident);
    lines.add(new ShareLine(Party.DRIVER, null, incident.getDriverId(), null, amount, null, null));
    lines.add(new ShareLine(Party.OURS, null, null, null, null, null, null));
    saveShares(incident, request.date(), lines);
    return toResponse(incident);
  }

  /** Sürücü payını ters kayıtla kapatır; diğer paylar korunur. Pay yoksa 409. */
  @Transactional
  public IncidentResponse cancelDriverShare(UUID id, LocalDate date) {
    FleetIncident incident = active(id);
    boolean hasDriver =
        shares.findActive(SourceType.VEHICLE_EXPENSE, incident.getVehicleExpenseId()).stream()
            .anyMatch(s -> s.getParty() == Party.DRIVER);
    if (!hasDriver) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "DRIVER_SHARE_NOT_FOUND", "Olayın sürücü payı yok.");
    }
    List<ShareLine> lines = preserved(incident);
    if (!lines.isEmpty()) {
      lines.add(new ShareLine(Party.OURS, null, null, null, null, null, null));
    }
    saveShares(incident, date, lines);
    return toResponse(incident);
  }

  /** Olay iptali: masraf (ve payları) ters kayıtla kapanır, olay REVERSED olur. */
  @Transactional
  public IncidentResponse reverse(UUID id, LocalDate date) {
    FleetIncident incident = active(id);
    LocalDate on = date != null ? date : clock.today();
    // Önce olay kapanır: masraf koruması (IncidentExpenseReverseGuard) etkin olayı arar.
    incident.reverse(on);
    incidents.flush();
    expenses.reverse(incident.getVehicleExpenseId(), on);
    return toResponse(incident);
  }

  // --- yardımcılar

  private void saveShares(FleetIncident incident, LocalDate date, List<ShareLine> lines) {
    costShares.save(
        new SaveCostSharesRequest(
            SourceType.VEHICLE_EXPENSE,
            incident.getVehicleExpenseId(),
            date != null ? date : clock.today(),
            lines));
  }

  /** Masrafın sürücü ve "bize ait" dışındaki geçerli payları, tutarlarıyla. */
  private List<ShareLine> preserved(FleetIncident incident) {
    List<ShareLine> lines = new ArrayList<>();
    for (CostShare share :
        shares.findActive(SourceType.VEHICLE_EXPENSE, incident.getVehicleExpenseId())) {
      if (share.getParty() == Party.DRIVER || share.getParty() == Party.OURS) {
        continue;
      }
      lines.add(
          new ShareLine(
              share.getParty(),
              share.getAccountId(),
              null,
              null,
              share.getMoney().amount(),
              share.getCarrierMode(),
              share.getOffsetCostId()));
    }
    return lines;
  }

  private FleetIncident visible(UUID id) {
    FleetIncident incident =
        incidents
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "INCIDENT_NOT_FOUND",
                        "Ceza/hasar kaydı bulunamadı."));
    scope.requireVisible(incident.getBranchId());
    return incident;
  }

  private FleetIncident active(UUID id) {
    FleetIncident incident = visible(id);
    if (!incident.isActive()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "INCIDENT_REVERSED", "İptal edilmiş kayıt değiştirilemez.");
    }
    return incident;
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
      orders.add(Sort.Order.desc("incidentDate"));
    }
    orders.add(Sort.Order.desc("id"));
    return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(orders));
  }

  private static String describe(CreateIncidentRequest request) {
    StringBuilder text = new StringBuilder(request.type().label());
    if (request.location() != null && !request.location().isBlank()) {
      text.append(" · ").append(request.location().trim());
    }
    if (request.description() != null && !request.description().isBlank()) {
      text.append(" · ").append(request.description().trim());
    }
    return text.length() > 500 ? text.substring(0, 500) : text.toString();
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private IncidentResponse toResponse(FleetIncident incident) {
    return toResponses(List.of(incident)).get(0);
  }

  private List<IncidentResponse> toResponses(List<FleetIncident> list) {
    Map<UUID, String> plates = plates(list);
    Map<UUID, String> names = driverNames(list);
    Map<UUID, CostShare> driverShares = new HashMap<>();
    Set<UUID> expenseIds = new HashSet<>();
    list.forEach(i -> expenseIds.add(i.getVehicleExpenseId()));
    if (!expenseIds.isEmpty()) {
      incidents.driverShares(expenseIds).forEach(s -> driverShares.put(s.getSourceId(), s));
    }
    LocalDate today = clock.today();
    return list.stream()
        .map(
            i -> {
              CostShare share = driverShares.get(i.getVehicleExpenseId());
              return new IncidentResponse(
                  i.getId(),
                  i.getType(),
                  i.getIncidentDate(),
                  i.getLocation(),
                  i.getVehicleId(),
                  plates.get(i.getVehicleId()),
                  i.getDriverId(),
                  i.getDriverId() == null ? null : names.get(i.getDriverId()),
                  FinancialMask.value(i.getMoney()),
                  i.getDiscountDeadline(),
                  dueSoon(i, today),
                  i.isPaid(),
                  i.getPaidOn(),
                  i.getDocumentNo(),
                  i.getDescription(),
                  i.getCompanyId(),
                  i.getBranchId(),
                  i.getVehicleExpenseId(),
                  i.getType().expenseKind(),
                  share == null ? null : share.getId(),
                  share == null ? null : FinancialMask.value(share.getMoney()),
                  i.getStatus(),
                  i.getReversedOn());
            })
        .toList();
  }

  static boolean dueSoon(FleetIncident incident, LocalDate today) {
    LocalDate deadline = incident.getDiscountDeadline();
    return incident.isActive()
        && !incident.isPaid()
        && deadline != null
        && !deadline.isBefore(today)
        && !deadline.isAfter(today.plusDays(DISCOUNT_REMINDER_DAYS));
  }

  private Map<UUID, String> plates(Collection<FleetIncident> list) {
    Set<UUID> ids = new HashSet<>();
    list.forEach(i -> ids.add(i.getVehicleId()));
    Map<UUID, String> plates = new HashMap<>();
    vehicles.findAllById(ids).forEach(v -> plates.put(v.getId(), v.getPlate()));
    return plates;
  }

  private Map<UUID, String> driverNames(Collection<FleetIncident> list) {
    Set<UUID> ids = new HashSet<>();
    list.stream().map(FleetIncident::getDriverId).filter(Objects::nonNull).forEach(ids::add);
    Map<UUID, String> names = new HashMap<>();
    drivers.findAllById(ids).forEach(d -> names.put(d.getId(), d.getFullName()));
    return names;
  }
}
