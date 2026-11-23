package org.ece.blackrose.fleet.incident;

import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.incident.IncidentTypes.IncidentStatus;
import org.ece.blackrose.fleet.service.VehicleExpenseReverseGuard;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Etkin ceza/hasar kaydının masrafı tek başına ters çevrilemez; iptal olay kaydından yapılır (olay
 * REVERSED olur, payları kapanır).
 */
@Component
class IncidentExpenseReverseGuard implements VehicleExpenseReverseGuard {

  private final FleetIncidentRepository incidents;

  IncidentExpenseReverseGuard(FleetIncidentRepository incidents) {
    this.incidents = incidents;
  }

  @Override
  public void ensureReversible(UUID vehicleExpenseId) {
    if (incidents.existsByVehicleExpenseIdAndStatus(vehicleExpenseId, IncidentStatus.ACTIVE)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "INCIDENT_EXPENSE",
          "Ceza/hasar gideri olay kaydından iptal edilir.");
    }
  }
}
