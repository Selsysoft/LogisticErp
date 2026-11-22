package org.ece.blackrose.fleet.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.completeness.CompletenessService;
import org.ece.blackrose.common.completeness.CompletenessTypes.MissingItem;
import org.ece.blackrose.common.completeness.CompletenessTypes.Subject;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.DriverActivity;
import org.ece.blackrose.fleet.domain.FleetTypes.DriverStatus;
import org.ece.blackrose.fleet.repository.DriverOverviewQuery;
import org.ece.blackrose.fleet.repository.DriverOverviewQuery.CurrentVehicle;
import org.ece.blackrose.tenant.TenantClock;
import org.ece.blackrose.tenant.TenantContext;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sürücü liste verisi (P4b-B2a, karar 6–7; D-19): bugünkü durum, güncel araç, bekleyen avans talebi
 * masraf onayı ve izin talebi sayıları, ayın sürüş günü. Sayfa başına her veri tek sorgu (N+1 yok).
 */
@Service
public class DriverOverviewService {

  /** Bir sürücünün liste verisi; {@code activity} ayrılmış sürücüde boş. */
  public record DriverStats(
      DriverActivity activity,
      UUID currentVehicleId,
      String currentVehiclePlate,
      int pendingAdvanceRequests,
      int pendingExpenseApprovals,
      int pendingLeaveRequests,
      int drivingDays,
      List<MissingItem> missing) {

    static final DriverStats EMPTY = new DriverStats(null, null, null, 0, 0, 0, 0, List.of());
  }

  private final DriverOverviewQuery query;
  private final TenantClock clock;
  private final TenantRepository tenants;
  private final CompletenessService completeness;

  public DriverOverviewService(
      DriverOverviewQuery query,
      TenantClock clock,
      TenantRepository tenants,
      CompletenessService completeness) {
    this.completeness = completeness;
    this.query = query;
    this.clock = clock;
    this.tenants = tenants;
  }

  /** {@code month} boşsa firmanın bu ayı. */
  @Transactional(readOnly = true)
  public Map<UUID, DriverStats> stats(Collection<Driver> drivers, YearMonth month) {
    Map<UUID, DriverStats> result = new HashMap<>();
    if (drivers.isEmpty()) {
      return result;
    }
    LocalDate today = clock.today();
    YearMonth period = month == null ? YearMonth.from(today) : month;
    List<UUID> ids = drivers.stream().map(Driver::getId).toList();
    Map<UUID, CurrentVehicle> vehicles = query.currentVehicles(ids, today);
    Set<UUID> onTrip = query.onTrip(ids);
    Map<UUID, Integer> advances = query.pendingAdvanceRequests(ids);
    Map<UUID, Integer> expenses = query.pendingExpenses(ids);
    Map<UUID, Integer> leaves = query.pendingLeaveRequests(ids);
    Set<UUID> onLeave = query.onApprovedLeave(ids, today);
    Map<UUID, Integer> days =
        query.drivingDays(ids, period.atDay(1), period.atEndOfMonth(), zone());
    // P5-B5: eksikler tek sorguda.
    Map<UUID, List<MissingItem>> missing = completeness.missing(Subject.DRIVER, ids);
    for (Driver driver : drivers) {
      UUID id = driver.getId();
      CurrentVehicle vehicle = vehicles.get(id);
      result.put(
          id,
          new DriverStats(
              activity(driver, onTrip.contains(id), onLeave.contains(id)),
              vehicle == null ? null : vehicle.vehicleId(),
              vehicle == null ? null : vehicle.plate(),
              advances.getOrDefault(id, 0),
              expenses.getOrDefault(id, 0),
              leaves.getOrDefault(id, 0),
              days.getOrDefault(id, 0),
              missing.getOrDefault(id, List.of())));
    }
    return result;
  }

  public static DriverStats empty() {
    return DriverStats.EMPTY;
  }

  /**
   * Yolda olmak önce gelir; izin sürücü durumundan ya da bugünü kapsayan onaylı izin talebinden
   * türetilir (P4b-B2b).
   */
  static DriverActivity activity(Driver driver, boolean onTrip, boolean approvedLeave) {
    if (driver.getStatus() == DriverStatus.LEFT) {
      return null;
    }
    if (onTrip) {
      return DriverActivity.ON_TRIP;
    }
    return driver.getStatus() == DriverStatus.ON_LEAVE || approvedLeave
        ? DriverActivity.ON_LEAVE
        : DriverActivity.AVAILABLE;
  }

  private String zone() {
    String code = TenantContext.currentCode().orElseThrow();
    return tenants.findByCode(code).orElseThrow().getTimeZone();
  }
}
