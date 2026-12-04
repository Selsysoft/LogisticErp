package org.ece.blackrose.fleet.tour;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.fleet.domain.FleetSettings;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.FleetSettingsRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.tour.TourDtos.FixedCostReconciliationResponse;
import org.ece.blackrose.fleet.tour.TourDtos.FixedCostReconciliationRow;
import org.ece.blackrose.fleet.tour.TourRepositories.FixedCostDefinitionRepository;
import org.ece.blackrose.fleet.tour.TourRepositories.VehicleTourFixedShareRepository;
import org.ece.blackrose.fleet.tour.TourRepositories.VehicleTourRepository;
import org.ece.blackrose.fleet.tour.TourSheetCalculator.ShareInput;
import org.ece.blackrose.fleet.tour.TourSheetCalculator.ShareResult;
import org.ece.blackrose.fleet.tour.TourSheetService.Purchase;
import org.ece.blackrose.fleet.tour.TourSheetService.RawShare;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostAllocation;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostPeriod;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostScope;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Araç-ay sabit gider mutabakatı (K12b; 14 §7). Satır başına çekici:
 *
 * <ul>
 *   <li><b>F</b> (ayın sabit gideri): tanımın aylık karşılığı (YIL ÷ 12, AY aynen) × ayda geçerli
 *       gün ÷ ayın günü, tür başına tek pay; TUR dönemli tanımda turlara yazılanın kendisi (aylık
 *       karşılığı yoktur, boşta maliyeti olmaz). Ay sonu kuruyla (ay bitmediyse bugün).
 *   <li><b>Y</b> (turlara yazılan): turun payı × gün(tur ∩ ay) ÷ gün(tur). Kapalı turda kapanış
 *       anlık görüntüsü, açık turda filo ayarındaki yöntemle hesap; tur bitiş kuruyla.
 *   <li><b>Tursuz seferlere</b> (DA-22, 2026-12-04): F − Y artıysa ve aracın o ay tura bağlı
 *       olmayan seferi varsa kalan o seferlere gelir ağırlığıyla dağıtılır ve sefer kârına {@code
 *       FIXED_SHARE} olarak girer ({@link #idleGroups}); satır burada aynı tutarı gösterir.
 *   <li>Fark = F − Y − tursuz seferlere (boşta ya da eksik/fazla yüklenmiş), boş gün = ayın turla
 *       kaplanmayan günü, kullanım % = tur günü ÷ ayın günü.
 * </ul>
 *
 * <p><b>Kapsam kararı:</b> yalnız çekicinin araç tanımları, kiracı geneli (TENANT) tanımlar ve
 * varsayılan amortisman. TENANT tanımı <i>araç başına</i> sayılır, aktif araç sayısına bölünmez:
 * tur hesabı TENANT tanımını her tura tam pay olarak yazar (müşterinin "HGS+MTV+muayene her turda"
 * kalemi araç başınadır); bölünseydi F ile Y yapısal olarak ayrışır, fark boşta maliyeti
 * göstermezdi. Dorse ve sürücü tanımları çekiciye ay boyunca bağlanamadığı için iki tarafta da
 * dışarıda kalır. Araçlar: aktif, taşeron olmayan çekici/kamyonlar ve ayda turu olan araçlar.
 *
 * <p>Sorgu sayısı araç ve tur sayısından bağımsızdır (araçlar, turlar, önceki bitişler, tanımlar,
 * alış bilgisi, anlık görüntüler ve para birimi başına kur: toplu).
 */
@Service
public class FixedCostReconciliationService {

  static final String DEFAULT_CURRENCY = "USD";

  private final VehicleTourRepository tours;
  private final VehicleTourFixedShareRepository snapshots;
  private final FixedCostDefinitionRepository definitions;
  private final FleetSettingsRepository fleetSettings;
  private final VehicleRepository vehicles;
  private final TourSheetService sheets;
  private final ExchangeRateService rates;
  private final BranchScopeService scope;
  private final TenantClock clock;

  @PersistenceContext private EntityManager entityManager;

  @SuppressWarnings("java:S107")
  public FixedCostReconciliationService(
      VehicleTourRepository tours,
      VehicleTourFixedShareRepository snapshots,
      FixedCostDefinitionRepository definitions,
      FleetSettingsRepository fleetSettings,
      VehicleRepository vehicles,
      TourSheetService sheets,
      ExchangeRateService rates,
      BranchScopeService scope,
      TenantClock clock) {
    this.tours = tours;
    this.snapshots = snapshots;
    this.definitions = definitions;
    this.fleetSettings = fleetSettings;
    this.vehicles = vehicles;
    this.sheets = sheets;
    this.rates = rates;
    this.scope = scope;
    this.clock = clock;
  }

  private record VehicleRow(UUID id, String plate, UUID companyId) {}

  @Transactional(readOnly = true)
  public FixedCostReconciliationResponse reconcile(
      YearMonth month, UUID vehicleId, UUID companyId, String currency) {
    String target = currency == null || currency.isBlank() ? DEFAULT_CURRENCY : currency;
    if (!target.matches(TourDtos.CURRENCY)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "CURRENCY_INVALID", "Para birimi üç büyük harf olmalıdır.");
    }
    if (companyId != null) {
      scope.requireCompanyVisible(companyId);
    }
    if (vehicleId != null) {
      Vehicle vehicle =
          vehicles
              .findById(vehicleId)
              .filter(v -> !v.isDeleted())
              .orElseThrow(
                  () ->
                      new BusinessException(
                          HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı."));
      scope.requireVisible(vehicle.getBranchId());
    }
    int monthDays = month.lengthOfMonth();
    List<VehicleRow> rows = vehicleRows(month, vehicleId, companyId);
    FleetSettings settings = fleetSettings.findById(FleetSettings.SINGLETON_ID).orElseThrow();
    if (rows.isEmpty()) {
      return new FixedCostReconciliationResponse(
          month.toString(),
          target,
          monthDays,
          settings.getFixedCostAllocation(),
          List.of(),
          zero(),
          zero(),
          zero(),
          zero(),
          List.of());
    }
    Prepared p = prepare(month, rows, target, settings);
    Map<UUID, List<UUID>> idleMembers =
        idleMembers(month, rows.stream().map(VehicleRow::id).toList());
    List<FixedCostReconciliationRow> result = new ArrayList<>();
    BigDecimal fixedTotal = zero();
    BigDecimal allocatedTotal = zero();
    BigDecimal shipmentTotal = zero();
    for (VehicleRow v : rows) {
      VehicleMonth m = vehicleMonth(p, v);
      BigDecimal remainder = m.fixed().subtract(m.allocated());
      // DA-22: tursuz seferi olan araçta ay kalanı o seferlere dağıtılır (sefer kârıyla aynı).
      // Tutar sefer kârındaki satırların toplamıdır (TUR dönemli tanım tursuz sefere düşmez).
      BigDecimal toShipments =
          idleMembers.getOrDefault(v.id(), List.of()).isEmpty()
              ? zero()
              : scale(m, remainder).stream().map(IdleLine::tl).reduce(zero(), BigDecimal::add);
      BigDecimal utilization =
          BigDecimal.valueOf(m.tourDays() * 100L)
              .divide(BigDecimal.valueOf(monthDays), 2, RoundingMode.HALF_UP);
      fixedTotal = fixedTotal.add(m.fixed());
      allocatedTotal = allocatedTotal.add(m.allocated());
      shipmentTotal = shipmentTotal.add(toShipments);
      result.add(
          new FixedCostReconciliationRow(
              v.id(),
              v.plate(),
              v.companyId(),
              m.tourCount(),
              m.tourDays(),
              monthDays - m.tourDays(),
              utilization,
              m.fixed(),
              m.allocated(),
              toShipments,
              idleMembers.getOrDefault(v.id(), List.of()).size(),
              remainder.subtract(toShipments)));
    }
    List<String> warnings =
        p.fx().missing.stream()
            .map(m -> m + " için kur bulunamadı; tutar toplama girmedi.")
            .toList();
    return new FixedCostReconciliationResponse(
        month.toString(),
        target,
        monthDays,
        p.method(),
        result,
        fixedTotal,
        allocatedTotal,
        shipmentTotal,
        fixedTotal.subtract(allocatedTotal).subtract(shipmentTotal),
        warnings);
  }

  /**
   * Tursuz seferlere düşen ay kalanı satırı (DA-22, 2026-12-04): TL; {@code role} çekici tanımında
   * TRACTOR, kiracı genelinde GENERAL.
   */
  public record IdleLine(String kind, String label, String role, BigDecimal tl) {}

  /** Bir araç-ayın tursuz seferleri (sıra kalıcı) ve onlara dağıtılacak ay kalanı satırları. */
  public record IdleGroup(
      UUID vehicleId, YearMonth month, List<UUID> members, List<IdleLine> lines) {}

  /**
   * DA-22: verilen seferlerden tura bağlı olmayanların araç-ay grupları. Ay kalanı = mutabakattaki
   * F − Y (TL, ay sonu kuru; ay bitmediyse bugün); satırlar ayın sabit gider satırlarının bu orana
   * ölçeklenmiş hâli (son satır yuvarlamayı taşır). Kalan sıfır ya da eksiyse grup dönmez. Kapsam
   * mutabakatla aynıdır: çekicinin tanımları, kiracı geneli ve varsayılan amortisman (dorse ve
   * sürücü tanımları tursuz seferde yoktur). İş yeri kapsamı uygulanmaz (çağıran sefer kapsamında).
   */
  @Transactional(readOnly = true)
  public List<IdleGroup> idleGroups(Collection<UUID> shipmentIds) {
    if (shipmentIds.isEmpty()) {
      return List.of();
    }
    Map<YearMonth, Set<UUID>> vehiclesByMonth = new HashMap<>();
    for (Object item :
        entityManager
            .createNativeQuery(
                """
                select distinct l.vehicle_id,
                       cast(date_trunc('month', l.planned_start at time zone 'Europe/Istanbul')
                            as date)
                from shipment_leg l join shipment s on s.id = l.shipment_id
                where l.shipment_id in (:ids) and l.vehicle_id is not null
                  and l.planned_start is not null and s.status <> 'CANCELLED'
                  and not exists (select 1 from vehicle_tour_shipment m
                                  join vehicle_tour t on t.id = m.tour_id and t.deleted = false
                                  where m.shipment_id = s.id and m.deleted = false)
                """)
            .setParameter("ids", shipmentIds)
            .getResultList()) {
      Object[] r = (Object[]) item;
      vehiclesByMonth
          .computeIfAbsent(YearMonth.from(TourSheetService.date(r[1])), k -> new HashSet<>())
          .add(TourSheetService.uuid(r[0]));
    }
    if (vehiclesByMonth.isEmpty()) {
      return List.of();
    }
    FleetSettings settings = fleetSettings.findById(FleetSettings.SINGLETON_ID).orElseThrow();
    Map<YearMonth, Map<UUID, IdleGroup>> cache = monthCache();
    List<IdleGroup> groups = new ArrayList<>();
    for (Map.Entry<YearMonth, Set<UUID>> entry : vehiclesByMonth.entrySet()) {
      YearMonth month = entry.getKey();
      Map<UUID, IdleGroup> byVehicle =
          cache != null
              ? cache.computeIfAbsent(month, m -> monthGroups(m, null, settings))
              : monthGroups(month, entry.getValue(), settings);
      for (UUID vehicle : entry.getValue()) {
        IdleGroup group = byVehicle.get(vehicle);
        if (group != null) {
          groups.add(group);
        }
      }
    }
    return groups;
  }

  /**
   * Ayın araç başına tursuz grupları; {@code vehicles} boşsa ayın tüm tursuz seferli araçları (bir
   * işlem boyunca saklanır: büyük raporda her parça aynı ayı yeniden hesaplamaz).
   */
  private Map<UUID, IdleGroup> monthGroups(
      YearMonth month, Collection<UUID> vehicles, FleetSettings settings) {
    Map<UUID, List<UUID>> members = idleMembers(month, vehicles);
    Map<UUID, IdleGroup> result = new HashMap<>();
    if (members.isEmpty()) {
      return result;
    }
    List<VehicleRow> rows = vehicleRowsById(members.keySet());
    if (rows.isEmpty()) {
      return result;
    }
    Prepared p = prepare(month, rows, "TRY", settings);
    for (VehicleRow v : rows) {
      VehicleMonth m = vehicleMonth(p, v);
      List<IdleLine> lines = scale(m, m.fixed().subtract(m.allocated()));
      if (!lines.isEmpty()) {
        result.put(v.id(), new IdleGroup(v.id(), month, members.get(v.id()), lines));
      }
    }
    return result;
  }

  private static final Object MONTH_CACHE_KEY =
      FixedCostReconciliationService.class.getName() + ".idleMonths";

  /** Salt okunur işlem boyunca ay grupları; değilse önbellek yok. */
  @SuppressWarnings("unchecked")
  private static Map<YearMonth, Map<UUID, IdleGroup>> monthCache() {
    // Yalnız salt okunur işlemde: yazan işlemde tur/tanım değişebilir.
    if (!TransactionSynchronizationManager.isSynchronizationActive()
        || !TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
      return null;
    }
    Object bound = TransactionSynchronizationManager.getResource(MONTH_CACHE_KEY);
    if (bound != null) {
      return (Map<YearMonth, Map<UUID, IdleGroup>>) bound;
    }
    Map<YearMonth, Map<UUID, IdleGroup>> cache = new HashMap<>();
    TransactionSynchronizationManager.bindResource(MONTH_CACHE_KEY, cache);
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCompletion(int status) {
            TransactionSynchronizationManager.unbindResourceIfPossible(MONTH_CACHE_KEY);
          }
        });
    return cache;
  }

  /** Ay kalanını ayın sabit gider satırlarına oranlar; perTour (TUR dönemli) satır girmez. */
  private static List<IdleLine> scale(VehicleMonth m, BigDecimal remainder) {
    BigDecimal base =
        m.lines().stream().map(MonthLine::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    if (remainder.signum() <= 0 || base.signum() <= 0) {
      return List.of();
    }
    BigDecimal total = remainder.min(base).setScale(2, RoundingMode.HALF_UP);
    List<IdleLine> lines = new ArrayList<>();
    BigDecimal sum = BigDecimal.ZERO;
    for (int i = 0; i < m.lines().size(); i++) {
      MonthLine line = m.lines().get(i);
      BigDecimal tl =
          i == m.lines().size() - 1
              ? total.subtract(sum)
              : line.amount().multiply(total).divide(base, 2, RoundingMode.HALF_UP);
      sum = sum.add(tl);
      if (tl.signum() != 0) {
        lines.add(new IdleLine(line.kind(), line.label(), line.role(), tl));
      }
    }
    return lines;
  }

  /** Aracın ayın sabit gider satırı (hedef para biriminde); TUR dönemli tanım satır vermez. */
  private record MonthLine(String kind, String label, String role, BigDecimal amount) {}

  private record VehicleMonth(
      BigDecimal fixed, BigDecimal allocated, List<MonthLine> lines, int tourCount, int tourDays) {}

  /** Ay ve araçlar için toplu okunan veri (sorgu sayısı araç ve tur sayısından bağımsız). */
  private record Prepared(
      YearMonth month,
      FixedCostAllocation method,
      FleetSettings settings,
      Map<UUID, List<VehicleTour>> toursByVehicle,
      Map<UUID, LocalDate> previousEnds,
      List<FixedCostDefinition> defs,
      Map<UUID, Purchase> purchases,
      Map<UUID, List<VehicleTourFixedShare>> snapshotRows,
      LocalDate rateDay,
      Fx fx) {}

  private Prepared prepare(
      YearMonth month, List<VehicleRow> rows, String target, FleetSettings settings) {
    FixedCostAllocation method = settings.getFixedCostAllocation();
    LocalDate from = month.atDay(1);
    LocalDate to = month.atEndOfMonth();
    Fx fx = new Fx(target);
    List<UUID> ids = rows.stream().map(VehicleRow::id).toList();
    List<VehicleTour> monthTours = tours.overlappingMonth(ids, from, to);
    Map<UUID, List<VehicleTour>> toursByVehicle = new HashMap<>();
    monthTours.forEach(
        t -> toursByVehicle.computeIfAbsent(t.getTractorId(), k -> new ArrayList<>()).add(t));
    Map<UUID, LocalDate> previousEnds =
        method == FixedCostAllocation.DAILY_PRORATA ? previousEnds(monthTours) : Map.of();
    List<FixedCostDefinition> defs = definitions.forVehicles(ids);
    Map<UUID, Purchase> purchases = new HashMap<>();
    sheets.purchases(ids).forEach(p -> purchases.put(p.vehicleId(), p));
    Map<UUID, List<VehicleTourFixedShare>> snapshotRows = new HashMap<>();
    List<UUID> closed =
        monthTours.stream().filter(VehicleTour::hasSnapshot).map(VehicleTour::getId).toList();
    if (!closed.isEmpty()) {
      snapshots
          .findByTourIdInOrderByLineNoAsc(closed)
          .forEach(s -> snapshotRows.computeIfAbsent(s.getTourId(), k -> new ArrayList<>()).add(s));
    }
    LocalDate today = clock.today();
    LocalDate rateDay = to.isAfter(today) ? today : to;
    Set<String> currencies = new LinkedHashSet<>();
    currencies.add(target);
    defs.forEach(d -> currencies.add(d.getCurrency()));
    purchases.values().forEach(p -> currencies.add(p.currency()));
    monthTours.forEach(t -> currencies.add(t.getDisplayCurrency()));
    Set<LocalDate> days = new HashSet<>();
    days.add(rateDay);
    monthTours.forEach(t -> days.add(t.getEndDate()));
    currencies.forEach(c -> fx.prefetch(c, days));
    return new Prepared(
        month,
        method,
        settings,
        toursByVehicle,
        previousEnds,
        defs,
        purchases,
        snapshotRows,
        rateDay,
        fx);
  }

  /** F, Y, ayın satırları ve tur günleri (tek araç). */
  private VehicleMonth vehicleMonth(Prepared p, VehicleRow v) {
    YearMonth month = p.month();
    BigDecimal fixed = zero();
    BigDecimal allocated = zero();
    List<MonthLine> lines = new ArrayList<>();
    // F: dönemli tanımların aylık karşılığı (gün oranı, tür başına tek pay).
    List<ShareInput<RawShare>> monthInputs =
        TourSheetService.shareInputs(
            own(p.defs(), v.id(), v.companyId()),
            purchaseOf(p.purchases(), v.id()),
            month.atDay(1),
            month.atEndOfMonth(),
            false);
    for (ShareResult<RawShare> r : TourSheetCalculator.monthCost(monthInputs, month)) {
      RawShare ref = r.input().ref();
      BigDecimal converted = p.fx().convert(r.amount(), ref.originalCurrency(), p.rateDay());
      fixed = add(fixed, converted);
      if (converted != null) {
        lines.add(
            new MonthLine(
                ref.kind(),
                ref.label(),
                ref.scope() == FixedCostScope.TENANT ? "GENERAL" : "TRACTOR",
                converted));
      }
    }
    boolean[] covered = new boolean[month.lengthOfMonth()];
    List<VehicleTour> vehicleTours = p.toursByVehicle().getOrDefault(v.id(), List.of());
    for (VehicleTour t : vehicleTours) {
      mark(covered, t, month);
      for (Share s :
          tourShares(
              t,
              v.id(),
              p.defs(),
              p.purchases(),
              p.snapshotRows(),
              p.previousEnds(),
              p.method(),
              p.settings())) {
        BigDecimal converted = p.fx().convert(s.amount(), s.currency(), t.getEndDate());
        BigDecimal inMonth =
            TourSheetCalculator.prorate(converted, t.getStartDate(), t.getEndDate(), month);
        allocated = add(allocated, inMonth);
        if (s.perTour()) {
          fixed = add(fixed, inMonth);
        }
      }
    }
    int tourDays = 0;
    for (boolean day : covered) {
      tourDays += day ? 1 : 0;
    }
    return new VehicleMonth(fixed, allocated, lines, vehicleTours.size(), tourDays);
  }

  /**
   * Araç başına ayın tursuz seferleri: etabının planlanan başlangıcı (İstanbul günü) o ayda, tura
   * bağlı değil, iptal edilmemiş. Sıra sefer oluşturma zamanı (kalıcı).
   */
  private Map<UUID, List<UUID>> idleMembers(YearMonth month, Collection<UUID> vehicleIds) {
    Map<UUID, List<UUID>> result = new HashMap<>();
    if (vehicleIds != null && vehicleIds.isEmpty()) {
      return result;
    }
    for (Object item :
        entityManager
            .createNativeQuery(
                """
                select l.vehicle_id, s.id from shipment s
                join shipment_leg l on l.shipment_id = s.id
                where (:all = true or l.vehicle_id in (:vehicles)) and s.status <> 'CANCELLED'
                  and l.vehicle_id is not null
                  and cast(l.planned_start at time zone 'Europe/Istanbul' as date)
                      between :from and :to
                  and not exists (select 1 from vehicle_tour_shipment m
                                  join vehicle_tour t on t.id = m.tour_id and t.deleted = false
                                  where m.shipment_id = s.id and m.deleted = false)
                group by l.vehicle_id, s.id, s.created_at
                order by s.created_at, s.id
                """)
            .setParameter("all", vehicleIds == null)
            .setParameter("vehicles", vehicleIds == null ? List.of(BranchFilter.NONE) : vehicleIds)
            .setParameter("from", month.atDay(1))
            .setParameter("to", month.atEndOfMonth())
            .getResultList()) {
      Object[] r = (Object[]) item;
      result
          .computeIfAbsent(TourSheetService.uuid(r[0]), k -> new ArrayList<>())
          .add(TourSheetService.uuid(r[1]));
    }
    return result;
  }

  /** Kapsamsız araç satırları (tursuz sefer payı; çağıran sefer kapsamındadır). */
  private List<VehicleRow> vehicleRowsById(Collection<UUID> ids) {
    List<VehicleRow> result = new ArrayList<>();
    for (Object item :
        entityManager
            .createNativeQuery(
                """
                select v.id, v.plate, b.company_id from vehicle v
                left join branch b on b.id = v.branch_id
                where v.deleted = false and v.id in (:ids)
                  and v.ownership <> 'SUBCONTRACTED'
                order by v.plate
                """)
            .setParameter("ids", ids)
            .getResultList()) {
      Object[] r = (Object[]) item;
      result.add(
          new VehicleRow(
              TourSheetService.uuid(r[0]),
              String.valueOf(r[1]),
              r[2] == null ? null : TourSheetService.uuid(r[2])));
    }
    return result;
  }

  /** Turun çekiciye ait payı; {@code perTour}: TUR dönemli (F'ye de yazılır). */
  private record Share(BigDecimal amount, String currency, boolean perTour) {}

  @SuppressWarnings("java:S107")
  private List<Share> tourShares(
      VehicleTour t,
      UUID tractor,
      List<FixedCostDefinition> defs,
      Map<UUID, Purchase> purchases,
      Map<UUID, List<VehicleTourFixedShare>> snapshotRows,
      Map<UUID, LocalDate> previousEnds,
      FixedCostAllocation method,
      FleetSettings settings) {
    List<Share> shares = new ArrayList<>();
    if (t.hasSnapshot()) {
      for (VehicleTourFixedShare row : snapshotRows.getOrDefault(t.getId(), List.of())) {
        RawShare raw = row.toRaw();
        if (belongs(raw.scope(), raw.vehicleId(), tractor)) {
          shares.add(
              new Share(
                  raw.amount(),
                  row.getCurrency(),
                  FixedCostPeriod.TOUR.name().equals(raw.period())));
        }
      }
      return shares;
    }
    List<ShareInput<RawShare>> inputs =
        TourSheetService.shareInputs(
            own(defs, tractor, t.getCompanyId()),
            purchaseOf(purchases, tractor),
            t.getStartDate(),
            t.getEndDate(),
            method == FixedCostAllocation.TOUR_MONTHLY);
    LocalDate effective =
        method == FixedCostAllocation.DAILY_PRORATA
            ? TourSheetCalculator.effectiveStart(
                t.getStartDate(), previousEnds.get(t.getId()), settings.getRestGapDays())
            : t.getStartDate();
    for (ShareResult<RawShare> r :
        TourSheetCalculator.allocate(inputs, t.getStartDate(), t.getEndDate(), effective, method)) {
      shares.add(
          new Share(
              r.amount(),
              r.input().ref().originalCurrency(),
              r.input().period() == FixedCostPeriod.TOUR));
    }
    return shares;
  }

  private static boolean belongs(FixedCostScope scope, UUID vehicleId, UUID tractor) {
    return scope == FixedCostScope.TENANT
        || (scope == FixedCostScope.VEHICLE && tractor.equals(vehicleId));
  }

  /** Çekicinin araç tanımları ve şirkete uyan kiracı geneli tanımlar. */
  private static List<FixedCostDefinition> own(
      List<FixedCostDefinition> defs, UUID tractor, UUID companyId) {
    return defs.stream()
        .filter(d -> belongs(d.getScope(), d.getVehicleId(), tractor))
        .filter(d -> d.getCompanyId() == null || d.getCompanyId().equals(companyId))
        .toList();
  }

  private static List<Purchase> purchaseOf(Map<UUID, Purchase> purchases, UUID vehicle) {
    Purchase p = purchases.get(vehicle);
    return p == null ? List.of() : List.of(p);
  }

  private static void mark(boolean[] covered, VehicleTour t, YearMonth month) {
    LocalDate from = month.atDay(1);
    for (int i = 0; i < covered.length; i++) {
      LocalDate day = from.plusDays(i);
      if (!day.isBefore(t.getStartDate()) && !day.isAfter(t.getEndDate())) {
        covered[i] = true;
      }
    }
  }

  /** Turların her biri için aynı çekicinin önceki turunun bitişi (tek sorgu). */
  private Map<UUID, LocalDate> previousEnds(Collection<VehicleTour> list) {
    Map<UUID, LocalDate> result = new HashMap<>();
    List<UUID> ids = list.stream().filter(t -> !t.hasSnapshot()).map(VehicleTour::getId).toList();
    if (ids.isEmpty()) {
      return result;
    }
    for (Object item :
        entityManager
            .createNativeQuery(
                """
                select t.id, (select max(p.end_date) from vehicle_tour p
                              where p.deleted = false and p.tractor_id = t.tractor_id
                                and p.id <> t.id and p.end_date < t.start_date)
                from vehicle_tour t where t.id in (:ids)
                """)
            .setParameter("ids", ids)
            .getResultList()) {
      Object[] r = (Object[]) item;
      if (r[1] != null) {
        result.put(TourSheetService.uuid(r[0]), TourSheetService.date(r[1]));
      }
    }
    return result;
  }

  /**
   * Rapor araçları: aktif, taşeron olmayan çekici/kamyonlar ve ayda turu olan araçlar; araç
   * seçilirse yalnız o. İş yeri kapsamı (LIMITED) ve şirket süzgeci sorguda.
   */
  private List<VehicleRow> vehicleRows(YearMonth month, UUID vehicleId, UUID companyId) {
    Set<UUID> allowed = scope.allowedOrNull();
    List<UUID> branches =
        allowed == null || allowed.isEmpty() ? List.of(BranchFilter.NONE) : List.copyOf(allowed);
    List<VehicleRow> result = new ArrayList<>();
    for (Object item :
        entityManager
            .createNativeQuery(
                """
                select v.id, v.plate, b.company_id from vehicle v
                join branch b on b.id = v.branch_id
                where v.deleted = false
                  and (:allVehicles = false or (
                        (v.kind in ('TRACTOR', 'TRUCK') and v.status = 'ACTIVE'
                         and v.ownership <> 'SUBCONTRACTED')
                        or exists (select 1 from vehicle_tour t
                                   where t.deleted = false and t.tractor_id = v.id
                                     and t.start_date <= :to and t.end_date >= :from)))
                  and (:allVehicles = true or v.id = :vehicleId)
                  and (:allCompanies = true or b.company_id = :companyId)
                  and (:allBranches = true or v.branch_id in (:branches))
                order by v.plate
                """)
            .setParameter("allVehicles", vehicleId == null)
            .setParameter("vehicleId", vehicleId == null ? BranchFilter.NONE : vehicleId)
            .setParameter("allCompanies", companyId == null)
            .setParameter("companyId", companyId == null ? BranchFilter.NONE : companyId)
            .setParameter("allBranches", allowed == null)
            .setParameter("branches", branches)
            .setParameter("from", month.atDay(1))
            .setParameter("to", month.atEndOfMonth())
            .getResultList()) {
      Object[] r = (Object[]) item;
      result.add(
          new VehicleRow(
              TourSheetService.uuid(r[0]), String.valueOf(r[1]), TourSheetService.uuid(r[2])));
    }
    return result;
  }

  private static BigDecimal zero() {
    return BigDecimal.ZERO.setScale(2);
  }

  private static BigDecimal add(BigDecimal total, BigDecimal amount) {
    return amount == null ? total : total.add(amount);
  }

  /** Para birimi başına toplu kur önbelleği; eksik kur uyarıya yazılır. */
  private final class Fx {
    private final String target;
    private final Map<String, Map<LocalDate, Optional<BigDecimal>>> cache = new HashMap<>();
    final Set<String> missing = new LinkedHashSet<>();

    Fx(String target) {
      this.target = target;
    }

    void prefetch(String currency, Collection<LocalDate> days) {
      cache.computeIfAbsent(currency, k -> new HashMap<>()).putAll(rates.findRates(currency, days));
    }

    BigDecimal tl(String currency, LocalDate date) {
      return cache
          .computeIfAbsent(currency, k -> new HashMap<>())
          .computeIfAbsent(date, d -> rates.findRate(currency, d))
          .orElse(null);
    }

    BigDecimal convert(BigDecimal amount, String currency, LocalDate date) {
      if (amount == null) {
        return null;
      }
      if (Objects.equals(currency, target)) {
        return TourSheetCalculator.money(amount);
      }
      BigDecimal source = tl(currency, date);
      BigDecimal dest = tl(target, date);
      if (source == null) {
        missing.add(currency + " (" + date + ")");
        return null;
      }
      if (dest == null) {
        missing.add(target + " (" + date + ")");
        return null;
      }
      return TourSheetCalculator.convert(amount, source, dest);
    }
  }
}
