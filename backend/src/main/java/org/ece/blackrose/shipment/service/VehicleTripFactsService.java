package org.ece.blackrose.shipment.service;

import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.fleet.service.VehicleTripFactsProvider;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentLegRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Filo operasyon durumu için araçların yolda/son teslim bilgisini seferlerden okur (P6-B10). */
@Service
public class VehicleTripFactsService implements VehicleTripFactsProvider {

  private final ShipmentLegRepository legs;

  public VehicleTripFactsService(ShipmentLegRepository legs) {
    this.legs = legs;
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, TripFacts> tripFacts(Collection<UUID> vehicleIds) {
    if (vehicleIds.isEmpty()) {
      return Map.of();
    }
    Map<UUID, ShipmentLeg> onRoad = new HashMap<>();
    for (ShipmentLeg leg : legs.onRoadLegs(vehicleIds)) {
      // Birden fazla yoldaki etapta en yakın teslim saatli olan gösterilir.
      onRoad.merge(
          leg.getVehicleId(),
          leg,
          (a, b) ->
              Comparator.comparing(
                              ShipmentLeg::getPlannedEnd,
                              Comparator.nullsLast(Comparator.<Instant>naturalOrder()))
                          .compare(a, b)
                      <= 0
                  ? a
                  : b);
    }
    Map<UUID, Object[]> delivered = new HashMap<>();
    for (Object[] row : legs.lastDeliveries(vehicleIds)) {
      delivered.putIfAbsent((UUID) row[0], row);
    }
    Map<UUID, TripFacts> result = new HashMap<>();
    for (UUID id : vehicleIds) {
      ShipmentLeg leg = onRoad.get(id);
      Object[] last = delivered.get(id);
      if (leg == null && last == null) {
        continue;
      }
      result.put(
          id,
          new TripFacts(
              leg != null,
              leg == null ? null : leg.getPlannedEnd(),
              leg == null ? null : leg.getDestination(),
              last == null ? null : (Instant) last[2],
              last == null ? null : (String) last[1]));
    }
    return result;
  }
}
