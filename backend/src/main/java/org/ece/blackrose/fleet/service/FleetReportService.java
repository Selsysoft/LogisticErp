package org.ece.blackrose.fleet.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.ServiceStatus;
import org.ece.blackrose.fleet.policy.PolicyAllocationService;
import org.ece.blackrose.fleet.web.FleetReportDtos.FleetInventoryReportResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.FleetInventoryRowResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.FuelConsumptionReportResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.FuelConsumptionRowResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.FuelPriceMonthResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.FuelPurchaseRowResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.FuelPurchasesReportResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.FuelStationTotalResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.InventoryKind;
import org.ece.blackrose.fleet.web.FleetReportDtos.MaintenanceCostRowResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.MaintenanceCostsReportResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.MaintenancePlanReportResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.MaintenancePlanRowResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.PlanState;
import org.ece.blackrose.fleet.web.FleetReportDtos.VehicleDriverTripRowResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.VehicleProfitRowResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.VehicleProfitabilityReportResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.VehicleTripRowResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.VehicleTripsReportResponse;
import org.ece.blackrose.fleet.web.FuelAllocationDtos.FuelAllocationSummaryResponse;
import org.ece.blackrose.fleet.web.LedgerDtos.DriverLedgerResponse;
import org.ece.blackrose.fleet.web.LedgerDtos.VehicleDriverBreakdownResponse;
import org.ece.blackrose.fleet.web.LedgerDtos.VehicleLedgerResponse;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Araç, yakıt ve bakım raporları (P8-B7). Kârlılık, tüketim ve döküm rakamları araç dökümü (P7-B3),
 * yakıt paylaştırması (P7-B2) ve poliçe dağıtımı (P7-B6) servislerinden gelir; yeni defter yolu ya
 * da saklı sonuç yoktur. Araç kapsamı sunucuda (iş yeri/şirket süzgeci) uygulanır; mali tutarlar
 * {@code FINANCIAL_VIEW} yoksa null'dır.
 */
@Service
public class FleetReportService {

  /** Ortak süzgeç; boş alan süzmez. */
  public record FleetReportFilter(
      LocalDate from,
      LocalDate to,
      UUID companyId,
      UUID branchId,
      UUID vehicleId,
      UUID stationId) {}

  private static final int SCALE = 2;
  private static final int MAX_PERIOD_DAYS = 366 * 5;
  private static final int VEHICLE_LIMIT = 2000;
  private static final int ROW_LIMIT = 50_001;
  private static final BigDecimal HUNDRED = new BigDecimal("100");

  private record VehicleRef(UUID id, String plate, String kind) {}

  private record Plan(
      UUID vehicleId,
      String plate,
      LocalDate serviceDate,
      BigDecimal serviceKm,
      BigDecimal plannedKm,
      LocalDate plannedDate,
      BigDecimal currentKm) {}

  @PersistenceContext private EntityManager em;

  private final BranchScopeService scope;
  private final TenantClock clock;
  private final List<LedgerEntrySource> sources;
  private final FuelAllocationService fuel;
  private final VehicleLedgerService ledgers;
  private final DriverLedgerService driverLedgers;
  private final PolicyAllocationService policies;

  public FleetReportService(
      BranchScopeService scope,
      TenantClock clock,
      List<LedgerEntrySource> sources,
      FuelAllocationService fuel,
      VehicleLedgerService vehicleLedger,
      DriverLedgerService driverLedger,
      PolicyAllocationService policies) {
    this.scope = scope;
    this.clock = clock;
    this.sources = sources;
    this.fuel = fuel;
    this.ledgers = vehicleLedger;
    this.driverLedgers = driverLedger;
    this.policies = policies;
  }

  // ----------------------------------------------------------------- R.24 araç kârlılığı

