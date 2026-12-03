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

/**
 * Araç-ay sabit gider mutabakatı (K12b; 14 §7). Satır başına çekici:
 *
 * <ul>
 *   <li><b>F</b> (ayın sabit gideri): tanımın aylık karşılığı (YIL ÷ 12, AY aynen) × ayda geçerli
 *       gün ÷ ayın günü, tür başına tek pay; TUR dönemli tanımda turlara yazılanın kendisi (aylık
 *       karşılığı yoktur, boşta maliyeti olmaz). Ay sonu kuruyla (ay bitmediyse bugün).
 *   <li><b>Y</b> (turlara yazılan): turun payı × gün(tur ∩ ay) ÷ gün(tur). Kapalı turda kapanış
 *       anlık görüntüsü, açık turda filo ayarındaki yöntemle hesap; tur bitiş kuruyla.
 *   <li>Fark = F − Y (boşta ya da eksik/fazla yüklenmiş), boş gün = ayın turla kaplanmayan günü,
 *       kullanım % = tur günü ÷ ayın günü.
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
    FleetSettings settings = fleetSettings.findById(FleetSettings.SINGLETON_ID).orElseThrow();
    FixedCostAllocation method = settings.getFixedCostAllocation();
    LocalDate from = month.atDay(1);
    LocalDate to = month.atEndOfMonth();
    int monthDays = month.lengthOfMonth();
    List<VehicleRow> rows = vehicleRows(month, vehicleId, companyId);
    Fx fx = new Fx(target);
    if (rows.isEmpty()) {
      return new FixedCostReconciliationResponse(
          month.toString(),
          target,
          monthDays,
          method,
          List.of(),
          zero(),
          zero(),
          zero(),
          List.of());
    }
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

    List<FixedCostReconciliationRow> result = new ArrayList<>();
    BigDecimal fixedTotal = zero();
    BigDecimal allocatedTotal = zero();
    for (VehicleRow v : rows) {
      BigDecimal fixed = zero();
      BigDecimal allocated = zero();
      // F: dönemli tanımların aylık karşılığı (gün oranı, tür başına tek pay).
      List<ShareInput<RawShare>> monthInputs =
          TourSheetService.shareInputs(
              own(defs, v.id(), v.companyId()), purchaseOf(purchases, v.id()), from, to, false);
      for (ShareResult<RawShare> r : TourSheetCalculator.monthCost(monthInputs, month)) {
        fixed = add(fixed, fx.convert(r.amount(), r.input().ref().originalCurrency(), rateDay));
      }
      boolean[] covered = new boolean[monthDays];
      List<VehicleTour> vehicleTours = toursByVehicle.getOrDefault(v.id(), List.of());
      for (VehicleTour t : vehicleTours) {
        mark(covered, t, month);
        for (Share s :
            tourShares(t, v.id(), defs, purchases, snapshotRows, previousEnds, method, settings)) {
          BigDecimal converted = fx.convert(s.amount(), s.currency(), t.getEndDate());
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
      BigDecimal utilization =
          BigDecimal.valueOf(tourDays * 100L)
              .divide(BigDecimal.valueOf(monthDays), 2, RoundingMode.HALF_UP);
      fixedTotal = fixedTotal.add(fixed);
      allocatedTotal = allocatedTotal.add(allocated);
      result.add(
          new FixedCostReconciliationRow(
              v.id(),
              v.plate(),
              v.companyId(),
              vehicleTours.size(),
              tourDays,
              monthDays - tourDays,
              utilization,
              fixed,
              allocated,
              fixed.subtract(allocated)));
    }
    List<String> warnings =
        fx.missing.stream().map(m -> m + " için kur bulunamadı; tutar toplama girmedi.").toList();
    return new FixedCostReconciliationResponse(
        month.toString(),
        target,
        monthDays,
        method,
        result,
        fixedTotal,
        allocatedTotal,
        fixedTotal.subtract(allocatedTotal),
        warnings);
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
