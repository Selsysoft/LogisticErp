package org.ece.blackrose.fleet.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.FleetTypes.OperationStatus;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleKind;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleStatus;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleOperationOverride;
import org.ece.blackrose.fleet.maintenance.BreakdownService;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleOperationOverrideRepository;
import org.ece.blackrose.fleet.service.VehicleTripFactsProvider.TripFacts;
import org.ece.blackrose.fleet.web.FleetDtos.SetVehicleOperationRequest;
import org.ece.blackrose.fleet.web.FleetDtos.VehicleOperationResponse;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Araç operasyon durumu (P6-B10, 4.3). Durum türetilir; yalnız "Boş dönüşte" ve "Garajda" elle
 * yazılır. Öncelik: yüklü yolda, bakım/hizmet dışı, elle yazım (son tesliminden yeniyse), son
 * teslim (boşaltıldı - müsait), hiçbiri yoksa garajda. Yeni etap ataması elle yazımı kapatır.
 * Dorselerde durum yoktur (null).
 */
@Service
public class VehicleOperationStatusService {

  private static final Set<OperationStatus> MANUAL =
      EnumSet.of(OperationStatus.EMPTY_RETURN, OperationStatus.AT_GARAGE);
  private static final Set<OperationStatus> LOCKED =
      EnumSet.of(
          OperationStatus.LOADED_EN_ROUTE,
          OperationStatus.IN_MAINTENANCE,
          OperationStatus.OUT_OF_SERVICE);

  private final VehicleOperationOverrideRepository overrides;
  private final VehicleTripFactsProvider trips;
  private final FleetRegistryService registry;
  private final AuditService audit;
  private final BreakdownService breakdowns;

  public VehicleOperationStatusService(
      VehicleOperationOverrideRepository overrides,
      VehicleTripFactsProvider trips,
      FleetRegistryService registry,
      AuditService audit,
      BreakdownService breakdowns) {
    this.breakdowns = breakdowns;
    this.overrides = overrides;
    this.trips = trips;
    this.registry = registry;
    this.audit = audit;
  }

  /** Listelenen sayfa ile araç başına durum. */
  public record OperationPage(Page<Vehicle> page, Map<UUID, VehicleOperationResponse> operations) {}

  /** Saf türetme kuralı; dorse için null. */
  static VehicleOperationResponse derive(
      Vehicle vehicle, TripFacts trip, VehicleOperationOverride manual) {
    return derive(vehicle, trip, manual, false);
  }

  /**
   * {@code down}: araç şu an arıza/duruşta (P7-B5, servisten çıkışı girilmemiş); yüklü yolda
   * değilse bakımda sayılır.
   */
  static VehicleOperationResponse derive(
      Vehicle vehicle, TripFacts trip, VehicleOperationOverride manual, boolean down) {
    if (vehicle.getKind() == VehicleKind.TRAILER) {
      return null;
    }
    if (trip != null && trip.onRoad()) {
      return new VehicleOperationResponse(
          OperationStatus.LOADED_EN_ROUTE,
          null,
          null,
          null,
          trip.expectedAt(),
          trip.expectedPlace());
    }
    if (down || vehicle.getStatus() == VehicleStatus.MAINTENANCE) {
      return plain(OperationStatus.IN_MAINTENANCE);
    }
    if (vehicle.getStatus() == VehicleStatus.OUT_OF_SERVICE) {
      return plain(OperationStatus.OUT_OF_SERVICE);
    }
    Instant deliveredAt = trip == null ? null : trip.lastDeliveredAt();
    if (manual != null && (deliveredAt == null || !manual.getSetAt().isBefore(deliveredAt))) {
      boolean returning = manual.getStatus() == OperationStatus.EMPTY_RETURN;
      return new VehicleOperationResponse(
          manual.getStatus(),
          returning ? manual.getNote() : null,
          returning ? null : manual.getNote(),
          manual.getSetAt(),
          null,
          null);
    }
    if (trip != null && trip.lastDeliveredPlace() != null) {
      return new VehicleOperationResponse(
          OperationStatus.UNLOADED_AVAILABLE,
          trip.lastDeliveredPlace(),
          null,
          deliveredAt,
          null,
          null);
    }
    return plain(OperationStatus.AT_GARAGE);
  }

  private static VehicleOperationResponse plain(OperationStatus status) {
    return new VehicleOperationResponse(status, null, null, null, null, null);
  }