  @Transactional(readOnly = true)
  public VehicleProfitabilityReportResponse profitability(FleetReportFilter filter) {
    ensurePeriod(filter);
    List<VehicleProfitRowResponse> rows = new ArrayList<>();
    Totals total = new Totals();
    List<VehicleRef> refs = vehicles(filter, null);
    Map<UUID, Totals> byVehicle = new HashMap<>();
    Map<UUID, List<LedgerEntry>> trips = new HashMap<>();
    for (VehicleRef vehicle : refs) {
      byVehicle.put(vehicle.id(), profit(vehicle.id(), filter.from(), filter.to(), trips));
    }
    // Gelir tek kârlılık tabanı çağrısıyla; dorse etap payı almaz (çift sayım yok).
    Map<UUID, BigDecimal> revenue = ledgers.revenues(trips);
    for (VehicleRef vehicle : refs) {
      Totals row = byVehicle.get(vehicle.id());
      row.revenue = revenue.getOrDefault(vehicle.id(), BigDecimal.ZERO);
      if (row.isEmpty()) {
        continue;
      }
      total.add(row);
      rows.add(row.toRow(vehicle));
    }
    return new VehicleProfitabilityReportResponse(
        filter.from(),
        filter.to(),
        rows,
        total.trips,
        total.km,
        total.liters,
        FinancialMask.value(total.revenue),
        FinancialMask.value(total.fuel),
        FinancialMask.value(total.maintenance),
        FinancialMask.value(total.tyre),
        FinancialMask.value(total.policy),
        FinancialMask.value(total.fine),
        FinancialMask.value(total.other),
        FinancialMask.value(total.expense()),
        FinancialMask.value(total.net()),
        FinancialMask.value(total.recovered));
  }

  /**
   * Aracın dönem gider toplamları; gider türü sütunları araç dökümünün satırlarından kurulur. Sefer
   * satırları {@code trips}'e eklenir; gelir çağıranda toplu hesaplanır.
   */
  private Totals profit(
      UUID vehicleId, LocalDate from, LocalDate to, Map<UUID, List<LedgerEntry>> tripsOut) {
    List<LedgerEntry> all =
        LedgerSupport.collect(
            sources,
            EnumSet.allOf(LedgerEntryType.class),
            s -> s.vehicleEntries(vehicleId, from, to));
    Totals t = new Totals();
    List<LedgerEntry> trips =
        all.stream()
            .filter(e -> e.type() == LedgerEntryType.TRIP && !"CANCELLED".equals(e.status()))
            .toList();
    t.trips = trips.size();
    tripsOut.put(vehicleId, trips);
    Set<UUID> policyExpenses = policyExpenseIds(vehicleId);
    for (LedgerEntry e : all) {
      // Sürücü/taşeron payı gideri azaltan geri kazanımdır (Paket 16b, HATA 2); müşteri payı
      // gelirde.
      if (LedgerSources.CostShareSource.recovers(e) && e.amountTl() != null) {
        t.recovered = t.recovered.add(e.amountTl());
        continue;
      }
      // Poliçe/MTV ödemesi tek seferde değil, gün oranıyla aylara dağılan pay olarak sayılır.
      if (!e.type().isExpense() || e.amountTl() == null || policyExpenses.contains(e.id())) {
        continue;
      }
      switch (e.type()) {
        // AdBlue yakıt sütununda ("Yakıt + AdBlue"); depo/km hesabına girmez.
        case FUEL, ADBLUE -> t.fuel = t.fuel.add(e.amountTl());
        case MAINTENANCE, REPAIR -> t.maintenance = t.maintenance.add(e.amountTl());
        case TIRE -> t.tyre = t.tyre.add(e.amountTl());
        case FINE, INCIDENT -> t.fine = t.fine.add(e.amountTl());
        default -> t.other = t.other.add(e.amountTl());
      }
    }
    FuelAllocationSummaryResponse summary = fuel.vehicleAllocation(vehicleId, from, to).summary();
    t.km = summary.totalKm();
    t.liters = summary.totalLiters();
    t.policy =
        policies.monthly(vehicleId, YearMonth.from(from), YearMonth.from(to)).values().stream()
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    return t;
  }

  private Set<UUID> policyExpenseIds(UUID vehicleId) {
    Set<UUID> ids = new HashSet<>();
    for (Object[] r :
        query(
            "select p.vehicle_expense_id, 0 from vehicle_policy p"
                + " where p.vehicle_id = :vehicle and p.deleted = false",
            Map.of("vehicle", vehicleId),
            ROW_LIMIT)) {
      ids.add(uuid(r[0]));
    }
    return ids;
  }

  /** Araç ya da filo toplamı. */
  private static final class Totals {
    private int trips;
    private BigDecimal km = BigDecimal.ZERO;
    private BigDecimal liters = BigDecimal.ZERO;
    private BigDecimal revenue = BigDecimal.ZERO;
    private BigDecimal fuel = BigDecimal.ZERO;
    private BigDecimal maintenance = BigDecimal.ZERO;
    private BigDecimal tyre = BigDecimal.ZERO;
    private BigDecimal policy = BigDecimal.ZERO;
    private BigDecimal fine = BigDecimal.ZERO;
    private BigDecimal other = BigDecimal.ZERO;
    private BigDecimal recovered = BigDecimal.ZERO;

