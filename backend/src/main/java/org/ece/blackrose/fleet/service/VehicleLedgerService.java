package org.ece.blackrose.fleet.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.service.LedgerSupport.Period;
import org.ece.blackrose.fleet.web.FuelAllocationDtos.FuelAllocationResponse;
import org.ece.blackrose.fleet.web.FuelAllocationDtos.FuelAllocationSummaryResponse;
import org.ece.blackrose.fleet.web.FuelAllocationDtos.FuelTripResponse;
import org.ece.blackrose.fleet.web.LedgerDtos.LedgerEntryResponse;
import org.ece.blackrose.fleet.web.LedgerDtos.VehicleDriverBreakdownResponse;
import org.ece.blackrose.fleet.web.LedgerDtos.VehicleLedgerResponse;
import org.ece.blackrose.fleet.web.LedgerDtos.VehicleLedgerSummaryResponse;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Araç dökümü (P7-B3, 7.1, 7.5, 7.6): sefer, araç masrafı (yakıt dahil), sefer gideri, sürücü
 * masrafı ve masraf payları tek kronolojik uçta. Dorse de araç kaydıdır; aynı uç çalışır. Başlıkta
 * km, litre ve L/100 km {@link FuelAllocationService} özetinden alınır (aynı rakamlar). Hiçbir
 * sonuç saklanmaz.
 */
@Service
public class VehicleLedgerService {

  private static final int SCALE = 2;

  private final VehicleRepository vehicles;
  private final BranchScopeService scope;
  private final FuelAllocationService fuel;
  private final List<LedgerEntrySource> sources;
  private final ShipmentRevenueProvider revenues;
  private final TenantClock clock;

  public VehicleLedgerService(
      VehicleRepository vehicles,
      BranchScopeService scope,
      FuelAllocationService fuel,
      List<LedgerEntrySource> sources,
      ShipmentRevenueProvider revenues,
      TenantClock clock) {
    this.vehicles = vehicles;
    this.scope = scope;
    this.fuel = fuel;
    this.sources = sources;
    this.revenues = revenues;
    this.clock = clock;
  }

  /** {@code type}: boş = hepsi, {@code EXPENSE} = yalnız giderler, ya da tek tür adı. */
  @Transactional(readOnly = true)
  public VehicleLedgerResponse ledger(
      UUID vehicleId, String type, LocalDate from, LocalDate to, Pageable pageable) {
    Set<LedgerEntryType> wanted = LedgerEntryType.parse(type);
    Period period = LedgerSupport.period(from, to, clock.today());
    Vehicle vehicle = visible(vehicleId);
    List<LedgerEntry> all =
        LedgerSupport.collect(
            sources,
            java.util.EnumSet.allOf(LedgerEntryType.class),
            source -> source.vehicleEntries(vehicleId, period.from(), period.to()));
    FuelAllocationSummaryResponse fuelSummary =
        fuel.vehicleAllocation(vehicleId, period.from(), period.to()).summary();
    VehicleLedgerSummaryResponse summary = summary(vehicle, period, all, fuelSummary);
    List<LedgerEntry> filtered = all.stream().filter(e -> wanted.contains(e.type())).toList();
    Page<LedgerEntryResponse> page = LedgerSupport.page(filtered, pageable);
    return new VehicleLedgerResponse(
        summary,
        page.getContent(),
        page.getNumber(),
        page.getSize(),
        page.getTotalElements(),
        page.getTotalPages());
  }

  /** Aracın sürücü başına sefer, km, yakıt ve sürücü masrafı kırılımı. */
  @Transactional(readOnly = true)
  public List<VehicleDriverBreakdownResponse> driverBreakdown(
      UUID vehicleId, LocalDate from, LocalDate to) {
    Period period = LedgerSupport.period(from, to, clock.today());
    visible(vehicleId);
    List<LedgerEntry> all =
        LedgerSupport.collect(
            sources,
            Set.of(LedgerEntryType.TRIP, LedgerEntryType.DRIVER_EXPENSE),
            source -> source.vehicleEntries(vehicleId, period.from(), period.to()));
    FuelAllocationResponse allocation =
        fuel.vehicleAllocation(vehicleId, period.from(), period.to());
    Map<UUID, Row> rows = new LinkedHashMap<>();
    for (LedgerEntry entry : all) {
      Row row = rows.computeIfAbsent(entry.driverId(), id -> new Row(entry));
      if (entry.type() == LedgerEntryType.TRIP && !"CANCELLED".equals(entry.status())) {
        row.trips++;
        row.km = row.km.add(entry.km() == null ? BigDecimal.ZERO : entry.km());
      } else if (entry.type() == LedgerEntryType.DRIVER_EXPENSE && entry.amountTl() != null) {
        row.expense = row.expense.add(entry.amountTl());
      }
    }
    for (FuelTripResponse trip : allocation.trips()) {
      Row row =
          rows.computeIfAbsent(trip.driverId(), id -> new Row(trip.driverId(), trip.driverName()));
      row.fuelKm = row.fuelKm.add(trip.km());
      row.liters = row.liters.add(trip.liters());
      if (trip.amountTl() != null) {
        row.fuelTl = row.fuelTl.add(trip.amountTl());
      }
    }
    List<VehicleDriverBreakdownResponse> result = new ArrayList<>();
    rows.values().stream()
        .sorted(
            java.util.Comparator.comparing(
                (Row r) -> r.name, java.util.Comparator.nullsLast(String::compareTo)))
        .forEach(
            r ->
                result.add(
                    new VehicleDriverBreakdownResponse(
                        r.driverId,
                        r.name,
                        r.trips,
                        r.km,
                        r.liters,
                        FuelAllocationService.per100(r.liters, r.fuelKm),
                        FinancialMask.value(r.fuelTl),
                        FinancialMask.value(r.expense))));
    return result;
  }

