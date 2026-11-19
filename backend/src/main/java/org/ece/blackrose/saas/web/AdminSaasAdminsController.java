package org.ece.blackrose.saas.web;

import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.identity.service.SaasAdminManagementService;
import org.ece.blackrose.saas.web.SaasAdminDtos.CreateSaasAdminRequest;
import org.ece.blackrose.saas.web.SaasAdminDtos.ResetSaasAdminPasswordRequest;
import org.ece.blackrose.saas.web.SaasAdminDtos.SaasAdminResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * SaaS yöneticileri ve kilit açma (DA 0.9). Yalnız SaaS yöneticisi erişir (SecurityConfig + {@code
 * SAAS_ADMIN} yetkisi); her çağrı {@link AdminAccessAudit} ile denetime yazılır.
 */
@RestController
@RequestMapping("/api/v1/admin/saas-admins")
@PreAuthorize(AdminSaasAdminsController.SAAS_ADMIN)
public class AdminSaasAdminsController {

  static final String SAAS_ADMIN = "hasAuthority('SAAS_ADMIN')";

  private final SaasAdminManagementService service;

  public AdminSaasAdminsController(SaasAdminManagementService service) {
    this.service = service;
  }

  @GetMapping
  List<SaasAdminResponse> list() {
    Instant now = Instant.now();
    return service.list().stream().map(admin -> SaasAdminResponse.from(admin, now)).toList();
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  SaasAdminResponse create(@Valid @RequestBody CreateSaasAdminRequest request) {
    return SaasAdminResponse.from(
        service.create(request.email(), request.password()), Instant.now());
  }

  @PostMapping("/{id}/password-reset")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void resetPassword(
      @PathVariable UUID id, @Valid @RequestBody ResetSaasAdminPasswordRequest request) {
    service.resetPassword(id, request.newPassword());
  }

  @PostMapping("/{id}/two-factor/reset")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void resetTwoFactor(@PathVariable UUID id) {
    service.resetTwoFactor(id);
  }
}