    /** Gider sütunları toplamı eksi sürücü/taşeron geri kazanımı. */
    BigDecimal expense() {
      return fuel.add(maintenance).add(tyre).add(policy).add(fine).add(other).subtract(recovered);
    }

    BigDecimal net() {
      return revenue.subtract(expense());
    }

    boolean isEmpty() {
      return trips == 0
          && km.signum() == 0
          && liters.signum() == 0
          && revenue.signum() == 0
          && expense().signum() == 0
          && recovered.signum() == 0;
    }

    void add(Totals o) {
      trips += o.trips;
      km = km.add(o.km);
      liters = liters.add(o.liters);
      revenue = revenue.add(o.revenue);
      fuel = fuel.add(o.fuel);
      maintenance = maintenance.add(o.maintenance);
      tyre = tyre.add(o.tyre);
      policy = policy.add(o.policy);
      fine = fine.add(o.fine);
      other = other.add(o.other);
      recovered = recovered.add(o.recovered);
    }

    VehicleProfitRowResponse toRow(VehicleRef v) {
      return new VehicleProfitRowResponse(
          v.id(),
          v.plate(),
          v.kind(),
          trips,
          km,
          liters,
          FuelAllocationService.per100(liters, km),
          FinancialMask.value(revenue),
          FinancialMask.value(fuel),
          FinancialMask.value(maintenance),
          FinancialMask.value(tyre),
          FinancialMask.value(policy),
          FinancialMask.value(fine),
          FinancialMask.value(other),
          FinancialMask.value(expense()),
          FinancialMask.value(net()),
          FinancialMask.value(recovered));
    }
  }

  // ------------------------------------------------------------------- R.25 araç dökümü