  private Vehicle visible(UUID vehicleId) {
    Vehicle vehicle =
        vehicles
            .findById(vehicleId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı."));
    scope.requireVisible(vehicle.getBranchId());
    return vehicle;
  }

  private VehicleLedgerSummaryResponse summary(
      Vehicle vehicle,
      Period period,
      List<LedgerEntry> all,
      FuelAllocationSummaryResponse fuelSummary) {
    List<LedgerEntry> trips =
        all.stream()
            .filter(e -> e.type() == LedgerEntryType.TRIP && !"CANCELLED".equals(e.status()))
            .toList();
    BigDecimal expense = LedgerSupport.expenseTotal(all);
    BigDecimal revenue = FinancialMask.visible() ? revenue(vehicle.getId(), trips) : null;
    BigDecimal net = revenue == null ? null : revenue.subtract(expense);
    BigDecimal km = fuelSummary.totalKm();
    BigDecimal costPerKm = km.signum() > 0 ? expense.divide(km, SCALE, RoundingMode.HALF_UP) : null;
    return new VehicleLedgerSummaryResponse(
        vehicle.getId(),
        vehicle.getPlate(),
        period.from(),
        period.to(),
        km,
        fuelSummary.totalLiters(),
        fuelSummary.litersPer100Km(),
        fuelSummary.tlPerKm(),
        FinancialMask.value(costPerKm),
        trips.size(),
        FinancialMask.value(revenue),
        FinancialMask.value(expense),
        FinancialMask.value(net));
  }

  /**
   * Aracın etaplarındaki seferlerin geliri: kârlılık tabanının (ProfitBasis) yalnız bu araca düşen
   * etap payları (km oranı). Dorse pay almaz; filo toplamı yönetim kârlılık raporuyla aynıdır.
   */
  BigDecimal revenue(UUID vehicleId, List<LedgerEntry> trips) {
    return revenues(Map.of(vehicleId, trips)).get(vehicleId);
  }

  /** Birden çok aracın geliri tek taban çağrısıyla (R.24); her araç için anahtar döner. */
  Map<UUID, BigDecimal> revenues(Map<UUID, List<LedgerEntry>> tripsByVehicle) {
    Set<UUID> shipmentIds = new HashSet<>();
    tripsByVehicle.values().forEach(list -> list.forEach(t -> shipmentIds.add(t.shipmentId())));
    Map<UUID, Map<UUID, BigDecimal>> shares = revenues.vehicleShares(shipmentIds);
    Map<UUID, BigDecimal> result = new HashMap<>();
    tripsByVehicle.forEach(
        (vehicleId, trips) -> {
          Set<UUID> own = new HashSet<>();
          trips.forEach(t -> own.add(t.shipmentId()));
          BigDecimal total = BigDecimal.ZERO;
          for (UUID id : own) {
            total =
                total.add(
                    shares.getOrDefault(id, Map.of()).getOrDefault(vehicleId, BigDecimal.ZERO));
          }
          result.put(vehicleId, total.setScale(SCALE, RoundingMode.HALF_UP));
        });
    return result;
  }

  private static final class Row {
    private final UUID driverId;
    private final String name;
    private int trips;
    private BigDecimal km = BigDecimal.ZERO;
    private BigDecimal fuelKm = BigDecimal.ZERO;
    private BigDecimal liters = BigDecimal.ZERO;
    private BigDecimal fuelTl = BigDecimal.ZERO;
    private BigDecimal expense = BigDecimal.ZERO;

    Row(LedgerEntry entry) {
      this(entry.driverId(), entry.driverName());
    }

    Row(UUID driverId, String name) {
      this.driverId = driverId;
      this.name = name;
    }
  }
}
