package org.ece.blackrose.shipment.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.fleet.domain.VehicleExpense;
import org.ece.blackrose.fleet.service.VehicleExpenseTripLink;
import org.ece.blackrose.fleet.service.VehicleExpenseTripLink.LegOdometer;
import org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind;
import org.ece.blackrose.shipment.web.ShipmentDtos.SaveCostRequest;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

/**
 * Araç masrafı girişinde verilen seferi mevcut "araç giderini sefere bağla" yolundan bağlar
 * (P4b-B3): tekil dizin ({@code trip_cost_expense_uq}), şirket uyumu, kapalı/iptal sefer denetimi
 * ve masraf sahibinin devri aynen geçerlidir. P7-B2: yakıt paylaştırmasına etap sayaç aralıklarını
 * bağlı parametreli tek JPQL sorgusuyla verir.
 */
@Component
class VehicleExpenseTripLinker implements VehicleExpenseTripLink {

  private static final String LEG_SELECT =
      """
      select l.id, l.shipmentId, s.number, l.vehicleId, l.driverId, l.plannedStart,
             l.startOdometer, l.endOdometer
      from ShipmentLeg l, Shipment s
      where s.id = l.shipmentId
        and l.startOdometer is not null and l.endOdometer is not null
        and l.endOdometer > l.startOdometer
        and l.plannedEnd >= :from and l.plannedStart < :to
      """;

  private static final String ORDER = " order by l.vehicleId, l.startOdometer, l.plannedStart";

  private final TripFinanceService tripFinance;

  @PersistenceContext private EntityManager em;

  VehicleExpenseTripLinker(@Lazy TripFinanceService tripFinance) {
    this.tripFinance = tripFinance;
  }

  @Override
  public UUID link(UUID shipmentId, UUID legId, VehicleExpense expense) {
    return tripFinance
        .addCost(
            shipmentId,
            new SaveCostRequest(
                costKind(expense),
                legId,
                null,
                expense.getId(),
                null,
                null,
                null,
                null,
                null,
                null))
        .getId();
  }

  private static CostKind costKind(VehicleExpense expense) {
    return switch (expense.getKind()) {
      case FUEL -> CostKind.FUEL;
      case TOLL -> CostKind.TOLL;
      case ADBLUE -> CostKind.ADBLUE;
      default -> CostKind.OTHER;
    };
  }

  @Override
  public List<LegOdometer> odometerLegs(Collection<UUID> vehicleIds, Instant from, Instant to) {
    if (vehicleIds.isEmpty()) {
      return List.of();
    }
    return legs(LEG_SELECT + " and l.vehicleId in :ids" + ORDER, vehicleIds, from, to);
  }

  @Override
  public List<LegOdometer> odometerLegsOfDrivers(
      Collection<UUID> driverIds, Instant from, Instant to) {
    if (driverIds.isEmpty()) {
      return List.of();
    }
    return legs(
        LEG_SELECT
            + " and l.vehicleId in (select x.vehicleId from ShipmentLeg x"
            + " where x.driverId in :ids and x.vehicleId is not null)"
            + ORDER,
        driverIds,
        from,
        to);
  }

  private List<LegOdometer> legs(String jpql, Collection<UUID> ids, Instant from, Instant to) {
    return em.createQuery(jpql, Object[].class)
        .setParameter("ids", ids)
        .setParameter("from", from)
        .setParameter("to", to)
        .getResultStream()
        .map(
            row ->
                new LegOdometer(
                    (UUID) row[0],
                    (UUID) row[1],
                    (String) row[2],
                    (UUID) row[3],
                    (UUID) row[4],
                    (Instant) row[5],
                    (BigDecimal) row[6],
                    (BigDecimal) row[7]))
        .toList();
  }
}