  /** Seçili aracın dökümü, sayfalamasız (en yeni önce); dışa aktarım ve ekran aynı rakamlardır. */
  @Transactional(readOnly = true)
  public VehicleLedgerResponse vehicleLedger(
      UUID vehicleId, String type, FleetReportFilter filter) {
    ensurePeriod(filter);
    if (vehicleId == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "VEHICLE_REQUIRED", "Araç dökümü için araç seçin.");
    }
    return ledgers.ledger(
        vehicleId, type, filter.from(), filter.to(), PageRequest.of(0, ROW_LIMIT));
  }

  /**
   * Seçili sürücünün dökümü, sayfalamasız; avans/harcırah/prim satırları izin kapısından geçer
   * ({@link DriverLedgerService#visibleTypes()}), dosya ile ekran aynı satırlardır.
   */
  @Transactional(readOnly = true)
  public DriverLedgerResponse driverLedger(UUID driverId, String type, FleetReportFilter filter) {
    ensurePeriod(filter);
    if (driverId == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "DRIVER_REQUIRED", "Sürücü dökümü için sürücü seçin.");
    }
    return driverLedgers.ledger(
        driverId, type, filter.from(), filter.to(), PageRequest.of(0, ROW_LIMIT));
  }

  // ----------------------------------------------------------------------- R.27 envanter

  @Transactional(readOnly = true)
  public FleetInventoryReportResponse inventory(FleetReportFilter filter, InventoryKind kind) {
    InventoryKind wanted = kind == null ? InventoryKind.ALL : kind;
    List<FleetInventoryRowResponse> rows = new ArrayList<>();
    long vehicleCount = 0;
    long trailerCount = 0;
    long assetCount = 0;
    if (wanted != InventoryKind.ASSET) {
      Map<String, Object> params = new HashMap<>();
      String clause = scopeClause(filter, "v.branch_id", "b.company_id", params, true);
      for (Object[] r :
          query(
              """
              select v.id, v.plate, v.kind, v.brand, v.model, v.status, v.ownership, v.branch_id,
                     b.name,
                     (select string_agg(x.name || ' x' || a.quantity, ', ' order by x.name)
                      from fleet_asset_assignment a join fleet_asset x on x.id = a.asset_id
                      where a.vehicle_id = v.id and a.status = 'ACTIVE' and a.deleted = false)
              from vehicle v left join branch b on b.id = v.branch_id
              where v.deleted = false %s
              order by v.plate
              """
                  .formatted(clause),
              params,
              ROW_LIMIT)) {
        boolean trailer = "TRAILER".equals(text(r[2]));
        if (wanted == InventoryKind.VEHICLE && trailer
            || wanted == InventoryKind.TRAILER && !trailer) {
          continue;
        }
        if (trailer) {
          trailerCount++;
        } else {
          vehicleCount++;
        }
        String name =
            ((text(r[3]) == null ? "" : text(r[3])) + " " + (text(r[4]) == null ? "" : text(r[4])))
                .trim();
        rows.add(
            new FleetInventoryRowResponse(
                trailer ? "TRAILER" : "VEHICLE",
                uuid(r[0]),
                text(r[1]),
                name.isEmpty() ? null : name,
                text(r[2]),
                text(r[5]),
                text(r[6]),
                uuid(r[7]),
                text(r[8]),
                1,
                null,
                null,
                text(r[9])));
      }
    }
    if (wanted == InventoryKind.ALL || wanted == InventoryKind.ASSET) {
      Map<String, Object> params = new HashMap<>();
      String clause = scopeClause(filter, "a.branch_id", "a.company_id", params, false);
      for (Object[] r :
          query(
              """
              select a.id, a.code, a.name, a.category, a.status, a.branch_id, b.name, a.quantity,
                     a.value_amount, a.currency,
                     (select string_agg(coalesce(v.plate, d.full_name) || ' x' || s.quantity,
                                        ', ' order by coalesce(v.plate, d.full_name))
                      from fleet_asset_assignment s
                        left join vehicle v on v.id = s.vehicle_id
                        left join driver d on d.id = s.driver_id
                      where s.asset_id = a.id and s.status = 'ACTIVE' and s.deleted = false)
              from fleet_asset a left join branch b on b.id = a.branch_id
              where a.deleted = false %s
              order by a.name
              """
                  .formatted(clause),
              params,
              ROW_LIMIT)) {
        assetCount++;
        rows.add(
            new FleetInventoryRowResponse(
                "ASSET",
                uuid(r[0]),
                text(r[1]),
                text(r[2]),
                text(r[3]),
                text(r[4]),
                null,
                uuid(r[5]),
                text(r[6]),
                r[7] == null ? 0 : ((Number) r[7]).longValue(),
                FinancialMask.value(decimal(r[8])),
                FinancialMask.visible() ? text(r[9]) : null,
                text(r[10])));
      }
    }
    return new FleetInventoryReportResponse(rows, vehicleCount, trailerCount, assetCount);
  }

  // ------------------------------------------------------------ R.72 araca göre sefer

  @Transactional(readOnly = true)
  public VehicleTripsReportResponse vehicleTrips(FleetReportFilter filter) {
    ensurePeriod(filter);
    List<VehicleTripRowResponse> vehiclesOut = new ArrayList<>();
    List<VehicleDriverTripRowResponse> rows = new ArrayList<>();
    for (VehicleRef vehicle : vehicles(filter, null)) {
      List<VehicleDriverBreakdownResponse> breakdown =
          ledgers.driverBreakdown(vehicle.id(), filter.from(), filter.to());
      if (breakdown.isEmpty()) {
        continue;
      }
      int trips = 0;
      BigDecimal km = BigDecimal.ZERO;
      BigDecimal liters = BigDecimal.ZERO;
      BigDecimal fuelTl = BigDecimal.ZERO;
      BigDecimal expense = BigDecimal.ZERO;
      for (VehicleDriverBreakdownResponse b : breakdown) {
        trips += b.tripCount();
        km = km.add(nz(b.km()));
        liters = liters.add(nz(b.liters()));
        fuelTl = fuelTl.add(nz(b.fuelAmountTl()));
        expense = expense.add(nz(b.driverExpenseTl()));
        rows.add(
            new VehicleDriverTripRowResponse(
                vehicle.id(),
                vehicle.plate(),
                b.driverId(),
                b.driverName(),
                b.tripCount(),
                b.km(),
                b.liters(),
                b.litersPer100Km(),
                b.fuelAmountTl(),
                b.driverExpenseTl()));
      }
      vehiclesOut.add(
          new VehicleTripRowResponse(
              vehicle.id(),
              vehicle.plate(),
              (int) breakdown.stream().filter(b -> b.driverId() != null).count(),
              trips,
              km,
              liters,
              FinancialMask.value(fuelTl),
              FinancialMask.value(expense)));
    }
    return new VehicleTripsReportResponse(filter.from(), filter.to(), vehiclesOut, rows);
  }

  // ------------------------------------------------------------- R.31 yakıt alım dökümü

  private record FuelRow(
      FuelPurchaseRowResponse row, BigDecimal net, String payer, UUID stationId, String station) {}

  @Transactional(readOnly = true)
  public FuelPurchasesReportResponse fuelPurchases(FleetReportFilter filter) {
    ensurePeriod(filter);
    List<FuelRow> fuelRows = fuelRows(filter);
    BigDecimal liters = BigDecimal.ZERO;
    BigDecimal amount = BigDecimal.ZERO;
    BigDecimal net = BigDecimal.ZERO;
    Map<String, FuelStationAcc> stations = new LinkedHashMap<>();
    List<FuelPurchaseRowResponse> rows = new ArrayList<>();
    for (FuelRow f : fuelRows) {
      FuelPurchaseRowResponse r = f.row();
      rows.add(r);
      BigDecimal tl = nz(r.amountTl());
      liters = liters.add(nz(r.liters()));
      amount = amount.add(tl);
      net = net.add(f.net());
      String key = f.stationId() != null ? f.stationId().toString() : "N:" + f.station();
      FuelStationAcc acc =
          stations.computeIfAbsent(key, k -> new FuelStationAcc(f.stationId(), f.station()));
      acc.count++;
      acc.liters = acc.liters.add(nz(r.liters()));
      acc.amount = acc.amount.add(tl);
      if ("SUPPLIER".equals(f.payer())) {
        acc.onAccount = acc.onAccount.add(tl);
      }
    }
    List<FuelStationTotalResponse> stationRows =
        stations.values().stream()
            .sorted(Comparator.comparing(a -> a.name == null ? "" : a.name))
            .map(
                a ->
                    new FuelStationTotalResponse(
                        a.id,
                        a.name,
                        a.count,
                        a.liters,
                        FinancialMask.value(a.amount),
                        FinancialMask.value(a.onAccount)))
            .toList();
    return new FuelPurchasesReportResponse(
        filter.from(),
        filter.to(),
        rows,
        stationRows,
        liters,
        FinancialMask.value(amount),
        FinancialMask.value(net),
        FinancialMask.value(ratio(net, liters)));
  }

  private static final class FuelStationAcc {
    private final UUID id;
    private final String name;
    private int count;
    private BigDecimal liters = BigDecimal.ZERO;
    private BigDecimal amount = BigDecimal.ZERO;
    private BigDecimal onAccount = BigDecimal.ZERO;

    FuelStationAcc(UUID id, String name) {
      this.id = id;
      this.name = name;
    }
  }

  private List<FuelRow> fuelRows(FleetReportFilter filter) {
    Map<String, Object> params = new HashMap<>();
    String clause = scopeClause(filter, "e.branch_id", "e.company_id", params, false);
    params.put("from", filter.from());
    params.put("to", filter.to());
    StringBuilder extra = new StringBuilder();
    if (filter.vehicleId() != null) {
      extra.append(" and e.vehicle_id = :vehicle");
      params.put("vehicle", filter.vehicleId());
    }
    if (filter.stationId() != null) {
      extra.append(" and e.fuel_station_id = :station");
      params.put("station", filter.stationId());
    }
    List<Object[]> result =
        query(
            """
            select e.id, e.expense_date, e.vehicle_id, v.plate, e.liters, e.tl_amount,
                   case when e.net_amount is null or e.amount = 0 then e.tl_amount
                        else round(e.tl_amount * e.net_amount / e.amount, 2) end,
                   e.fuel_station_id, coalesce(st.name, e.station), e.paid_by, e.receipt_no,
                   e.odometer_km, e.fuel_statement_id
            from vehicle_expense e
              join vehicle v on v.id = e.vehicle_id
              left join fuel_station st on st.id = e.fuel_station_id
            where e.deleted = false and e.kind = 'FUEL'
              and e.expense_date between :from and :to %s %s
            order by e.expense_date desc, v.plate, e.id
            """
                .formatted(clause, extra),
            params,
            ROW_LIMIT);
    List<FuelRow> rows = new ArrayList<>();
    for (Object[] r : result) {
      BigDecimal liters = decimal(r[4]);
      BigDecimal amount = decimal(r[5]);
      BigDecimal net = decimal(r[6]);
      rows.add(
          new FuelRow(
              new FuelPurchaseRowResponse(
                  uuid(r[0]),
                  date(r[1]),
                  uuid(r[2]),
                  text(r[3]),
                  liters,
                  FinancialMask.value(amount),
                  FinancialMask.value(net),
                  FinancialMask.value(ratio(net, liters)),
                  uuid(r[7]),
                  text(r[8]),
                  text(r[9]),
                  text(r[10]),
                  decimal(r[11]),
                  r[12] != null),
              nz(net),
              text(r[9]),
              uuid(r[7]),
              text(r[8])));
    }
    return rows;
  }

  // ----------------------------------------------------------- R.32 tüketim ve fiyat

  @Transactional(readOnly = true)
  public FuelConsumptionReportResponse fuelConsumption(FleetReportFilter filter) {
    ensurePeriod(filter);
    List<FuelConsumptionRowResponse> rows = new ArrayList<>();
    BigDecimal km = BigDecimal.ZERO;
    BigDecimal liters = BigDecimal.ZERO;
    BigDecimal amount = BigDecimal.ZERO;
    for (VehicleRef vehicle : vehicles(filter, null)) {
      FuelAllocationSummaryResponse s =
          fuel.vehicleAllocation(vehicle.id(), filter.from(), filter.to()).summary();
      if (s.totalKm().signum() == 0 && s.totalLiters().signum() == 0) {
        continue;
      }
      km = km.add(s.totalKm());
      liters = liters.add(s.totalLiters());
      amount = amount.add(nz(s.totalAmountTl()));
      rows.add(
          new FuelConsumptionRowResponse(
              vehicle.id(),
              vehicle.plate(),
              s.totalKm(),
              s.totalLiters(),
              s.litersPer100Km(),
              s.totalAmountTl(),
              s.averageTlPerLiter(),
              s.tlPerKm()));
    }
    // Aylık litre fiyatı: fişlerin KDV hariç tutarı / litre (aynı süzgeç, tüm filo).
    Map<YearMonth, BigDecimal[]> byMonth = new TreeMap<>();
    for (FuelRow f : fuelRows(filter)) {
      BigDecimal[] acc =
          byMonth.computeIfAbsent(
              YearMonth.from(f.row().date()),
              k -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
      acc[0] = acc[0].add(nz(f.row().liters()));
      acc[1] = acc[1].add(f.net());
    }
    List<FuelPriceMonthResponse> months = new ArrayList<>();
    byMonth.forEach(
        (month, acc) ->
            months.add(
                new FuelPriceMonthResponse(
                    month.toString(),
                    acc[0],
                    FinancialMask.value(acc[1]),
                    FinancialMask.value(ratio(acc[1], acc[0])))));
    return new FuelConsumptionReportResponse(
        filter.from(),
        filter.to(),
        rows,
        months,
        km,
        liters,
        FuelAllocationService.per100(liters, km),
        FinancialMask.value(amount),
        FinancialMask.value(ratio(amount, liters)),
        FinancialMask.value(ratio(amount, km)));
  }

  // ------------------------------------------------------- R.35 bakım planı uyumu

  @Transactional(readOnly = true)
  public MaintenancePlanReportResponse maintenancePlan(FleetReportFilter filter) {
    ensurePeriod(filter);
    Map<String, Object> params = new HashMap<>();
    String clause = scopeClause(filter, "v.branch_id", "b.company_id", params, true);
    if (filter.vehicleId() != null) {
      clause += " and v.id = :vehicle";
      params.put("vehicle", filter.vehicleId());
    }
    List<Object[]> records =
        query(
            """
            select m.vehicle_id, v.plate, m.service_date, m.odometer_km, m.next_due_km,
                   m.next_due_date, v.odometer_km
            from maintenance_service m
              join vehicle v on v.id = m.vehicle_id and v.deleted = false
              left join branch b on b.id = v.branch_id
            where m.deleted = false and m.status = :status and m.service_type = 'PERIODIC_MAINTENANCE' %s
            order by v.plate, m.service_date, m.odometer_km, m.id
            """
                .formatted(clause),
            with(params, "status", ServiceStatus.ACTIVE.name()),
            ROW_LIMIT);
    LocalDate today = clock.today();
    List<MaintenancePlanRowResponse> rows = new ArrayList<>();
    long onTime = 0;
    long late = 0;
    long overdue = 0;
    long open = 0;
    for (int i = 0; i < records.size(); i++) {
      Object[] r = records.get(i);
      Plan plan =
          new Plan(
              uuid(r[0]),
              text(r[1]),
              date(r[2]),
              decimal(r[3]),
              decimal(r[4]),
              date(r[5]),
              decimal(r[6]));
      Object[] next =
          i + 1 < records.size() && plan.vehicleId().equals(uuid(records.get(i + 1)[0]))
              ? records.get(i + 1)
              : null;
      if (plan.plannedKm() == null && plan.plannedDate() == null) {
        continue;
      }
      MaintenancePlanRowResponse row = planRow(plan, next, today);
      boolean inPeriod =
          within(row.serviceDate(), filter)
              || row.doneDate() != null && within(row.doneDate(), filter);
      if (!inPeriod && row.state() != PlanState.OVERDUE) {
        continue;
      }
      rows.add(row);
      switch (row.state()) {
        case ON_TIME -> onTime++;
        case LATE -> late++;
        case OVERDUE -> overdue++;
        case OPEN -> open++;
      }
    }
    long closed = onTime + late;
    BigDecimal percent =
        closed == 0
            ? null
            : BigDecimal.valueOf(onTime)
                .multiply(HUNDRED)
                .divide(BigDecimal.valueOf(closed), SCALE, RoundingMode.HALF_UP);
    return new MaintenancePlanReportResponse(
        filter.from(), filter.to(), rows, onTime, late, overdue, open, percent);
  }

  private static MaintenancePlanRowResponse planRow(Plan plan, Object[] next, LocalDate today) {
    BigDecimal doneKm = next == null ? null : decimal(next[3]);
    LocalDate doneDate = next == null ? null : date(next[2]);
    BigDecimal kmDelta =
        plan.plannedKm() == null || doneKm == null ? null : doneKm.subtract(plan.plannedKm());
    Long dayDelta =
        plan.plannedDate() == null || doneDate == null
            ? null
            : ChronoUnit.DAYS.between(plan.plannedDate(), doneDate);
    PlanState state;
    if (next != null) {
      boolean exceeded =
          kmDelta != null && kmDelta.signum() > 0 || dayDelta != null && dayDelta > 0;
      state = exceeded ? PlanState.LATE : PlanState.ON_TIME;
    } else {
      boolean passed =
          plan.plannedKm() != null
                  && plan.currentKm() != null
                  && plan.currentKm().compareTo(plan.plannedKm()) >= 0
              || plan.plannedDate() != null && plan.plannedDate().isBefore(today);
      state = passed ? PlanState.OVERDUE : PlanState.OPEN;
    }
    return new MaintenancePlanRowResponse(
        plan.vehicleId(),
        plan.plate(),
        plan.serviceDate(),
        plan.serviceKm(),
        plan.plannedKm(),
        plan.plannedDate(),
        doneKm,
        doneDate,
        kmDelta,
        dayDelta,
        state);
  }

  // ---------------------------------------------------- R.36 bakım-onarım gider dökümü

  @Transactional(readOnly = true)
  public MaintenanceCostsReportResponse maintenanceCosts(FleetReportFilter filter) {
    ensurePeriod(filter);
    Map<String, Object> params = new HashMap<>();
    String clause = scopeClause(filter, "e.branch_id", "e.company_id", params, false);
    params.put("from", filter.from());
    params.put("to", filter.to());
    if (filter.vehicleId() != null) {
      clause += " and e.vehicle_id = :vehicle";
      params.put("vehicle", filter.vehicleId());
    }
    List<Object[]> result =
        query(
            """
            select e.id, e.expense_date, e.vehicle_id, v.plate, e.kind, ms.service_name,
                   a.name, e.description, e.odometer_km, e.receipt_no, e.tl_amount,
                   case when e.net_amount is null or e.amount = 0 then e.tl_amount
                        else round(e.tl_amount * e.net_amount / e.amount, 2) end
            from vehicle_expense e
              join vehicle v on v.id = e.vehicle_id
              left join account a on a.id = e.supplier_account_id
              left join maintenance_service ms on ms.vehicle_expense_id = e.id
                   and ms.deleted = false and ms.status = 'ACTIVE'
            where e.deleted = false and e.kind in ('MAINTENANCE', 'REPAIR', 'TIRE')
              and e.expense_date between :from and :to %s
            order by e.expense_date desc, v.plate, e.id
            """
                .formatted(clause),
            params,
            ROW_LIMIT);
    List<MaintenanceCostRowResponse> rows = new ArrayList<>();
    BigDecimal maintenance = BigDecimal.ZERO;
    BigDecimal repair = BigDecimal.ZERO;
    BigDecimal tyre = BigDecimal.ZERO;
    BigDecimal gross = BigDecimal.ZERO;
    for (Object[] r : result) {
      String kind = text(r[4]);
      BigDecimal net = nz(decimal(r[11]));
      BigDecimal tl = nz(decimal(r[10]));
      gross = gross.add(tl);
      switch (kind) {
        case "MAINTENANCE" -> maintenance = maintenance.add(net);
        case "REPAIR" -> repair = repair.add(net);
        default -> tyre = tyre.add(net);
      }
      rows.add(
          new MaintenanceCostRowResponse(
              uuid(r[0]),
              date(r[1]),
              uuid(r[2]),
              text(r[3]),
              kind,
              text(r[5]),
              text(r[6]),
              text(r[7]),
              decimal(r[8]),
              text(r[9]),
              FinancialMask.value(tl),
              FinancialMask.value(net)));
    }
    return new MaintenanceCostsReportResponse(
        filter.from(),
        filter.to(),
        rows,
        FinancialMask.value(maintenance),
        FinancialMask.value(repair),
        FinancialMask.value(tyre),
        FinancialMask.value(maintenance.add(repair).add(tyre)),
        FinancialMask.value(gross));
  }

  // ------------------------------------------------------------------------ yardımcılar

  private static boolean within(LocalDate date, FleetReportFilter filter) {
    return date != null && !date.isBefore(filter.from()) && !date.isAfter(filter.to());
  }

  private void ensurePeriod(FleetReportFilter filter) {
    if (filter.to().isBefore(filter.from())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_INVALID", "Bitiş tarihi başlangıçtan önce olamaz.");
    }
    if (filter.from().plusDays(MAX_PERIOD_DAYS).isBefore(filter.to())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_TOO_LONG", "Rapor dönemi en çok 5 yıl olabilir.");
    }
  }

  /** Kapsamdaki araçlar; plakaya göre sıralı ve en çok {@value #VEHICLE_LIMIT}. */
  private List<VehicleRef> vehicles(FleetReportFilter filter, String kind) {
    Map<String, Object> params = new HashMap<>();
    String clause = scopeClause(filter, "v.branch_id", "b.company_id", params, true);
    if (filter.vehicleId() != null) {
      clause += " and v.id = :vehicle";
      params.put("vehicle", filter.vehicleId());
    }
    if (kind != null) {
      clause += " and v.kind = :kind";
      params.put("kind", kind);
    }
    List<VehicleRef> result = new ArrayList<>();
    for (Object[] r :
        query(
            "select v.id, v.plate, v.kind from vehicle v left join branch b on b.id = v.branch_id"
                + " where v.deleted = false "
                + clause
                + " order by v.plate",
            params,
            VEHICLE_LIMIT)) {
      result.add(new VehicleRef(uuid(r[0]), text(r[1]), text(r[2])));
    }
    return result;
  }

  /**
   * Şirket ve iş yeri kapsamı; yalnız çağıranın verdiği sabit kolon adları birleştirilir, değerler
   * bağlı parametredir. {@code allowNoBranch} araç gibi iş yeri boş olabilen kayıtlarda şubesizi
   * LIMITED kullanıcıya da gösterir (tek bir iş yeri açıkça seçilmediyse).
   */
  private String scopeClause(
      FleetReportFilter filter,
      String branchColumn,
      String companyColumn,
      Map<String, Object> params,
      boolean allowNoBranch) {
    BranchFilter branch =
        scope.filter(
            filter.companyId(), filter.branchId() == null ? null : List.of(filter.branchId()));
    StringBuilder clause = new StringBuilder();
    if (branch.companyId() != null) {
      clause.append(" and ").append(companyColumn).append(" = :company");
      params.put("company", branch.companyId());
    }
    if (filter.branchId() != null) {
      clause.append(" and ").append(branchColumn).append(" = :branch");
      params.put("branch", filter.branchId());
    } else if (!branch.allBranches()) {
      clause.append(" and (");
      if (allowNoBranch) {
        clause.append(branchColumn).append(" is null or ");
      }
      clause.append(branchColumn).append(" in (:branches))");
      params.put("branches", branch.branchIds());
    }
    return clause.toString();
  }

  @SuppressWarnings("unchecked")
  private List<Object[]> query(String sql, Map<String, Object> params, int limit) {
    var query = em.createNativeQuery(sql + " limit " + limit);
    params.forEach(query::setParameter);
    return query.getResultList();
  }

  private static Map<String, Object> with(Map<String, Object> params, String key, Object value) {
    params.put(key, value);
    return params;
  }

  private static BigDecimal ratio(BigDecimal amount, BigDecimal base) {
    return base == null || base.signum() <= 0
        ? null
        : amount.divide(base, SCALE, RoundingMode.HALF_UP);
  }

  private static BigDecimal nz(BigDecimal value) {
    return value == null ? BigDecimal.ZERO : value;
  }

  private static UUID uuid(Object value) {
    if (value == null) {
      return null;
    }
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }

  private static String text(Object value) {
    return value == null ? null : value.toString();
  }

  private static BigDecimal decimal(Object value) {
    if (value == null) {
      return null;
    }
    return value instanceof BigDecimal d ? d : new BigDecimal(value.toString());
  }

  private static LocalDate date(Object value) {
    if (value == null) {
      return null;
    }
    if (value instanceof LocalDate d) {
      return d;
    }
    if (value instanceof java.sql.Date d) {
      return d.toLocalDate();
    }
    if (value instanceof Timestamp t) {
      return t.toLocalDateTime().toLocalDate();
    }
    if (value instanceof Instant i) {
      return LocalDate.ofInstant(i, java.time.ZoneOffset.UTC);
    }
    return LocalDate.parse(value.toString().substring(0, 10));
  }
}
