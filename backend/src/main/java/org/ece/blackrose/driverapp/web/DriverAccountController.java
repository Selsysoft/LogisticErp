package org.ece.blackrose.driverapp.web;

import jakarta.validation.Valid;
import java.util.UUID;
import org.ece.blackrose.driverapp.service.DriverAccountService;
import org.ece.blackrose.driverapp.web.DriverAppDtos.DriverAccountResponse;
import org.ece.blackrose.driverapp.web.DriverAppDtos.OpenDriverAccountRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Şoför kartından hesap açma/kapatma (sofor.md SFR-005, A-10); kullanıcı yönetimi izni gerekmez.
 */
@RestController
public class DriverAccountController {

  private static final String MANAGE = "hasAuthority('DRIVER_ACCOUNT_MANAGE')";

  private final DriverAccountService accounts;

  public DriverAccountController(DriverAccountService accounts) {
    this.accounts = accounts;
  }

  @PostMapping("/api/v1/fleet/drivers/{id}/account")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(MANAGE)
  DriverAccountResponse open(
      @PathVariable UUID id, @Valid @RequestBody OpenDriverAccountRequest request) {
    return accounts.open(id, request.email());
  }

  /** Toplu hesap (sofor.md SFR-F12-003): hesabı olmayan şoförlere kullanıcı adıyla. */
  @PostMapping("/api/v1/fleet/driver-accounts/bulk")
  @PreAuthorize(MANAGE)
  DriverAccountService.BulkResult openAll() {
    return accounts.openAll();
  }

  @DeleteMapping("/api/v1/fleet/drivers/{id}/account")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(MANAGE)
  void close(@PathVariable UUID id) {
    accounts.close(id);
  }
}
