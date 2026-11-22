package org.ece.blackrose.fleet.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Sürücü uçlarının ortak kilidi (P4b-B2b): oturumdaki kullanıcıya bağlı sürücü kaydı (yoksa 403
 * {@code DRIVER_NOT_LINKED}) ve sürücünün etabı olmayan sefere erişim (404 {@code TRIP_NOT_FOUND}).
 * Sınır sunucudadır; sürücü uçları kimlik parametresi almaz.
 */
@Component
public class CurrentDriver {

  @PersistenceContext private EntityManager entityManager;
  private final DriverRepository drivers;

  public CurrentDriver(DriverRepository drivers) {
    this.drivers = drivers;
  }

  public Driver require() {
    UUID userId = AuthenticatedUser.require().id();
    return drivers
        .findByUserId(userId)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "DRIVER_NOT_LINKED",
                    "Hesabınız bir sürücü kaydına bağlı değil. Filo yöneticinizle görüşün."));
  }

  /** Sürücünün bu seferde (silinmemiş) etabı yoksa 404; başkasının seferi görünmez. */
  public void requireOwnTrip(Driver driver, UUID shipmentId) {
    if (!hasTrip(driver.getId(), shipmentId)) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "TRIP_NOT_FOUND", "Sefer bulunamadı.");
    }
  }

  public boolean hasTrip(UUID driverId, UUID shipmentId) {
    return !entityManager
        .createNativeQuery(
            "select 1 from shipment_leg l join shipment s on s.id = l.shipment_id"
                + " where l.shipment_id = :shipment and l.driver_id = :driver"
                + " and l.deleted = false and s.deleted = false limit 1")
        .setParameter("shipment", shipmentId)
        .setParameter("driver", driverId)
        .getResultList()
        .isEmpty();
  }
}
