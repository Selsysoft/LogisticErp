package org.ece.blackrose.identity.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.identity.domain.BranchScope;
import org.ece.blackrose.identity.domain.Permission;
import org.ece.blackrose.identity.domain.UserStatus;
import org.ece.blackrose.organization.CompanyDtos.MeCompanyResponse;
import org.ece.blackrose.tenant.domain.TenantType;

public final class IdentityDtos {

  private IdentityDtos() {}

  /**
   * {@code email}: e-posta ya da (toplu açılan şoför hesabında) kullanıcı adı; "@" içermeyen değer
   * kullanıcı koduyla aranır (sofor.md SFR-F12-003).
   */
  public record LoginRequest(
      @NotBlank @Size(max = 254) String email, @NotBlank String password, String totpCode) {}

  public record RefreshRequest(String refreshToken) {}

  public record LogoutRequest(String refreshToken) {}

  public record TokenResponse(String accessToken, String refreshToken, long expiresInSeconds) {}

  public record PasswordResetRequest(@NotBlank @Email String email) {}

  public record SetPasswordRequest(@NotBlank String token, @NotBlank String newPassword) {}

  public record ChangePasswordRequest(
      @NotBlank String currentPassword, @NotBlank String newPassword) {}

  public record TwoFactorSetupResponse(String secret, String otpauthUri) {}

  public record SaasTwoFactorSetupRequest(
      @NotBlank @Email String email, @NotBlank String password) {}

  public record SaasTwoFactorEnableRequest(
      @NotBlank @Email String email, @NotBlank String password, @NotBlank String code) {}

  public record TwoFactorCodeRequest(@NotBlank String code) {}

  /** SaaS yöneticisinin kendi şifresi; 2FA açıksa {@code totpCode} zorunludur (serviste). */
  public record SaasChangePasswordRequest(
      @NotBlank String currentPassword, @NotBlank String newPassword, String totpCode) {}

  public record MeResponse(
      UUID id,
      String email,
      String fullName,
      String tenant,
      Set<Permission> permissions,
      List<String> roles,
      String landingPath,
      boolean twoFactorEnabled,
      BranchScope branchScope,
      List<UUID> allowedBranchIds,
      UUID defaultBranchId,
      List<MeCompanyResponse> companies,
      // Doluysa yalnız kimlik ve şifre uçları açıktır; ekran şifre değiştirme formunu açar (3.14).
      boolean mustChangePassword,
      // Kullanıcıya bağlı sürücü kaydı (P4b-B2a; sürücü "Hesabım" kabuğu için), yoksa boş.
      UUID linkedDriverId,
      // Kiracı türü (P9-B6): REAL kiracıda ön yüz demo ibarelerini gizler.
      TenantType tenantType) {}

  public record InviteUserRequest(
      @NotBlank @Email String email,
      @NotBlank @Size(max = 200) String fullName,
      @NotEmpty Set<UUID> roleIds,
      // Kullanıcı kodu (büyük harfe çevrilir, tekil) ve cep telefonu; ikisi de isteğe bağlı.
      @Pattern(regexp = "^[A-Za-z0-9._-]{0,30}$") String userCode,
      @Size(max = 30) String mobilePhone) {}

  /**
   * {@code userCode}/{@code mobilePhone} boş (null) gelirse kayıtlı değer korunur; boş metin değeri
   * siler.
   */
  public record UpdateUserRequest(
      @NotBlank @Size(max = 200) String fullName,
      @NotEmpty Set<UUID> roleIds,
      @NotNull Boolean enabled,
      @Pattern(regexp = "^[A-Za-z0-9._-]{0,30}$") String userCode,
      @Size(max = 30) String mobilePhone) {}

  public record RoleResponse(
      UUID id,
      String code,
      String name,
      boolean locked,
      int priority,
      String landingPath,
      Set<Permission> permissions) {}

  public record UserResponse(
      UUID id,
      String email,
      String fullName,
      UserStatus status,
      boolean twoFactorEnabled,
      Set<RoleResponse> roles,
      MailIssueResponse mailIssue,
      BranchScope branchScope,
      boolean mustChangePassword,
      String userCode,
      String mobilePhone) {}

  /**
   * Yönetici kullanıcıya şifre tanımlar/sıfırlar (DA 3.14). Parola kuralı sunucuda {@code
   * PASSWORD_POLICY} ile denetlenir; {@code mustChangePassword} ilk girişte değiştirmeyi zorunlu
   * kılar.
   */
  public record SetUserPasswordRequest(
      @NotBlank @Size(max = 72) String newPassword, boolean mustChangePassword) {}

  /** {@code branchIds} ALL'da yok sayılır. */
  public record BranchScopeRequest(
      @NotNull BranchScope scope, List<UUID> branchIds, UUID defaultBranchId) {}

  /** {@code branchIds} ALL'da boştur. */
  public record UserBranchScopeResponse(
      BranchScope scope, List<UUID> branchIds, UUID defaultBranchId) {}

  /**
   * Bu adrese giden son e-posta teslim edilemedi (BOUNCED: adres yok veya kutu dolu; COMPLAINED:
   * alıcı istenmeyen posta diye işaretledi; FAILED: gönderilemedi). Sonraki başarılı teslimde
   * kalkar.
   */
  public record MailIssueResponse(String type, String detail, java.time.Instant occurredAt) {}

  public record SaveRoleRequest(
      @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,48}$") String code,
      @NotBlank @Size(max = 100) String name,
      int priority,
      // "//" ile başlayan yol tarayıcıda başka siteye gider; uygulama içi yol olmalıdır.
      @NotBlank @Pattern(regexp = "^/(?!/)[a-z0-9/-]*$") String landingPath,
      @NotNull Set<Permission> permissions) {}

  public record PermissionResponse(Permission code, String module) {}

  public record AuditLogResponse(
      UUID id,
      String eventType,
      String actorEmail,
      String target,
      String details,
      String ipAddress,
      String traceId,
      Instant createdAt) {}

  /** Denetim günlüğü süzgeç alanı (P4b-B1); {@code label} = değer, çeviri ön yüzde. */
  public record AuditLogFacet(String field, List<AuditLogFacetValue> values, boolean truncated) {}

  public record AuditLogFacetValue(String value, String label, long count) {}
}
