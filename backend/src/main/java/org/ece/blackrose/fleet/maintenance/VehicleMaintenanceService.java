package org.ece.blackrose.fleet.maintenance;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.MountedTyre;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.OpenBreakdown;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.VehicleMaintenanceResponse;
import org.ece.blackrose.fleet.maintenance.MaintenanceRepositories.ServiceRecordRepository;
import org.ece.blackrose.fleet.maintenance.MaintenanceRepositories.TyreMountRepository;
import org.ece.blackrose.fleet.maintenance.MaintenanceRepositories.TyreRepository;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.MaintenanceState;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Araç detayındaki bakım durumu (P7-B5): son periyodik bakım ve ondan bu yana km, sonraki bakım
 * (1.000 km ya da 15 gün kala yaklaşıyor, geçilince gecikti), takılı lastiklerin kullanım km'si ve
 * süren duruş. {@link #due} bakımı yaklaşan/geciken araçları listeler.
 */
@Service
public class VehicleMaintenanceService {

  private final VehicleRepository vehicles;
  private final ServiceRecordRepository services;
  private final TyreMountRepository mounts;
  private final TyreRepository tyres;
  private final BreakdownService breakdowns;
  private final BranchScopeService scope;
  private final TenantClock clock;

  public VehicleMaintenanceService(
      VehicleRepository vehicles,
      ServiceRecordRepository services,
      TyreMountRepository mounts,
      TyreRepository tyres,
      BreakdownService breakdowns,
      BranchScopeService scope,
      TenantClock clock) {
    this.vehicles = vehicles;
    this.services = services;
    this.mounts = mounts;
    this.tyres = tyres;
    this.breakdowns = breakdowns;
    this.scope = scope;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public VehicleMaintenanceResponse status(UUID vehicleId) {
    Vehicle vehicle =
        vehicles
            .findById(vehicleId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı."));
    scope.requireVisible(vehicle.getBranchId());
    ServiceRecord last = services.periodicOf(List.of(vehicleId)).stream().findFirst().orElse(null);
    Instant now = Instant.now();
    Breakdown open = breakdowns.downAt(List.of(vehicleId), now).get(vehicleId);
    List<MountedTyre> mounted = mountedTyres(vehicle);
    BigDecimal usage =
        mounted.stream().map(MountedTyre::kmUsed).reduce(BigDecimal.ZERO, BigDecimal::add);
    return response(
        vehicle,
        last,
        mounted,
        usage,
        open == null
            ? null
            : new OpenBreakdown(
                open.getId(),
                open.getType(),
                open.getOccurredAt(),
                MaintenanceRules.minutes(open.getOccurredAt(), open.getServiceOutAt(), now)));
  }

  /** Bakımı yaklaşan ya da geciken (kapsamdaki) araçlar; gecikenler önce. */
  @Transactional(readOnly = true)
  public List<VehicleMaintenanceResponse> due() {
    Set<UUID> allowed = scope.allowedOrNull();
    Map<UUID, Vehicle> byId = new HashMap<>();
    vehicles.findAll().stream()
        .filter(
            v -> v.getBranchId() == null || allowed == null || allowed.contains(v.getBranchId()))
        .forEach(v -> byId.put(v.getId(), v));
    if (byId.isEmpty()) {
      return List.of();
    }
    Map<UUID, ServiceRecord> latest = new HashMap<>();
    services.periodicOf(byId.keySet()).forEach(s -> latest.putIfAbsent(s.getVehicleId(), s));
    List<VehicleMaintenanceResponse> result = new ArrayList<>();
    for (ServiceRecord record : latest.values()) {
      VehicleMaintenanceResponse row =
          response(byId.get(record.getVehicleId()), record, List.of(), BigDecimal.ZERO, null);
      if (row.state() == MaintenanceState.DUE_SOON || row.state() == MaintenanceState.OVERDUE) {
        result.add(row);
      }
    }
    result.sort(
        Comparator.comparing(
                (VehicleMaintenanceResponse r) -> r.state() != MaintenanceState.OVERDUE)
            .thenComparing(VehicleMaintenanceResponse::plate));
    return result;
  }

  private VehicleMaintenanceResponse response(
      Vehicle vehicle,
      ServiceRecord last,
      List<MountedTyre> mounted,
      BigDecimal usage,
      OpenBreakdown open) {
    BigDecimal currentKm = vehicle.getOdometerKm();
    LocalDate today = clock.today();
    BigDecimal nextKm = last == null ? null : last.getNextDueKm();
    LocalDate nextDate = last == null ? null : last.getNextDueDate();
    return new VehicleMaintenanceResponse(
        vehicle.getId(),
        vehicle.getPlate(),
        currentKm,
        last == null ? null : last.getId(),
        last == null ? null : last.getServiceDate(),
        last == null ? null : last.getOdometerKm(),
        last == null || currentKm == null ? null : currentKm.subtract(last.getOdometerKm()),
        nextKm,
        nextDate,
        MaintenanceRules.kmRemaining(nextKm, currentKm),
        nextDate == null ? null : ChronoUnit.DAYS.between(today, nextDate),
        MaintenanceRules.state(nextKm, nextDate, currentKm, today),
        mounted,
        usage,
        open);
  }

  private List<MountedTyre> mountedTyres(Vehicle vehicle) {
    List<TyreMount> open =
        mounts.findByVehicleIdAndRemovedOnIsNullOrderByMountedOn(vehicle.getId());
    Map<UUID, Tyre> byId = new HashMap<>();
    tyres
        .findAllById(open.stream().map(TyreMount::getTyreId).toList())
        .forEach(t -> byId.put(t.getId(), t));
    List<MountedTyre> result = new ArrayList<>();
    for (TyreMount mount : open) {
      Tyre tyre = byId.get(mount.getTyreId());
      result.add(
          new MountedTyre(
              mount.getTyreId(),
              tyre.getBrand(),
              tyre.getSize(),
              tyre.getSerialNo(),
              mount.getPosition(),
              mount.getMountedOn(),
              mount.getMountKm(),
              MaintenanceRules.tyreKm(mount.getMountKm(), null, vehicle.getOdometerKm())));
    }
    return result;
  }
}
