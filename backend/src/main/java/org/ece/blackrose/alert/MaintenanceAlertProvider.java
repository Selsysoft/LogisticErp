package org.ece.blackrose.alert;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.ece.blackrose.alert.AlertContext.Subject;
import org.ece.blackrose.alert.AlertDtos.AlertItem;
import org.ece.blackrose.alert.AlertTypes.AlertCategory;
import org.ece.blackrose.alert.AlertTypes.AlertSeverity;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleKind;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleExpense;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleExpenseRepository;
import org.springframework.stereotype.Component;

/**
 * Araç başına son bakım planı (masraf ya da servis kaydının sonraki bakım tarihi/km'si): tarih
 * eşikleri gün ayarlarından, km eşikleri sabit (1.000 kritik, 5.000 yaklaşan). Dorsede km yoktur.
 * Tek sorgu.
 */
@Component
class MaintenanceAlertProvider implements AlertProvider {

  static final String BY_DATE = "MAINTENANCE_DATE";
  static final String BY_KM = "MAINTENANCE_KM";

  private final VehicleExpenseRepository expenses;

  MaintenanceAlertProvider(VehicleExpenseRepository expenses) {
    this.expenses = expenses;
  }

  @Override
  public List<AlertItem> alerts(AlertContext context) {
    List<AlertItem> items = new ArrayList<>();
    for (VehicleExpense plan : expenses.latestMaintenancePlans()) {
      Vehicle vehicle = context.vehicles().get(plan.getVehicleId());
      if (vehicle == null) {
        continue;
      }
      Subject subject = Subject.of(vehicle);
      AlertSeverity byDate = context.byDate(plan.getNextDueDate());
      if (byDate != null) {
        items.add(
            context.dated(
                AlertCategory.MAINTENANCE, byDate, subject, BY_DATE, null, plan.getNextDueDate()));
      }
      BigDecimal current = vehicle.getOdometerKm();
      if (vehicle.getKind() != VehicleKind.TRAILER
          && plan.getNextDueKm() != null
          && current != null) {
        BigDecimal left = plan.getNextDueKm().subtract(current);
        AlertSeverity byKm = AlertContext.byKm(left);
        if (byKm != null) {
          items.add(
              AlertContext.undated(
                  AlertCategory.MAINTENANCE,
                  byKm,
                  subject,
                  BY_KM,
                  null,
                  plan.getNextDueKm(),
                  left));
        }
      }
    }
    return items;
  }
}
