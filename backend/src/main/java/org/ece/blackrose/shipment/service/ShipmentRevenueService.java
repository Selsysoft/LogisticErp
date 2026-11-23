package org.ece.blackrose.shipment.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.fleet.service.ShipmentRevenueProvider;
import org.ece.blackrose.shipment.web.ShipmentDtos.ProfitResponse;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Araç dökümü başlığı için sefer gelirini sefer kârlılığından okur (P7-B3). */
@Service
public class ShipmentRevenueService implements ShipmentRevenueProvider {

  private final TripFinanceService tripFinance;

  @PersistenceContext private EntityManager em;

  public ShipmentRevenueService(@Lazy TripFinanceService tripFinance) {
    this.tripFinance = tripFinance;
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, ShipmentRevenue> revenues(Collection<UUID> shipmentIds) {
    Map<UUID, ShipmentRevenue> result = new HashMap<>();
    if (shipmentIds.isEmpty()) {
      return result;
    }
    Map<UUID, Integer> vehicles = new HashMap<>();
    em.createQuery(
            "select l.shipmentId, count(distinct l.vehicleId) from ShipmentLeg l"
                + " where l.shipmentId in :ids and l.vehicleId is not null group by l.shipmentId",
            Object[].class)
        .setParameter("ids", shipmentIds)
        .getResultList()
        .forEach(row -> vehicles.put((UUID) row[0], ((Long) row[1]).intValue()));
    for (ProfitResponse profit : tripFinance.profitOf(shipmentIds)) {
      if (profit.revenueTl() != null) {
        result.put(
            profit.shipmentId(),
            new ShipmentRevenue(
                profit.revenueTl(), Math.max(1, vehicles.getOrDefault(profit.shipmentId(), 1))));
      }
    }
    return result;
  }
}
