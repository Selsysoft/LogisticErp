package org.ece.blackrose.saas.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.ece.blackrose.identity.domain.SaasAdmin;

/** SaaS yöneticisi yönetimi (DA 0.9). Şifre özeti ve TOTP anahtarı yanıtta yer almaz. */
public final class SaasAdminDtos {

  private SaasAdminDtos() {}

  public record CreateSaasAdminRequest(
      @NotBlank @Email @Size(max = 254) String email,
      @NotBlank @Size(min = 10, max = 72) String password) {}

  public record ResetSaasAdminPasswordRequest(
      @NotBlank @Size(min = 10, max = 72) String newPassword) {}

  public record ResetTenantUserPasswordRequest(
      @NotBlank @Email String email, @NotBlank @Size(min = 10, max = 72) String newPassword) {}

  public record SaasAdminResponse(
      UUID id,
      String email,
      boolean active,
      boolean twoFactorEnabled,
      boolean locked,
      Instant createdAt) {

    public static SaasAdminResponse from(SaasAdmin admin, Instant now) {
      return new SaasAdminResponse(
          admin.getId(),
          admin.getEmail(),
          admin.isActive(),
          admin.isTotpEnabled(),
          admin.getLoginLock().isLocked(now),
          admin.getCreatedAt());
    }
  }
}