  /** Üç sorguyla (araç sayısından bağımsız) verilen araçların durumu; dorselerde girdi yok. */
  @Transactional(readOnly = true)
  public Map<UUID, VehicleOperationResponse> resolve(Collection<Vehicle> list) {
    List<UUID> ids =
        list.stream().filter(v -> v.getKind() != VehicleKind.TRAILER).map(Vehicle::getId).toList();
    if (ids.isEmpty()) {
      return Map.of();
    }
    Map<UUID, TripFacts> facts = trips.tripFacts(ids);
    Map<UUID, VehicleOperationOverride> manual =
        overrides.findByVehicleIdIn(ids).stream()
            .collect(Collectors.toMap(VehicleOperationOverride::getVehicleId, Function.identity()));
    Set<UUID> down = breakdowns.downAt(ids, Instant.now()).keySet();
    Map<UUID, VehicleOperationResponse> result = new HashMap<>();
    for (Vehicle vehicle : list) {
      VehicleOperationResponse operation =
          derive(
              vehicle,
              facts.get(vehicle.getId()),
              manual.get(vehicle.getId()),
              down.contains(vehicle.getId()));
      if (operation != null) {
        result.put(vehicle.getId(), operation);
      }
    }
    return result;
  }

  @Transactional(readOnly = true)
  public VehicleOperationResponse of(Vehicle vehicle) {
    return resolve(List.of(vehicle)).get(vehicle.getId());
  }

  /**
   * Araç listesi. Durum süzgeci türetilmiş değere dayandığından süzgeç varsa tüm eşleşenler okunup
   * bellekte süzülür ve sayfalanır (filo birkaç yüz araçtır).
   */
  @Transactional(readOnly = true)
  public OperationPage list(
      String search,
      VehicleKind kind,
      VehicleStatus status,
      Set<OperationStatus> wanted,
      Pageable pageable) {
    if (wanted == null || wanted.isEmpty()) {
      Page<Vehicle> page = registry.listVehicles(search, kind, status, pageable);
      return new OperationPage(page, resolve(page.getContent()));
    }
    Page<Vehicle> all =
        registry.listVehicles(
            search, kind, status, PageRequest.of(0, Integer.MAX_VALUE, pageable.getSort()));
    Map<UUID, VehicleOperationResponse> operations = resolve(all.getContent());
    List<Vehicle> matching =
        all.getContent().stream()
            .filter(
                v -> {
                  VehicleOperationResponse op = operations.get(v.getId());
                  return op != null && wanted.contains(op.status());
                })
            .toList();
    int from = (int) Math.min(pageable.getOffset(), matching.size());
    int to = Math.min(from + pageable.getPageSize(), matching.size());
    Page<Vehicle> page = new PageImpl<>(matching.subList(from, to), pageable, matching.size());
    return new OperationPage(page, operations);
  }

  /** Elle "Boş dönüşte" / "Garajda" yazımı (FLEET_EDIT; yetki denetleyicide). */
  @Transactional
  public VehicleOperationResponse set(UUID vehicleId, SetVehicleOperationRequest request) {
    Vehicle vehicle = registry.getVehicle(vehicleId);
    if (!MANUAL.contains(request.status())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "OPERATION_STATUS_NOT_MANUAL",
          "Yalnız \"Boş dönüşte\" ve \"Garajda\" elle seçilebilir.");
    }
    VehicleOperationResponse current = of(vehicle);
    if (current == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "OPERATION_STATUS_TRAILER",
          "Dorse için operasyon durumu tutulmaz.");
    }
    if (LOCKED.contains(current.status())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "OPERATION_STATUS_LOCKED",
          "Yolda, bakımda ya da kullanım dışı araç için durum elle değiştirilemez.");
    }
    String note = request.note() == null || request.note().isBlank() ? null : request.note().trim();
    Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    VehicleOperationOverride row = overrides.findByVehicleId(vehicleId).orElse(null);
    if (row == null) {
      overrides.save(new VehicleOperationOverride(vehicleId, request.status(), note, now));
    } else {
      row.change(request.status(), note, now);
    }
    audit.record(
        AuditEvent.VEHICLE_OPERATION_STATUS_SET,
        "VEHICLE:" + vehicle.getPlate(),
        request.status() + (note == null ? "" : ": " + note));
    return of(vehicle);
  }

  /** Elle yazımı kaldırır; durum türetilmiş değere döner. */
  @Transactional
  public VehicleOperationResponse clear(UUID vehicleId) {
    Vehicle vehicle = registry.getVehicle(vehicleId);
    overrides
        .findByVehicleId(vehicleId)
        .ifPresent(
            row -> {
              row.markDeleted();
              audit.record(
                  AuditEvent.VEHICLE_OPERATION_STATUS_SET,
                  "VEHICLE:" + vehicle.getPlate(),
                  "CLEARED");
            });
    return of(vehicle);
  }

  /** Yeni etap ataması: aracın elle durumu sıfırlanır (atama zaten sefer günlüğünde). */
  @Transactional
  public void resetOnAssignment(UUID vehicleId) {
    if (vehicleId == null) {
      return;
    }
    overrides.findByVehicleId(vehicleId).ifPresent(VehicleOperationOverride::markDeleted);
  }
}
