package org.ece.blackrose.fleet.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.TractorTrailerAssignment;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleDriverAssignment;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.TractorTrailerAssignmentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleDriverAssignmentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.web.FleetDtos.VehiclePairing;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Araç listesi sayfası için güncel eşlemeler (Araçlar "Takımlar" görünümü): çekici → dorse, dorse →
 * çekici, araç → sabit sürücü. Güncel = {@code valid_to} boş (V42 kısmi tekil dizinleri). Sayfa
 * başına sabit sayıda sorgu (N+1 yok); karşı aracın plakası ve sürücü adı toplu okunur.
 */
@Service
public class VehiclePairingQuery {

  private final TractorTrailerAssignmentRepository trailers;
  private final VehicleDriverAssignmentRepository drivers;
  private final VehicleRepository vehicles;
  private final DriverRepository driverCards;

  public VehiclePairingQuery(
      TractorTrailerAssignmentRepository trailers,
      VehicleDriverAssignmentRepository drivers,
      VehicleRepository vehicles,
      DriverRepository driverCards) {
    this.trailers = trailers;
    this.drivers = drivers;
    this.vehicles = vehicles;
    this.driverCards = driverCards;
  }

  /** Sayfadaki araçların eşlemesi; eşlemesi olmayan araç haritada yer almaz. */
  @Transactional(readOnly = true)
  public Map<UUID, VehiclePairing> of(Collection<Vehicle> page) {
    if (page.isEmpty()) {
      return Map.of();
    }
    Set<UUID> ids = page.stream().map(Vehicle::getId).collect(Collectors.toSet());
    List<TractorTrailerAssignment> asTractor = trailers.findByTractorIdInAndValidToIsNull(ids);
    List<TractorTrailerAssignment> asTrailer = trailers.findByTrailerIdInAndValidToIsNull(ids);
    List<VehicleDriverAssignment> withDriver = drivers.findByVehicleIdInAndValidToIsNull(ids);

    Set<UUID> otherIds = new HashSet<>();
    asTractor.forEach(a -> otherIds.add(a.getTrailerId()));
    asTrailer.forEach(a -> otherIds.add(a.getTractorId()));
    Map<UUID, String> plates = new HashMap<>();
    page.forEach(v -> plates.put(v.getId(), v.getPlate()));
    otherIds.removeAll(plates.keySet());
    if (!otherIds.isEmpty()) {
      vehicles.findAllById(otherIds).forEach(v -> plates.put(v.getId(), v.getPlate()));
    }
    Map<UUID, String> driverNames =
        withDriver.isEmpty()
            ? Map.of()
            : driverCards
                .findAllById(
                    new ArrayList<>(
                        withDriver.stream()
                            .map(VehicleDriverAssignment::getDriverId)
                            .collect(Collectors.toSet())))
                .stream()
                .collect(Collectors.toMap(Driver::getId, Driver::getFullName));

    Map<UUID, TractorTrailerAssignment> trailerOf =
        asTractor.stream()
            .collect(
                Collectors.toMap(
                    TractorTrailerAssignment::getTractorId, Function.identity(), (a, b) -> a));
    Map<UUID, TractorTrailerAssignment> tractorOf =
        asTrailer.stream()
            .collect(
                Collectors.toMap(
                    TractorTrailerAssignment::getTrailerId, Function.identity(), (a, b) -> a));
    Map<UUID, VehicleDriverAssignment> driverOf =
        withDriver.stream()
            .collect(
                Collectors.toMap(
                    VehicleDriverAssignment::getVehicleId, Function.identity(), (a, b) -> a));

    Map<UUID, VehiclePairing> result = new HashMap<>();
    for (UUID id : ids) {
      TractorTrailerAssignment trailer = trailerOf.get(id);
      TractorTrailerAssignment tractor = tractorOf.get(id);
      VehicleDriverAssignment driver = driverOf.get(id);
      if (trailer == null && tractor == null && driver == null) {
        continue;
      }
      result.put(
          id,
          new VehiclePairing(
              trailer == null ? null : trailer.getTrailerId(),
              trailer == null ? null : plates.get(trailer.getTrailerId()),
              tractor == null ? null : tractor.getTractorId(),
              tractor == null ? null : plates.get(tractor.getTractorId()),
              driver == null ? null : driver.getDriverId(),
              driver == null ? null : driverNames.get(driver.getDriverId())));
    }
    return result;
  }
}
