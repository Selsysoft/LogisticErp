package org.ece.blackrose.fleet.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.service.VehicleExpenseTripLink.LegOdometer;
import org.ece.blackrose.fleet.web.FuelAllocationDtos.FuelAllocationResponse;
import org.ece.blackrose.fleet.web.FuelAllocationDtos.FuelAllocationSummaryResponse;
import org.ece.blackrose.fleet.web.FuelAllocationDtos.FuelTankResponse;
import org.ece.blackrose.fleet.web.FuelAllocationDtos.FuelTankShareResponse;
import org.ece.blackrose.fleet.web.FuelAllocationDtos.FuelTripResponse;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Yakıt paylaştırması (P7-B2, 02 karar 32): iki tam dolum arası bir depo (aradaki kısmi dolumlar
 * dahil, {@link FleetInsightService#fuelConsumption} ile aynı kural) depo km aralığıyla örtüşen
 * etaplara örtüşen km oranında bölünür; kalan km sefer dışıdır ve araçta kalır. Yuvarlama farkı
 * deponun son payına yazılır, böylece paylar toplamı depoya eşittir. Hiçbir sonuç saklanmaz; araç
 * başına iki, sürücü sayfası başına iki sorguyla tek geçişte hesaplanır.
 *
 * <p>Etap sayaç aralığı (başlangıç + bitiş) yoksa etap konumlanamaz ve paylaştırmaya girmez; o km
 * sefer dışı görünür. Dönemden en çok {@value #LOOKBACK_DAYS} gün önce açılmış depolar hesaba
 * girer. Tutar, masrafın KDV hariç TL karşılığıdır ({@link FleetInsightService#netTl}).
 */
@Service
public class FuelAllocationService {

  static final int LOOKBACK_DAYS = 180;
  private static final int DRIVER_WINDOW_DAYS = 365;
  private static final BigDecimal HUNDRED = new BigDecimal("100");
  private static final int SCALE = 2;

  /** Yakıt alımı (km ve litresi olan). */
  record Fill(
      UUID vehicleId,
      UUID id,
      LocalDate date,
      BigDecimal km,
      BigDecimal liters,
      boolean partial,
      BigDecimal tl) {}

  /** Deponun bir payı; {@code leg == null} sefer dışı. */
  record Share(LegOdometer leg, BigDecimal km, BigDecimal liters, BigDecimal tl) {}

  record Tank(
      UUID closingExpenseId,
      LocalDate startDate,
      LocalDate endDate,
      BigDecimal startKm,
      BigDecimal endKm,
      BigDecimal liters,
      BigDecimal tl,
      List<Share> shares) {
    BigDecimal km() {
      return endKm.subtract(startKm);
    }
  }

  private final VehicleRepository vehicles;
  private final DriverRepository drivers;
  private final VehicleExpenseTripLink trips;
  private final BranchScopeService scope;
  private final TenantClock clock;

  @PersistenceContext private EntityManager em;

  public FuelAllocationService(
      VehicleRepository vehicles,
      DriverRepository drivers,
      @Lazy VehicleExpenseTripLink trips,
      BranchScopeService scope,
      TenantClock clock) {
    this.vehicles = vehicles;
    this.drivers = drivers;
    this.trips = trips;
    this.scope = scope;
    this.clock = clock;
  }

  /** Aracın {@code [from, to]} içinde kapanan depoları; boş tarih son 12 ay. */
  @Transactional(readOnly = true)
  public FuelAllocationResponse vehicleAllocation(UUID vehicleId, LocalDate from, LocalDate to) {
    LocalDate end = to != null ? to : clock.today();
    LocalDate start = from != null ? from : end.minusDays(DRIVER_WINDOW_DAYS);
    if (end.isBefore(start)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_INVALID", "Bitiş tarihi başlangıçtan önce olamaz.");
    }
    Vehicle vehicle =
        vehicles
            .findById(vehicleId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı."));
    scope.requireVisible(vehicle.getBranchId());
    List<Fill> fills = fills(List.of(vehicleId), start, end);
    List<LegOdometer> legs = trips.odometerLegs(List.of(vehicleId), lower(start), upper(end));
    List<Tank> tanks = tanks(fills, legs, start, end);
    Map<UUID, String> names = driverNames(legs);
    return response(vehicleId, start, end, tanks, names);
  }

  /**
   * Sürücü başına son 12 ayın tüketim ortalaması (L/100 km): yalnız sürücünün etaplarına düşen depo
   * payları ÷ o payların km'si; sefer dışı yakıt hiçbir sürücüye yazılmaz. Seferi olmayan sürücü
   * haritada yoktur.
   */
  @Transactional(readOnly = true)
  public Map<UUID, BigDecimal> driverAverages(Collection<UUID> driverIds) {
    if (driverIds.isEmpty()) {
      return Map.of();
    }
    LocalDate end = clock.today();
    LocalDate start = end.minusDays(DRIVER_WINDOW_DAYS);
    List<LegOdometer> legs = trips.odometerLegsOfDrivers(driverIds, lower(start), upper(end));
    if (legs.isEmpty()) {
      return Map.of();
    }
    Map<UUID, List<LegOdometer>> legsByVehicle =
        legs.stream().collect(Collectors.groupingBy(LegOdometer::vehicleId));
    Map<UUID, List<Fill>> fillsByVehicle =
        fills(legsByVehicle.keySet(), start, end).stream()
            .collect(Collectors.groupingBy(Fill::vehicleId));
    List<Tank> all = new ArrayList<>();
    legsByVehicle.forEach(
        (vehicleId, own) ->
            all.addAll(tanks(fillsByVehicle.getOrDefault(vehicleId, List.of()), own, start, end)));
    Set<UUID> wanted = new HashSet<>(driverIds);
    Map<UUID, BigDecimal> result = new HashMap<>();
    driverTotals(all)
        .forEach(
            (driverId, totals) -> {
              BigDecimal rate = per100(totals[0], totals[1]);
              if (wanted.contains(driverId) && rate != null) {
                result.put(driverId, rate);
              }
            });
    return result;
  }

  /** Bir etabın depolardan aldığı yakıt: litre ve payın km'si (P9-B9). */
  public record LegFuel(BigDecimal liters, BigDecimal km) {}

  /**
   * Verilen araçların {@code [from, to]} içinde kapanan depolarından etap başına yakıt payı (litre
   * ve km). Raporlar yalnız kendi (kapsamlı) seferlerinin etap kimliğine bakar; sefer dışı pay
   * hiçbir etaba yazılmaz. Araç başına iki sorgu, hiçbir sonuç saklanmaz.
   */
  @Transactional(readOnly = true)
  public Map<UUID, LegFuel> legFuel(Collection<UUID> vehicleIds, LocalDate from, LocalDate to) {
    if (vehicleIds.isEmpty()) {
      return Map.of();
    }
    List<LegOdometer> legs = trips.odometerLegs(vehicleIds, lower(from), upper(to));
    if (legs.isEmpty()) {
      return Map.of();
    }
    Map<UUID, List<LegOdometer>> legsByVehicle =
        legs.stream().collect(Collectors.groupingBy(LegOdometer::vehicleId));
    Map<UUID, List<Fill>> fillsByVehicle =
        fills(legsByVehicle.keySet(), from, to).stream()
            .collect(Collectors.groupingBy(Fill::vehicleId));
    List<Tank> all = new ArrayList<>();
    legsByVehicle.forEach(
        (vehicleId, own) ->
            all.addAll(tanks(fillsByVehicle.getOrDefault(vehicleId, List.of()), own, from, to)));
    return legTotals(all);
  }

  /**
   * Sefer kârına girecek km oranlı yakıt payı (Paket 16b): etap kimliği → KDV hariç TL. Depolar ve
   * km payları {@link #legFuel} ile aynıdır (litre ve L/100 km değişmez); yalnız TL havuzundan
   * sefere doğrudan bağlı yakıt alımları (sefer giderine dönüşmüş araç masrafı) çıkarılır: o tutar
   * bağlı seferin gideri olarak zaten sayılır, paylaştırma onu ikinci kez dağıtmaz (çift sayım
   * kuralının tek yeri). {@code [from, to]} içinde kapanan depolar; araç başına sorgu yok, toplam
   * iki sorgu.
   */
  @Transactional(readOnly = true)
  public Map<UUID, BigDecimal> tripFuelTl(
      Collection<UUID> vehicleIds, LocalDate from, LocalDate to) {
    if (vehicleIds.isEmpty() || to.isBefore(from)) {
      return Map.of();
    }
    List<LegOdometer> legs = trips.odometerLegs(vehicleIds, lower(from), upper(to));
    if (legs.isEmpty()) {
      return Map.of();
    }
    Map<UUID, List<LegOdometer>> legsByVehicle =
        legs.stream().collect(Collectors.groupingBy(LegOdometer::vehicleId));
    Map<UUID, List<Fill>> fillsByVehicle =
        poolFills(legsByVehicle.keySet(), from, to).stream()
            .collect(Collectors.groupingBy(Fill::vehicleId));
    List<Tank> all = new ArrayList<>();
    legsByVehicle.forEach(
        (vehicleId, own) ->
            all.addAll(tanks(fillsByVehicle.getOrDefault(vehicleId, List.of()), own, from, to)));
    return legTl(all);
  }

  /** Depo TL paylarını etap başına toplar; sefer dışı pay atlanır. */
  static Map<UUID, BigDecimal> legTl(List<Tank> tanks) {
    Map<UUID, BigDecimal> result = new HashMap<>();
    for (Tank tank : tanks) {
      for (Share share : tank.shares()) {
        if (share.leg() != null && share.tl().signum() != 0) {
          result.merge(share.leg().legId(), share.tl(), BigDecimal::add);
        }
      }
    }
    return result;
  }

  /** Depo paylarını etap başına toplar; sefer dışı pay atlanır. */
  static Map<UUID, LegFuel> legTotals(List<Tank> tanks) {
    Map<UUID, BigDecimal[]> sums = new HashMap<>();
    for (Tank tank : tanks) {
      for (Share share : tank.shares()) {
        if (share.leg() != null) {
          BigDecimal[] sum =
              sums.computeIfAbsent(
                  share.leg().legId(), id -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
          sum[0] = sum[0].add(share.liters());
          sum[1] = sum[1].add(share.km());
        }
      }
    }
    Map<UUID, LegFuel> result = new HashMap<>();
    sums.forEach((legId, sum) -> result.put(legId, new LegFuel(sum[0], sum[1])));
    return result;
  }

  // --- saf hesap

  /**
   * Bir aracın (km'ye göre sıralı) dolumlarından {@code [from, to]} içinde kapanan depolar ve
   * payları. Kısmi dolum depoyu kapatmaz; ilk tam dolumdan önceki dolumlar sayılmaz; km'si artmayan
   * depo atlanır.
   */
  static List<Tank> tanks(List<Fill> fills, List<LegOdometer> legs, LocalDate from, LocalDate to) {
    List<Tank> tanks = new ArrayList<>();
    Fill anchor = null;
    BigDecimal liters = BigDecimal.ZERO;
    BigDecimal tl = BigDecimal.ZERO;
    for (Fill fill : fills) {
      if (anchor == null) {
        if (!fill.partial()) {
          anchor = fill;
        }
        continue;
      }
      liters = liters.add(fill.liters());
      tl = tl.add(fill.tl());
      if (fill.partial()) {
        continue;
      }
      boolean inPeriod = !fill.date().isBefore(from) && !fill.date().isAfter(to);
      if (inPeriod && fill.km().compareTo(anchor.km()) > 0) {
        tanks.add(tank(anchor, fill, liters, tl, legs));
      }
      anchor = fill;
      liters = BigDecimal.ZERO;
      tl = BigDecimal.ZERO;
    }
    return tanks;
  }

  private static Tank tank(
      Fill anchor, Fill close, BigDecimal liters, BigDecimal tl, List<LegOdometer> legs) {
    BigDecimal startKm = anchor.km();
    BigDecimal endKm = close.km();
    BigDecimal tankKm = endKm.subtract(startKm);
    List<LegOdometer> overlapping = new ArrayList<>();
    List<BigDecimal> overlaps = new ArrayList<>();
    BigDecimal tripKm = BigDecimal.ZERO;
    for (LegOdometer leg : legs) {
      BigDecimal overlap = leg.endKm().min(endKm).subtract(leg.startKm().max(startKm));
      if (overlap.signum() > 0) {
        overlapping.add(leg);
        overlaps.add(overlap);
        tripKm = tripKm.add(overlap);
      }
    }
    // Üst üste binen (hatalı) etaplarda pay tabanı depo km'sini aşabilir; toplam yine depodur.
    BigDecimal base = tankKm.max(tripKm);
    BigDecimal nonTripKm = base.subtract(tripKm);
    List<Share> shares = new ArrayList<>();
    BigDecimal usedLiters = BigDecimal.ZERO;
    BigDecimal usedTl = BigDecimal.ZERO;
    int count = overlapping.size() + (nonTripKm.signum() > 0 ? 1 : 0);
    for (int i = 0; i < count; i++) {
      boolean trip = i < overlapping.size();
      BigDecimal km = trip ? overlaps.get(i) : nonTripKm;
      BigDecimal shareLiters;
      BigDecimal shareTl;
      if (i == count - 1) {
        shareLiters = liters.subtract(usedLiters);
        shareTl = tl.subtract(usedTl);
      } else {
        shareLiters = liters.multiply(km).divide(base, SCALE, RoundingMode.HALF_UP);
        shareTl = tl.multiply(km).divide(base, SCALE, RoundingMode.HALF_UP);
      }
      usedLiters = usedLiters.add(shareLiters);
      usedTl = usedTl.add(shareTl);
      shares.add(new Share(trip ? overlapping.get(i) : null, km, shareLiters, shareTl));
    }
    return new Tank(
        close.id(), anchor.date(), close.date(), startKm, endKm, liters, tl, List.copyOf(shares));
  }

  /** Sürücü → {litre, km}; yalnız sefer payları. */
  static Map<UUID, BigDecimal[]> driverTotals(List<Tank> tanks) {
    Map<UUID, BigDecimal[]> totals = new HashMap<>();
    for (Tank tank : tanks) {
      for (Share share : tank.shares()) {
        if (share.leg() != null && share.leg().driverId() != null) {
          BigDecimal[] sum =
              totals.computeIfAbsent(
                  share.leg().driverId(),
                  id -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
          sum[0] = sum[0].add(share.liters());
          sum[1] = sum[1].add(share.km());
        }
      }
    }
    return totals;
  }

  static BigDecimal per100(BigDecimal liters, BigDecimal km) {
    return km.signum() <= 0
        ? null
        : liters.multiply(HUNDRED).divide(km, SCALE, RoundingMode.HALF_UP);
  }

  private static BigDecimal ratio(BigDecimal amount, BigDecimal base) {
    return base.signum() <= 0 ? null : amount.divide(base, SCALE, RoundingMode.HALF_UP);
  }

  // --- yanıt

  private static FuelAllocationResponse response(
      UUID vehicleId, LocalDate from, LocalDate to, List<Tank> tanks, Map<UUID, String> names) {
    Map<UUID, BigDecimal[]> driverRates = driverTotals(tanks);
    Map<UUID, LegTotal> byLeg = new LinkedHashMap<>();
    BigDecimal totalKm = BigDecimal.ZERO;
    BigDecimal totalLiters = BigDecimal.ZERO;
    BigDecimal totalTl = BigDecimal.ZERO;
    BigDecimal tripKm = BigDecimal.ZERO;
    BigDecimal tripLiters = BigDecimal.ZERO;
    BigDecimal tripTl = BigDecimal.ZERO;
    List<FuelTankResponse> tankRows = new ArrayList<>();
    for (Tank tank : tanks) {
      totalKm = totalKm.add(tank.km());
      totalLiters = totalLiters.add(tank.liters());
      totalTl = totalTl.add(tank.tl());
      List<FuelTankShareResponse> shareRows = new ArrayList<>();
      for (Share share : tank.shares()) {
        LegOdometer leg = share.leg();
        if (leg != null) {
          tripKm = tripKm.add(share.km());
          tripLiters = tripLiters.add(share.liters());
          tripTl = tripTl.add(share.tl());
          byLeg.computeIfAbsent(leg.legId(), id -> new LegTotal(leg)).add(share);
        }
        shareRows.add(
            new FuelTankShareResponse(
                leg == null ? null : leg.legId(),
                leg == null ? null : leg.shipmentId(),
                leg == null ? null : leg.shipmentNumber(),
                leg == null ? null : leg.driverId(),
                leg == null ? null : names.get(leg.driverId()),
                share.km(),
                share.liters(),
                FinancialMask.value(share.tl())));
      }
      tankRows.add(
          new FuelTankResponse(
              tank.closingExpenseId(),
              tank.startDate(),
              tank.endDate(),
              tank.startKm(),
              tank.endKm(),
              tank.km(),
              tank.liters(),
              FinancialMask.value(tank.tl()),
              shareRows));
    }
    List<FuelTripResponse> tripRows =
        byLeg.values().stream()
            .sorted(
                Comparator.comparing((LegTotal t) -> t.leg.plannedStart())
                    .thenComparing(t -> t.leg.startKm()))
            .map(
                total -> {
                  LegOdometer leg = total.leg;
                  BigDecimal[] driver =
                      leg.driverId() == null ? null : driverRates.get(leg.driverId());
                  return new FuelTripResponse(
                      leg.legId(),
                      leg.shipmentId(),
                      leg.shipmentNumber(),
                      leg.plannedStart(),
                      leg.driverId(),
                      names.get(leg.driverId()),
                      total.km,
                      total.liters,
                      FinancialMask.value(total.tl),
                      per100(total.liters, total.km),
                      FinancialMask.value(ratio(total.tl, total.km)),
                      driver == null ? null : per100(driver[0], driver[1]));
                })
            .toList();
    FuelAllocationSummaryResponse summary =
        new FuelAllocationSummaryResponse(
            totalKm,
            tripKm,
            totalKm.subtract(tripKm).max(BigDecimal.ZERO),
            totalLiters,
            tripLiters,
            totalLiters.subtract(tripLiters),
            per100(totalLiters, totalKm),
            per100(tripLiters, tripKm),
            FinancialMask.value(totalTl),
            FinancialMask.value(tripTl),
            FinancialMask.value(totalTl.subtract(tripTl)),
            FinancialMask.value(ratio(totalTl, totalLiters)),
            FinancialMask.value(ratio(totalTl, totalKm)));
    return new FuelAllocationResponse(vehicleId, from, to, summary, tankRows, tripRows);
  }

  /** Bir etabın depolardan aldığı payların toplamı. */
  private static final class LegTotal {
    private final LegOdometer leg;
    private BigDecimal km = BigDecimal.ZERO;
    private BigDecimal liters = BigDecimal.ZERO;
    private BigDecimal tl = BigDecimal.ZERO;

    LegTotal(LegOdometer leg) {
      this.leg = leg;
    }

    void add(Share share) {
      km = km.add(share.km());
      liters = liters.add(share.liters());
      tl = tl.add(share.tl());
    }
  }

  // --- veri

  /**
   * Dolumlar araç, km ve tarih sırasıyla; dönem başından {@value #LOOKBACK_DAYS} gün önce dahil.
   */
  private List<Fill> fills(Collection<UUID> vehicleIds, LocalDate from, LocalDate to) {
    List<Object[]> rows =
        em.createQuery(
                """
                select e.vehicleId, e.id, e.expenseDate, e.odometerKm, e.liters, e.partialFill,
                       e.tlAmount, e.netAmount, e.amount
                from VehicleExpense e
                where e.vehicleId in :ids and e.kind = :kind
                  and e.odometerKm is not null and e.liters is not null
                  and e.expenseDate between :from and :to
                order by e.vehicleId, e.odometerKm, e.expenseDate
                """,
                Object[].class)
            .setParameter("ids", vehicleIds)
            .setParameter("kind", ExpenseKind.FUEL)
            .setParameter("from", from.minusDays(LOOKBACK_DAYS))
            .setParameter("to", to)
            .getResultList();
    return rows.stream()
        .map(
            row ->
                new Fill(
                    (UUID) row[0],
                    (UUID) row[1],
                    (LocalDate) row[2],
                    (BigDecimal) row[3],
                    (BigDecimal) row[4],
                    (Boolean) row[5],
                    netTl((BigDecimal) row[6], (BigDecimal) row[7], (BigDecimal) row[8])))
        .toList();
  }

  /**
   * {@link #fills} ile aynı dolumlar; sefer giderine bağlı (sefere doğrudan yazılmış) alımın TL'si
   * sıfırdır (litre ve km aynen kalır, depo sınırları değişmez).
   */
  private List<Fill> poolFills(Collection<UUID> vehicleIds, LocalDate from, LocalDate to) {
    @SuppressWarnings("unchecked")
    List<Object[]> rows =
        em.createNativeQuery(
                """
                select e.vehicle_id, e.id, e.expense_date, e.odometer_km, e.liters, e.partial_fill,
                       e.tl_amount, e.net_amount, e.amount,
                       exists (select 1 from trip_cost tc
                               where tc.vehicle_expense_id = e.id and tc.deleted = false)
                from vehicle_expense e
                where e.vehicle_id in (:ids) and e.kind = 'FUEL' and e.deleted = false
                  and e.odometer_km is not null and e.liters is not null
                  and e.expense_date between :from and :to
                order by e.vehicle_id, e.odometer_km, e.expense_date
                """)
            .setParameter("ids", vehicleIds)
            .setParameter("from", from.minusDays(LOOKBACK_DAYS))
            .setParameter("to", to)
            .getResultList();
    return rows.stream()
        .map(
            row ->
                new Fill(
                    toUuid(row[0]),
                    toUuid(row[1]),
                    toDate(row[2]),
                    (BigDecimal) row[3],
                    (BigDecimal) row[4],
                    Boolean.TRUE.equals(row[5]),
                    Boolean.TRUE.equals(row[9])
                        ? BigDecimal.ZERO
                        : netTl((BigDecimal) row[6], (BigDecimal) row[7], (BigDecimal) row[8])))
        .toList();
  }

  private static UUID toUuid(Object value) {
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }

  private static LocalDate toDate(Object value) {
    if (value instanceof LocalDate date) {
      return date;
    }
    if (value instanceof java.sql.Date date) {
      return date.toLocalDate();
    }
    return LocalDate.parse(value.toString().substring(0, 10));
  }

  /** {@link FleetInsightService#netTl} ile aynı: KDV ayrıştırıldıysa net oranında TL. */
  static BigDecimal netTl(BigDecimal tlAmount, BigDecimal netAmount, BigDecimal amount) {
    if (netAmount == null || amount.signum() == 0) {
      return tlAmount;
    }
    return tlAmount.multiply(netAmount).divide(amount, SCALE, RoundingMode.HALF_UP);
  }

  private Map<UUID, String> driverNames(List<LegOdometer> legs) {
    Set<UUID> ids = new HashSet<>();
    legs.forEach(
        leg -> {
          if (leg.driverId() != null) {
            ids.add(leg.driverId());
          }
        });
    if (ids.isEmpty()) {
      return Map.of();
    }
    return drivers.findAllById(ids).stream()
        .collect(Collectors.toMap(Driver::getId, Driver::getFullName));
  }

  /** Dönemden önce açılmış depoların etapları da gelsin. */
  private static Instant lower(LocalDate from) {
    return from.minusDays(LOOKBACK_DAYS + 1L).atStartOfDay().toInstant(ZoneOffset.UTC);
  }

  private static Instant upper(LocalDate to) {
    return to.plusDays(2).atStartOfDay().toInstant(ZoneOffset.UTC);
  }
}
