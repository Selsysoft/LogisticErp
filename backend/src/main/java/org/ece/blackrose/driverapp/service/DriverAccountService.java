package org.ece.blackrose.driverapp.service;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.driverapp.web.DriverAppDtos.DriverAccountResponse;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.FleetTypes.DriverStatus;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.identity.domain.UserAccount;
import org.ece.blackrose.identity.service.UserService;
import org.ece.blackrose.notification.push.AppNotifier;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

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
  private final TransactionTemplate eachDriver;

  /** Toplu açılan hesabın kullanıcı adı öneki: {@code sofor} + 10 haneli cep telefonu. */
  static final String USERNAME_PREFIX = "sofor";

  @Schema(name = "DriverBulkAccountCreated")
  public record Created(UUID driverId, String driverName, String username) {}

  @Schema(name = "DriverBulkAccountSkipped")
  public record Skipped(UUID driverId, String driverName, String code, String message) {}

  @Schema(name = "DriverBulkAccountResult")
  public record BulkResult(List<Created> created, List<Skipped> skipped) {}

  public DriverAccountService(
      DriverRepository drivers,
      BranchScopeService scope,
      UserService users,
      AppNotifier notifier,
      PlatformTransactionManager transactions) {
    this.notifier = notifier;
    this.eachDriver = new TransactionTemplate(transactions);
    this.eachDriver.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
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

  /**
   * Toplu hesap (sofor.md SFR-F12-003, SFR-072): hesabı olmayan, ayrılmamış ve kapsamdaki her
   * şoföre kullanıcı adı {@code sofor<cep telefonu>} ile hesap açılır; başlangıç şifresi kullanıcı
   * adıdır, ilk girişte değiştirilir. Her şoför ayrı işlemde: biri reddedilse (telefon geçersiz, ad
   * dolu, plan sınırı) diğerleri açılır; reddedilenler gerekçesiyle döner.
   */
  public BulkResult openAll() {
    java.util.Set<UUID> allowed = scope.allowedOrNull();
    List<Driver> candidates =
        drivers.findAll().stream()
            .filter(driver -> driver.getUserId() == null)
            .filter(driver -> driver.getStatus() != DriverStatus.LEFT)
            .filter(driver -> inScope(driver, allowed))
            .sorted(Comparator.comparing(Driver::getFullName))
            .toList();
    List<Created> created = new ArrayList<>();
    List<Skipped> skipped = new ArrayList<>();
    for (Driver candidate : candidates) {
      String mobile = mobile(candidate.getPhone());
      if (mobile == null) {
        skipped.add(
            new Skipped(
                candidate.getId(),
                candidate.getFullName(),
                "PHONE_INVALID",
                "Cep telefonu yok ya da 5XXXXXXXXX biçiminde değil."));
        continue;
      }
      String username = USERNAME_PREFIX + mobile;
      try {
        eachDriver.executeWithoutResult(
            status -> {
              Driver driver = drivers.findForUpdate(candidate.getId()).orElseThrow();
              if (driver.getUserId() != null) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "DRIVER_ALREADY_LINKED",
                    "Bu sürücünün zaten bir hesabı var.");
              }
              UserAccount user =
                  users.createDriverWithUsername(username, driver.getFullName(), driver.getPhone());
              driver.linkUser(user.getId());
            });
        created.add(new Created(candidate.getId(), candidate.getFullName(), username));
      } catch (BusinessException e) {
        skipped.add(
            new Skipped(candidate.getId(), candidate.getFullName(), e.getCode(), e.getMessage()));
      }
    }
    return new BulkResult(created, skipped);
  }

  /** Türkiye cep telefonu: rakamlar, başta 90 ya da 0 atılır; 5 ile başlayan 10 hane. */
  static String mobile(String phone) {
    if (phone == null) {
      return null;
    }
    String digits = phone.replaceAll("\\D", "");
    if (digits.length() == 12 && digits.startsWith("90")) {
      digits = digits.substring(2);
    } else if (digits.length() == 11 && digits.startsWith("0")) {
      digits = digits.substring(1);
    }
    return digits.length() == 10 && digits.charAt(0) == '5' ? digits : null;
  }

  private static boolean inScope(Driver driver, java.util.Set<UUID> allowed) {
    return allowed == null
        || driver.getBranchId() == null
        || allowed.contains(driver.getBranchId());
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
