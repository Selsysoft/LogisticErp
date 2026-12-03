package org.ece.blackrose.fleet.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.alert.AlertService;
import org.ece.blackrose.common.completeness.CompletenessService;
import org.ece.blackrose.common.completeness.CompletenessTypes.MissingItem;
import org.ece.blackrose.common.completeness.CompletenessTypes.Subject;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.repository.ExpenseRepositories.ExpenseRepository;
import org.ece.blackrose.fleet.domain.ComplianceDocument;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.DriverDocument;
import org.ece.blackrose.fleet.domain.DriverLeaveTypes.LeaveStatus;
import org.ece.blackrose.fleet.domain.FleetSettings;
import org.ece.blackrose.fleet.domain.FleetTypes.Availability;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;
import org.ece.blackrose.fleet.domain.FleetTypes.DriverStatus;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleStatus;
import org.ece.blackrose.fleet.domain.PersonnelDocumentType;
import org.ece.blackrose.fleet.domain.ResourceBlock;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleExpense;
import org.ece.blackrose.fleet.repository.DriverLeaveRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.ComplianceDocumentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverDocumentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.FleetSettingsRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.PersonnelDocumentTypeRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.ResourceBlockRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleExpenseRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.repository.VehicleCostQuery;
import org.ece.blackrose.fleet.web.FleetDtos.AvailabilityResponse;
import org.ece.blackrose.fleet.web.FleetDtos.FuelConsumptionResponse;
import org.ece.blackrose.fleet.web.FleetDtos.FuelConsumptionRow;
import org.ece.blackrose.fleet.web.FleetDtos.ReminderResponse;
import org.ece.blackrose.fleet.web.FleetDtos.VehicleCostRow;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Hatırlatmalar, uygun kaynak sorgusu, yakıt tüketimi ve araç maliyeti. LIMITED kullanıcıda
 * listeler izinli iş yerleriyle sınırlıdır (şubesiz araç/sürücü görünür); sefer atamasındaki {@link
 * #check} kapsamdan bağımsızdır.
 */
@Service
public class FleetInsightService {

  private static final BigDecimal HUNDRED = new BigDecimal("100");
  private static final int RATIO_SCALE = 2;

  private final VehicleRepository vehicles;
  private final DriverRepository drivers;
  private final ComplianceDocumentRepository documents;
  private final ResourceBlockRepository blocks;
  private final VehicleExpenseRepository expenses;
  private final FleetSettingsRepository settings;
  private final List<ResourceBusyProvider> busyProviders;
  private final BranchScopeService scope;
  private final ExpenseRepository generalExpenses;
  private final PersonnelDocumentTypeRepository personnelTypes;
  private final DriverDocumentRepository driverDocuments;
  private final VehicleCostQuery costQuery;
  private final CompletenessService completeness;
  private final AlertService alerts;
  private final DriverLeaveRepository leaves;

  public FleetInsightService(
      VehicleRepository vehicles,
      DriverRepository drivers,
      ComplianceDocumentRepository documents,
      ResourceBlockRepository blocks,
      VehicleExpenseRepository expenses,
      FleetSettingsRepository settings,
      @Lazy List<ResourceBusyProvider> busyProviders,
      BranchScopeService scope,
      ExpenseRepository generalExpenses,
      PersonnelDocumentTypeRepository personnelTypes,
      DriverDocumentRepository driverDocuments,
      VehicleCostQuery costQuery,
      CompletenessService completeness,
      @Lazy AlertService alerts,
      DriverLeaveRepository leaves) {
    this.leaves = leaves;
    this.alerts = alerts;
    this.completeness = completeness;
    this.costQuery = costQuery;
    this.generalExpenses = generalExpenses;
    this.personnelTypes = personnelTypes;
    this.driverDocuments = driverDocuments;
    this.busyProviders = busyProviders;
    this.scope = scope;
    this.vehicles = vehicles;
    this.drivers = drivers;
    this.documents = documents;
    this.blocks = blocks;
    this.expenses = expenses;
    this.settings = settings;
  }

  /** Araç listesi satırlarının eksikleri (P5-B5); sayfa kimlikleri için tek sorgu. */
  @Transactional(readOnly = true)
  public Map<UUID, List<MissingItem>> vehicleMissing(Collection<Vehicle> list) {
    return completeness.missing(Subject.VEHICLE, list.stream().map(Vehicle::getId).toList());
  }

  /**
   * Filo hatırlatmaları; tek kaynak uyarı merkezidir (Paket 15 K4, {@link AlertService#reminders}).
   *
   * @param allowed izinli iş yerleri; {@code null} tüm iş yerleri (şubesiz araç/sürücü her zaman
   *     dahil)
   */
  @Transactional(readOnly = true)
  public List<ReminderResponse> reminders(LocalDate today, Integer days, Set<UUID> allowed) {
    return alerts.reminders(today, days, allowed);
  }

  /**
   * Dönem boyunca kaynağın durumunu verir. Belgeler dönem sonuna kadar geçerli olmalıdır. Belge
   * sorunu firma ayarına göre engeller veya uyarır; takvim kapatması ve kaynak durumu her zaman
   * engeller.
   */
  @Transactional(readOnly = true)
  public List<AvailabilityResponse> availability(
      SubjectType type, LocalDate from, LocalDate to, BigDecimal minTon) {
    if (to.isBefore(from)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_INVALID", "Bitiş tarihi başlangıçtan önce olamaz.");
    }
    return availability(type, from, to, minTon, AvailabilityContext.NONE);
  }

  /**
   * DA-19: bağlamlı uygunluk listesi (aday listeleri ve ekranlar). Onaylı izni dönemle kesişen
   * sürücü {@code LEAVE} ile kullanılamaz, bekleyen izin talebi {@code LEAVE_PENDING} uyarısıdır;
   * yurt dışı seferde ({@code foreignCountries} dolu) o ülkelerde zorunlu personel belgesi eksik ya
   * da süresi dolmuş sürücü {@code INTL_MISSING:<kod>} / {@code INTL_EXPIRED:<kod>} ile
   * kullanılamaz; {@code excludeLegId} etabın kendi ataması doluluğa sayılmaz.
   */
  @Transactional(readOnly = true)
  public List<AvailabilityResponse> availability(
      SubjectType type, LocalDate from, LocalDate to, BigDecimal minTon, AvailabilityContext ctx) {
    if (to.isBefore(from)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_INVALID", "Bitiş tarihi başlangıçtan önce olamaz.");
    }
    return availability(
        type,
        from,
        to,
        minTon,
        busyIds(type, from, to, ctx.excludeLegId()),
        scope.allowedOrNull(),
        ctx.foreignCountries(),
        true);
  }

  /**
   * Uygunluk bağlamı (DA-19).
   *
   * @param foreignCountries seferin TR dışı ülkeleri (ISO alfa-2); boşsa yurt içi
   * @param excludeLegId doluluğa sayılmayacak etap; {@code null} hiçbiri
   */
  public record AvailabilityContext(Set<String> foreignCountries, UUID excludeLegId) {
    public static final AvailabilityContext NONE = new AvailabilityContext(Set.of(), null);

    public AvailabilityContext {
      foreignCountries = foreignCountries == null ? Set.of() : Set.copyOf(foreignCountries);
    }

    /** Çıkış ve varış ülkesinden TR dışı olanlar; ülkeler aynıysa (yurt içi) ya da boşsa boş. */
    public static Set<String> foreignOf(String origin, String destination) {
      if (origin == null || destination == null || origin.equals(destination)) {
        return Set.of();
      }
      Set<String> result = new HashSet<>();
      for (String country : List.of(origin, destination)) {
        if (!"TR".equals(country)) {
          result.add(country);
        }
      }
      return result;
    }
  }

  private List<AvailabilityResponse> availability(
      SubjectType type,
      LocalDate from,
      LocalDate to,
      BigDecimal minTon,
      Set<UUID> busy,
      Set<UUID> allowed,
      Set<String> foreignCountries,
      boolean listing) {
    return type == SubjectType.VEHICLE
        ? vehicleAvailability(from, to, minTon, busy, allowed)
        : driverAvailability(from, to, busy, allowed, foreignCountries, listing);
  }

  private Set<UUID> busyIds(SubjectType type, LocalDate from, LocalDate to, UUID excludeLegId) {
    Set<UUID> busy = new HashSet<>();
    busyProviders.forEach(
        provider -> busy.addAll(provider.busyBetween(type, from, to, excludeLegId)));
    return busy;
  }

  /**
   * Atama yapılacak tek kaynak için aynı kuralı uygular. Gün içi çakışmayı atama saatleriyle
   * sevkiyat denetlediği için doluluk burada sayılmaz; gün bazlı sayılsa aynı gün iki kısa sefer
   * engellenirdi.
   */
  @Transactional(readOnly = true)
  public AvailabilityResponse check(SubjectType type, UUID id, LocalDate from, LocalDate to) {
    return check(type, id, from, to, Set.of());
  }

  /**
   * {@link #check(SubjectType, UUID, LocalDate, LocalDate)} yurt dışı belge kuralıyla (DA-19). İzin
   * burada engellemez: atama izinle çakışınca uyarı döner (P4b-B2b); aday listesi ise onaylı
   * izindeki sürücüyü "Kullanılamaz" gösterir.
   */
  @Transactional(readOnly = true)
  public AvailabilityResponse check(
      SubjectType type, UUID id, LocalDate from, LocalDate to, Set<String> foreignCountries) {
    return availability(type, from, to, null, Set.of(), null, foreignCountries, false).stream()
        .filter(row -> row.subjectId().equals(id))
        .findFirst()
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Kaynak bulunamadı."));
  }

  private List<AvailabilityResponse> vehicleAvailability(
      LocalDate from, LocalDate to, BigDecimal minTon, Set<UUID> busy, Set<UUID> allowed) {
    List<Vehicle> all =
        vehicles.findAll().stream()
            .filter(v -> visible(v.getBranchId(), allowed))
            .filter(
                v ->
                    minTon == null
                        || (v.getCapacityTon() != null
                            && v.getCapacityTon().compareTo(minTon) >= 0))
            .sorted(Comparator.comparing(Vehicle::getPlate))
            .toList();
    Map<UUID, List<ComplianceDocument>> docs =
        documentsOf(SubjectType.VEHICLE, all.stream().map(Vehicle::getId).toList());
    Set<UUID> blocked = blockedIds(SubjectType.VEHICLE, from, to);
    FleetSettings policy = currentSettings();
    return all.stream()
        .map(
            vehicle -> {
              List<String> hard = new ArrayList<>();
              if (vehicle.getStatus() != VehicleStatus.ACTIVE) {
                hard.add("STATUS:" + vehicle.getStatus());
              }
              if (busy.contains(vehicle.getId())) {
                hard.add("BUSY");
              }
              return evaluate(
                  new Candidate(SubjectType.VEHICLE, vehicle.getId(), vehicle.getPlate()),
                  hard,
                  docs.getOrDefault(vehicle.getId(), List.of()),
                  List.of(),
                  List.of(),
                  blocked,
                  to,
                  policy,
                  policy.requiredForVehicle(vehicle.getKind()));
            })
        .toList();
  }

  private List<AvailabilityResponse> driverAvailability(
      LocalDate from,
      LocalDate to,
      Set<UUID> busy,
      Set<UUID> allowed,
      Set<String> foreignCountries,
      boolean listing) {
    List<Driver> all =
        drivers.findAll().stream()
            .filter(driver -> driver.getStatus() != DriverStatus.LEFT)
            .filter(driver -> visible(driver.getBranchId(), allowed))
            .sorted(Comparator.comparing(Driver::getFullName))
            .toList();
    Map<UUID, List<ComplianceDocument>> docs =
        documentsOf(SubjectType.DRIVER, all.stream().map(Driver::getId).toList());
    Set<UUID> blocked = blockedIds(SubjectType.DRIVER, from, to);
    FleetSettings policy = currentSettings();
    Map<UUID, List<String>> personnel =
        policy.isPersonnelDocumentsRequired()
            ? personnelIssues(all.stream().map(Driver::getId).toList(), to)
            : Map.of();
    Set<UUID> onLeave =
        listing ? new HashSet<>(leaves.driversOnLeave(LeaveStatus.APPROVED, from, to)) : Set.of();
    Set<UUID> pendingLeave =
        listing ? new HashSet<>(leaves.driversOnLeave(LeaveStatus.SUBMITTED, from, to)) : Set.of();
    Map<UUID, List<String>> international =
        internationalIssues(all.stream().map(Driver::getId).toList(), to, foreignCountries);
    return all.stream()
        .map(
            driver -> {
              List<String> hard = new ArrayList<>();
              List<String> notices = new ArrayList<>();
              if (driver.getStatus() != DriverStatus.ACTIVE) {
                hard.add("STATUS:" + driver.getStatus());
              }
              if (busy.contains(driver.getId())) {
                hard.add("BUSY");
              }
              boolean statusLeave = driver.getStatus() == DriverStatus.ON_LEAVE;
              if (onLeave.contains(driver.getId()) && !statusLeave) {
                hard.add("LEAVE");
              } else if (pendingLeave.contains(driver.getId()) && !statusLeave) {
                notices.add("LEAVE_PENDING");
              }
              hard.addAll(international.getOrDefault(driver.getId(), List.of()));
              return evaluate(
                  new Candidate(SubjectType.DRIVER, driver.getId(), driver.getFullName()),
                  hard,
                  docs.getOrDefault(driver.getId(), List.of()),
                  personnel.getOrDefault(driver.getId(), List.of()),
                  notices,
                  blocked,
                  to,
                  policy,
                  policy.getRequiredDriverDocuments());
            })
        .toList();
  }

  /** Zorunlu olmayan bir belgenin (örneğin ADR) dönem sonuna kadar geçerliliğine bakar. */
  @Transactional(readOnly = true)
  public Optional<String> documentIssue(
      SubjectType type, UUID id, DocumentType docType, LocalDate validThrough) {
    LocalDate latest =
        documentsOf(type, List.of(id)).getOrDefault(id, List.of()).stream()
            .filter(document -> document.getDocType() == docType)
            .map(ComplianceDocument::getExpiresOn)
            .max(Comparator.naturalOrder())
            .orElse(null);
    if (latest == null) {
      return Optional.of("MISSING:" + docType);
    }
    return latest.isBefore(validThrough) ? Optional.of("EXPIRED:" + docType) : Optional.empty();
  }

  /**
   * {@link #documentIssue} işleminin toplu hâli: belge sorunu olan kaynakların kimliği → {@code
   * MISSING:<tip>} / {@code EXPIRED:<tip>}; sorunsuzlar haritada yoktur. Tek belge sorgusu.
   */
  @Transactional(readOnly = true)
  public Map<UUID, String> documentIssues(
      SubjectType type, Collection<UUID> ids, DocumentType docType, LocalDate validThrough) {
    Map<UUID, List<ComplianceDocument>> docs = documentsOf(type, List.copyOf(ids));
    Map<UUID, String> issues = new HashMap<>();
    for (UUID id : ids) {
      LocalDate latest =
          docs.getOrDefault(id, List.of()).stream()
              .filter(document -> document.getDocType() == docType)
              .map(ComplianceDocument::getExpiresOn)
              .max(Comparator.naturalOrder())
              .orElse(null);
      if (latest == null) {
        issues.put(id, "MISSING:" + docType);
      } else if (latest.isBefore(validThrough)) {
        issues.put(id, "EXPIRED:" + docType);
      }
    }
    return issues;
  }

  @Transactional(readOnly = true)
  public boolean blocksOnExpired() {
    return blockOnExpired();
  }

  /** Uygunluk satırının konusu. */
  private record Candidate(SubjectType type, UUID id, String name) {}

  /** {@code required}: konunun zorunlu belge kümesi (dorse kendi kümesini alır, Paket 15 K3). */
  private static AvailabilityResponse evaluate(
      Candidate subject,
      List<String> hardIssues,
      List<ComplianceDocument> docs,
      List<String> personnelIssues,
      List<String> notices,
      Set<UUID> blocked,
      LocalDate validThrough,
      FleetSettings policy,
      Set<DocumentType> required) {
    SubjectType type = subject.type();
    UUID id = subject.id();
    List<String> hard = new ArrayList<>(hardIssues);
    if (blocked.contains(id)) {
      hard.add("CALENDAR");
    }
    List<String> documentIssues = new ArrayList<>();
    Map<DocumentType, LocalDate> latest = new EnumMap<>(DocumentType.class);
    for (ComplianceDocument document : docs) {
      latest.merge(document.getDocType(), document.getExpiresOn(), (a, b) -> a.isAfter(b) ? a : b);
    }
    required.stream()
        .sorted()
        .forEach(
            docType -> {
              LocalDate expires = latest.get(docType);
              if (expires == null) {
                documentIssues.add("MISSING:" + docType);
              } else if (expires.isBefore(validThrough)) {
                documentIssues.add("EXPIRED:" + docType);
              }
            });
    documentIssues.addAll(personnelIssues);
    List<String> issues = new ArrayList<>(hard);
    issues.addAll(documentIssues);
    issues.addAll(notices);
    Availability availability;
    if (!hard.isEmpty() || (policy.isBlockOnExpired() && !documentIssues.isEmpty())) {
      availability = Availability.BLOCKED;
    } else {
      // Bekleyen izin gibi bilgi notları belge politikasından bağımsız yalnız uyarıdır (DA-19).
      availability =
          documentIssues.isEmpty() && notices.isEmpty()
              ? Availability.AVAILABLE
              : Availability.WARNING;
    }
    return new AvailabilityResponse(type, id, subject.name(), availability, issues);
  }

  /**
   * Tam dolumdan tam doluma tüketim (P7-B1): iki tam dolum arasındaki km ile aradaki kısmi dolumlar
   * ("depo dolmadı") dahil sonraki tam dolumun litresinden hesaplanır; kısmi dolum satırında oran
   * boştur. İlk tam dolumdan önceki kısmi dolumlar sayılmaz; km'siz kayıt hesaba girmez.
   * Ortalamanın firma ayarındaki eşik (%, varsayılan 25) üstü anomali sayılır.
   */
  @Transactional(readOnly = true)
  public FuelConsumptionResponse fuelConsumption(UUID vehicleId) {
    vehicles.findById(vehicleId).ifPresent(vehicle -> scope.requireVisible(vehicle.getBranchId()));
    List<VehicleExpense> fuel =
        expenses
            .findByVehicleIdAndKindOrderByOdometerKmAscExpenseDateAsc(vehicleId, ExpenseKind.FUEL)
            .stream()
            .filter(expense -> expense.getOdometerKm() != null && expense.getLiters() != null)
            .toList();
    BigDecimal[] distances = new BigDecimal[fuel.size()];
    BigDecimal[] liters = new BigDecimal[fuel.size()];
    BigDecimal totalLiters = BigDecimal.ZERO;
    BigDecimal totalKm = BigDecimal.ZERO;
    BigDecimal anchorKm = null;
    BigDecimal pending = BigDecimal.ZERO;
    for (int i = 0; i < fuel.size(); i++) {
      VehicleExpense current = fuel.get(i);
      if (anchorKm == null) {
        if (!current.isPartialFill()) {
          anchorKm = current.getOdometerKm();
        }
        continue;
      }
      pending = pending.add(current.getLiters());
      if (current.isPartialFill()) {
        continue;
      }
      BigDecimal distance = current.getOdometerKm().subtract(anchorKm);
      distances[i] = distance;
      liters[i] = pending;
      if (distance.signum() > 0) {
        totalLiters = totalLiters.add(pending);
        totalKm = totalKm.add(distance);
      }
      anchorKm = current.getOdometerKm();
      pending = BigDecimal.ZERO;
    }
    BigDecimal average = per100(totalLiters, totalKm);
    BigDecimal threshold =
        average == null
            ? null
            : average.multiply(
                BigDecimal.ONE.add(
                    currentSettings()
                        .getFuelAnomalyPct()
                        .divide(HUNDRED, 4, RoundingMode.HALF_UP)));
    List<FuelConsumptionRow> rows = new ArrayList<>();
    for (int i = 0; i < fuel.size(); i++) {
      VehicleExpense current = fuel.get(i);
      BigDecimal distance = distances[i];
      BigDecimal rate =
          distance == null || distance.signum() <= 0 ? null : per100(liters[i], distance);
      boolean anomaly = rate != null && threshold != null && rate.compareTo(threshold) > 0;
      rows.add(
          new FuelConsumptionRow(
              current.getId(),
              current.getExpenseDate(),
              current.getOdometerKm(),
              current.getLiters(),
              distance,
              rate,
              anomaly,
              current.isPartialFill()));
    }
    return new FuelConsumptionResponse(vehicleId, average, rows);
  }

  /**
   * Araç başına maliyet. Tutarlar her kayıtta sabitlenen TL karşılığından, KDV ayrıştırılmışsa net
   * olarak toplanır. P4b-B4: etap aracı üzerinden sefer giderleri ve onaylı sürücü masrafları da
   * maliyettir (aynı masraf bir kez); müşteriden/taşerondan/sürücüden geri kazanılan ayrı
   * sütunlardadır, brüt maliyetten düşmez (karar 35). LIMITED kullanıcıda yalnız izinli iş
   * yerlerinde yazılmış giderler sayılır.
   */
  @Transactional(readOnly = true)
  public List<VehicleCostRow> vehicleCosts(LocalDate from, LocalDate to) {
    Set<UUID> allowed = scope.allowedOrNull();
    Map<UUID, List<VehicleExpense>> byVehicle =
        expenses.findByExpenseDateBetween(from, to).stream()
            .filter(expense -> allowed == null || allowed.contains(expense.getBranchId()))
            .collect(Collectors.groupingBy(VehicleExpense::getVehicleId));
    // 12.8 OK-12.8-12: araç bağlamlı kayıtlı masraf (KDV hariç net TL) "Genel masraf" olarak.
    Map<UUID, BigDecimal> general = new HashMap<>();
    for (Object[] row :
        generalExpenses.netTlByVehicle(
            from,
            to,
            allowed == null,
            allowed == null || allowed.isEmpty() ? List.of(BranchFilter.NONE) : allowed)) {
      UUID vehicleId = row[0] instanceof UUID id ? id : UUID.fromString(row[0].toString());
      general.merge(
          vehicleId,
          row[1] instanceof BigDecimal d ? d : new BigDecimal(row[1].toString()),
          BigDecimal::add);
    }
    Map<UUID, VehicleCostQuery.Extra> extras =
        costQuery.extras(
            from,
            to,
            allowed == null,
            allowed == null || allowed.isEmpty() ? List.of(BranchFilter.NONE) : allowed);
    Map<UUID, Vehicle> vehicleById = byId(vehicles.findAll(), Vehicle::getId);
    Set<UUID> vehicleIds = new HashSet<>(byVehicle.keySet());
    vehicleIds.addAll(general.keySet());
    vehicleIds.addAll(extras.keySet());
    List<VehicleCostRow> rows = new ArrayList<>();
    for (UUID vehicleId : vehicleIds) {
      Vehicle vehicle = vehicleById.get(vehicleId);
      if (vehicle != null) {
        rows.add(
            costRow(
                vehicle,
                byVehicle.getOrDefault(vehicleId, List.of()),
                general.getOrDefault(vehicleId, BigDecimal.ZERO),
                extras.getOrDefault(vehicleId, NO_EXTRA)));
      }
    }
    rows.sort(Comparator.comparing(VehicleCostRow::plate));
    return rows;
  }

  private static final VehicleCostQuery.Extra NO_EXTRA =
      new VehicleCostQuery.Extra(
          BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

  /** Masrafın TL karşılığı; KDV ayrıştırıldıysa (net_amount) net oranında. */
  static BigDecimal netTl(VehicleExpense expense) {
    BigDecimal amount = expense.getMoney().amount();
    if (expense.getNetAmount() == null || amount.signum() == 0) {
      return expense.getTlAmount();
    }
    return expense
        .getTlAmount()
        .multiply(expense.getNetAmount())
        .divide(amount, 2, RoundingMode.HALF_UP);
  }

  private static VehicleCostRow costRow(
      Vehicle vehicle,
      List<VehicleExpense> list,
      BigDecimal generalExpense,
      VehicleCostQuery.Extra extra) {
    Map<ExpenseKind, BigDecimal> totals = new EnumMap<>(ExpenseKind.class);
    BigDecimal total = generalExpense.add(extra.tripCostTl()).add(extra.driverExpenseTl());
    for (VehicleExpense expense : list) {
      BigDecimal tl = netTl(expense);
      totals.merge(expense.getKind(), tl, BigDecimal::add);
      total = total.add(tl);
    }
    List<VehicleExpense> fuel =
        list.stream()
            .filter(e -> e.getKind() == ExpenseKind.FUEL)
            .filter(e -> e.getOdometerKm() != null && e.getLiters() != null)
            .sorted(Comparator.comparing(VehicleExpense::getOdometerKm))
            .toList();
    BigDecimal liters = BigDecimal.ZERO;
    BigDecimal distance = BigDecimal.ZERO;
    if (fuel.size() > 1) {
      distance = fuel.get(fuel.size() - 1).getOdometerKm().subtract(fuel.get(0).getOdometerKm());
      for (int i = 1; i < fuel.size(); i++) {
        liters = liters.add(fuel.get(i).getLiters());
      }
    }
    BigDecimal costPerKm =
        distance.signum() > 0 ? total.divide(distance, RATIO_SCALE, RoundingMode.HALF_UP) : null;
    return new VehicleCostRow(
        vehicle.getId(),
        vehicle.getPlate(),
        totals.getOrDefault(ExpenseKind.MAINTENANCE, BigDecimal.ZERO),
        totals.getOrDefault(ExpenseKind.REPAIR, BigDecimal.ZERO),
        totals.getOrDefault(ExpenseKind.TIRE, BigDecimal.ZERO),
        totals.getOrDefault(ExpenseKind.FUEL, BigDecimal.ZERO),
        generalExpense,
        total,
        liters,
        distance,
        per100(liters, distance),
        costPerKm,
        extra.tripCostTl(),
        extra.driverExpenseTl(),
        extra.customerRecoveredTl(),
        extra.carrierRecoveredTl(),
        extra.driverRecoveredTl());
  }

  private static BigDecimal per100(BigDecimal liters, BigDecimal km) {
    return km.signum() <= 0
        ? null
        : liters.multiply(HUNDRED).divide(km, RATIO_SCALE, RoundingMode.HALF_UP);
  }

  private boolean blockOnExpired() {
    return currentSettings().isBlockOnExpired();
  }

  private FleetSettings currentSettings() {
    return settings.findById(FleetSettings.SINGLETON_ID).orElseThrow();
  }

  /**
   * Firma ayarı açıksa etkin ve zorunlu personel belge tiplerinden (P2) sürücünün dönem sonuna
   * kadar geçerli belgesi olmayanlar: hiç belge yoksa {@code MISSING:<kod>}, yalnız süresi dolmuşsa
   * {@code EXPIRED:<kod>}. Süresiz belge her zaman geçerlidir.
   */
  /**
   * DA-19: seferin ülkelerinde zorunlu personel belge tipleri için eksik/süresi dolmuş belge; firma
   * belge politikasından bağımsız olarak atamayı engeller.
   */
  private Map<UUID, List<String>> internationalIssues(
      List<UUID> driverIds, LocalDate validThrough, Set<String> foreignCountries) {
    if (driverIds.isEmpty() || foreignCountries.isEmpty()) {
      return Map.of();
    }
    List<PersonnelDocumentType> required =
        personnelTypes.findByActiveTrueOrderByNameAsc().stream()
            .filter(type -> type.requiredFor(foreignCountries))
            .toList();
    if (required.isEmpty()) {
      return Map.of();
    }
    Map<UUID, List<DriverDocument>> byDriver =
        driverDocuments.findByDriverIdIn(driverIds).stream()
            .collect(Collectors.groupingBy(DriverDocument::getDriverId));
    Map<UUID, List<String>> result = new HashMap<>();
    for (UUID driverId : driverIds) {
      List<DriverDocument> own = byDriver.getOrDefault(driverId, List.of());
      List<String> issues = new ArrayList<>();
      for (PersonnelDocumentType type : required) {
        List<DriverDocument> ofType =
            own.stream().filter(d -> d.getDocumentTypeId().equals(type.getId())).toList();
        if (ofType.isEmpty()) {
          issues.add("INTL_MISSING:" + type.getCode());
        } else if (ofType.stream()
            .noneMatch(d -> d.getExpiresOn() == null || !d.getExpiresOn().isBefore(validThrough))) {
          issues.add("INTL_EXPIRED:" + type.getCode());
        }
      }
      if (!issues.isEmpty()) {
        result.put(driverId, issues);
      }
    }
    return result;
  }

  private Map<UUID, List<String>> personnelIssues(List<UUID> driverIds, LocalDate validThrough) {
    if (driverIds.isEmpty()) {
      return Map.of();
    }
    List<PersonnelDocumentType> required =
        personnelTypes.findByActiveTrueOrderByNameAsc().stream()
            .filter(PersonnelDocumentType::isRequired)
            .toList();
    if (required.isEmpty()) {
      return Map.of();
    }
    Map<UUID, List<DriverDocument>> byDriver =
        driverDocuments.findByDriverIdIn(driverIds).stream()
            .collect(Collectors.groupingBy(DriverDocument::getDriverId));
    Map<UUID, List<String>> result = new HashMap<>();
    for (UUID driverId : driverIds) {
      List<DriverDocument> own = byDriver.getOrDefault(driverId, List.of());
      List<String> issues = new ArrayList<>();
      for (PersonnelDocumentType type : required) {
        List<DriverDocument> ofType =
            own.stream().filter(d -> d.getDocumentTypeId().equals(type.getId())).toList();
        if (ofType.isEmpty()) {
          issues.add("MISSING:" + type.getCode());
        } else if (ofType.stream()
            .noneMatch(d -> d.getExpiresOn() == null || !d.getExpiresOn().isBefore(validThrough))) {
          issues.add("EXPIRED:" + type.getCode());
        }
      }
      result.put(driverId, issues);
    }
    return result;
  }

  private Map<UUID, List<ComplianceDocument>> documentsOf(SubjectType type, List<UUID> ids) {
    if (ids.isEmpty()) {
      return Map.of();
    }
    return documents.findBySubjectTypeAndSubjectIdIn(type, ids).stream()
        .collect(Collectors.groupingBy(ComplianceDocument::getSubjectId));
  }

  private Set<UUID> blockedIds(SubjectType type, LocalDate from, LocalDate to) {
    return blocks.overlapping(type, from, to).stream()
        .map(ResourceBlock::getSubjectId)
        .collect(Collectors.toSet());
  }

  /** Şubesiz kayıt her kullanıcıya görünür; {@code allowed == null} tüm iş yerleri. */
  private static boolean visible(UUID branchId, Set<UUID> allowed) {
    return allowed == null || branchId == null || allowed.contains(branchId);
  }

  private static <T> Map<UUID, T> byId(List<T> items, Function<T, UUID> id) {
    Map<UUID, T> map = new HashMap<>();
    items.forEach(item -> map.put(id.apply(item), item));
    return map;
  }
}
