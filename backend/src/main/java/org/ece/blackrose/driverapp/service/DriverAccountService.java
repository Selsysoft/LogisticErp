package org.ece.blackrose.driverapp.service;

import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.driverapp.web.DriverAppDtos.DriverAccountResponse;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.identity.domain.UserAccount;
import org.ece.blackrose.identity.service.UserService;
import org.ece.blackrose.notification.push.AppNotifier;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Şoför kartından hesap açma/kapatma (sofor.md SFR-005, A-10, SFR-F01-006). Hesap yalnız {@code
 * DRIVER} rolüyle açılır ve karta bağlanır; kapatma yalnız sürücü-yalnız hesapta çalışır ve bağı
 * kaldırır. Kart, çağıranın iş yeri kapsamında olmalıdır.
 */
@Service
public class DriverAccountService {

  private final DriverRepository drivers;
  private final BranchScopeService scope;
  private final UserService users;
  private final AppNotifier notifier;

  public DriverAccountService(
      DriverRepository drivers, BranchScopeService scope, UserService users, AppNotifier notifier) {
    this.notifier = notifier;
    this.drivers = drivers;
    this.scope = scope;
    this.users = users;
  }

  @Transactional
  public DriverAccountResponse open(UUID driverId, String email) {
    Driver driver = visible(driverId);
    if (driver.getUserId() != null) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "DRIVER_ALREADY_LINKED", "Bu sürücünün zaten bir hesabı var.");
    }
    UserAccount user = users.inviteDriver(email, driver.getFullName(), driver.getPhone());
    driver.linkUser(user.getId());
    return new DriverAccountResponse(user.getEmail(), user.getStatus().name());
  }

  @Transactional
  public void close(UUID driverId) {
    Driver driver = visible(driverId);
    if (driver.getUserId() == null) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "DRIVER_NOT_LINKED", "Bu sürücünün bağlı hesabı yok.");
    }
    users.removeDriver(driver.getUserId());
    notifier.unsubscribeAll(driver.getUserId());
    driver.linkUser(null);
  }

  private Driver visible(UUID id) {
    Driver driver =
        drivers
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı."));
    scope.requireVisible(driver.getBranchId());
    return driver;
  }
}
