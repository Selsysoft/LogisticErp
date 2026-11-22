package org.ece.blackrose.shipment.service;

import java.util.UUID;
import org.ece.blackrose.fleet.domain.VehicleExpense;
import org.ece.blackrose.fleet.service.VehicleExpenseTripLink;
import org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind;
import org.ece.blackrose.shipment.web.ShipmentDtos.SaveCostRequest;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

/**
 * Araç masrafı girişinde verilen seferi mevcut "araç giderini sefere bağla" yolundan bağlar
 * (P4b-B3): tekil dizin ({@code trip_cost_expense_uq}), şirket uyumu, kapalı/iptal sefer denetimi
 * ve masraf sahibinin devri aynen geçerlidir.
 */
@Component
class VehicleExpenseTripLinker implements VehicleExpenseTripLink {

  private final TripFinanceService tripFinance;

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
      default -> CostKind.OTHER;
    };
  }
}
