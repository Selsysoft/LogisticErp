package org.ece.blackrose.identity.service;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.domain.UserAccount;
import org.ece.blackrose.identity.domain.UserStatus;
import org.ece.blackrose.identity.repository.IdentityRepositories.RefreshTokenRepository;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserAccountRepository;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserTokenRepository;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Kiracı içi kilit açma ve şifre tanımlama (DA 0.9, 3.14). Kendi hesabına uygulanmaz. */
@Service
public class UserSecurityAdminService {

  private static final Logger log = LoggerFactory.getLogger(UserSecurityAdminService.class);

  private final UserAccountRepository users;
  private final RefreshTokenRepository refreshTokens;
  private final UserScopeGuard guard;
  private final AuditService audit;
  private final AccountMailer mailer;
  private final UserTokenRepository userTokens;
  private final PasswordEncoder passwordEncoder;

  public UserSecurityAdminService(
      UserAccountRepository users,
      RefreshTokenRepository refreshTokens,
      UserScopeGuard guard,
      AuditService audit,
      AccountMailer mailer,
      UserTokenRepository userTokens,
      PasswordEncoder passwordEncoder) {
    this.userTokens = userTokens;
    this.passwordEncoder = passwordEncoder;
    this.mailer = mailer;
    this.users = users;
    this.refreshTokens = refreshTokens;
    this.guard = guard;
    this.audit = audit;
  }

  /**
   * TOTP kapatılır, giriş kilidi açılır, erişim ve yenileme token'ları iptal edilir; kullanıcıya
   * bildirim gider. Sıfırlama hedefli UPDATE'tir: eşzamanlı giriş kaydı onu ezmez.
   */
  @Transactional
  public void resetTwoFactor(UUID id) {
    UserAccount user =
        users
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Kullanıcı bulunamadı."));
    guard.requireManageable(user);
    if (user.getId().equals(AuthenticatedUser.require().id())) {
      throw selfResetNotAllowed();
    }
    UserService.ensureActorHolds(user.getEffectivePermissions());
    Instant now = Instant.now();
    users.resetTwoFactor(user.getId(), now);
    refreshTokens.revokeAllForUser(user.getId(), now);
    audit.record(AuditEvent.USER_TWO_FACTOR_RESET, "USER:" + user.getId(), null);
    try {
      mailer.sendNotice(
          user.getEmail(),
          "İki adımlı doğrulamanız sıfırlandı",
          "Hesabınızın iki adımlı doğrulaması firma yöneticiniz tarafından sıfırlandı ve açık"
              + " oturumlarınız kapatıldı. Bir sonraki girişte yeniden kurabilirsiniz. Bu"
              + " işlemden haberiniz yoksa yöneticinize hemen bildirin.");
    } catch (RuntimeException ex) {
      log.warn("2FA sıfırlama bildirimi gönderilemedi", ex);
    }
  }

  /**
   * Yönetici kullanıcıya şifre tanımlar ya da sıfırlar (DA 3.14). Davetli hesap etkinleşir,
   * bekleyen davet/sıfırlama bağlantıları geçersizleşir, açık oturumlar düşer. Sahip rolündeki
   * kullanıcının şifresini yalnız sahip tanımlar; kendi hesabına uygulanmaz (kendi şifresi {@code
   * POST /auth/password} ile değişir); devre dışı hesabı açmaz.
   */
  @Transactional
  public UserAccount setPassword(UUID id, String newPassword, boolean mustChange) {
    UserAccount user =
        users
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Kullanıcı bulunamadı."));
    guard.requireManageable(user);
    UUID actorId = AuthenticatedUser.require().id();
    if (user.getId().equals(actorId)) {
      throw selfResetNotAllowed();
    }
    if (user.isOwner() && !users.findById(actorId).map(UserAccount::isOwner).orElse(false)) {
      throw new BusinessException(
          HttpStatus.FORBIDDEN,
          "OWNER_PASSWORD_OWNER_ONLY",
          "Patron kullanıcının şifresini yalnız patron tanımlayabilir.");
    }
    UserService.ensureActorHolds(user.getEffectivePermissions());
    return assign(user, newPassword, mustChange, null);
  }

  /**
   * SaaS desteğinin kiracı kullanıcısına şifre sıfırlaması (konsol). Çağıran kiracı bağlamını
   * kurar. Kiracı içi yolla aynı kurallar: devre dışı hesap açılmaz (409), şifre kuralı, bekleyen
   * bağlantılar ve açık oturumlar düşer; kullanıcı ilk girişte şifresini değiştirmek zorundadır.
   */
  @Transactional
  public UserAccount resetBySupport(String email, String newPassword) {
    UserAccount user =
        users
            .findByEmail(email.trim().toLowerCase(Locale.ROOT))
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Kullanıcı bulunamadı."));
    return assign(user, newPassword, true, "SaaS desteği sıfırladı");
  }

  private UserAccount assign(UserAccount user, String newPassword, boolean mustChange, String via) {
    if (user.getStatus() == UserStatus.DISABLED) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "USER_DISABLED",
          "Kullanıcı devre dışı; şifre tanımlamadan önce etkinleştirin.");
    }
    PasswordPolicy.check(newPassword);
    Instant now = Instant.now();
    user.assignPassword(passwordEncoder.encode(newPassword), mustChange);
    users.save(user);
    userTokens.invalidateForUser(user.getId(), now);
    users.incrementTokenVersion(user.getId());
    refreshTokens.revokeAllForUser(user.getId(), now);
    String detail = mustChange ? "İlk girişte değiştirmesi istendi" : null;
    if (via != null) {
      detail = via + " · " + detail;
    }
    audit.record(AuditEvent.USER_PASSWORD_SET, user.getEmail(), detail);
    return user;
  }

  static BusinessException selfResetNotAllowed() {
    return new BusinessException(
        HttpStatus.UNPROCESSABLE_ENTITY,
        "SELF_RESET_NOT_ALLOWED",
        "Bu işlem kendi hesabınıza uygulanamaz.");
  }
}
