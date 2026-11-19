package org.ece.blackrose.identity.service;

import java.time.Instant;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.domain.UserAccount;
import org.ece.blackrose.identity.repository.IdentityRepositories.RefreshTokenRepository;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserAccountRepository;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Kiracı içi kilit açma işlemleri (DA 0.9). Kendi hesabına uygulanmaz. */
@Service
public class UserSecurityAdminService {

  private static final Logger log = LoggerFactory.getLogger(UserSecurityAdminService.class);

  private final UserAccountRepository users;
  private final RefreshTokenRepository refreshTokens;
  private final UserScopeGuard guard;
  private final AuditService audit;
  private final AccountMailer mailer;

  public UserSecurityAdminService(
      UserAccountRepository users,
      RefreshTokenRepository refreshTokens,
      UserScopeGuard guard,
      AuditService audit,
      AccountMailer mailer) {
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

  static BusinessException selfResetNotAllowed() {
    return new BusinessException(
        HttpStatus.UNPROCESSABLE_ENTITY,
        "SELF_RESET_NOT_ALLOWED",
        "Bu işlem kendi hesabınıza uygulanamaz.");
  }
}
