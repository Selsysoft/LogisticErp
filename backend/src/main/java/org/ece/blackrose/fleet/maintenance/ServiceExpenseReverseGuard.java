package org.ece.blackrose.fleet.maintenance;

import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.maintenance.MaintenanceRepositories.ServiceRecordRepository;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.ServiceStatus;
import org.ece.blackrose.fleet.service.VehicleExpenseReverseGuard;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Etkin servis kaydının masrafı tek başına ters çevrilemez; iptal servis kaydından yapılır (kayıt
 * REVERSED olur, bakım takviminden düşer).
 */
@Component
class ServiceExpenseReverseGuard implements VehicleExpenseReverseGuard {

  private final ServiceRecordRepository services;

  ServiceExpenseReverseGuard(ServiceRecordRepository services) {
    this.services = services;
  }

  @Override
  public void ensureReversible(UUID vehicleExpenseId) {
    if (services.existsByVehicleExpenseIdAndStatus(vehicleExpenseId, ServiceStatus.ACTIVE)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "SERVICE_EXPENSE",
          "Servis gideri servis kaydından iptal edilir.");
    }
  }
}
