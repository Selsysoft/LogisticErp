package org.ece.blackrose.identity.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.domain.SaasAdmin;
import org.ece.blackrose.identity.repository.IdentityRepositories.SaasAdminRepository;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * SaaS yöneticisi ekleme ve kilit açma (DA 0.9). Geçici şifreyi işlemi yapan yönetici belirler ve
 * yeni yöneticiye posta dışından iletir; e-postada şifre yer almaz. Sıfırlama kendi hesabına
 * uygulanmaz. Şifre ve 2FA sıfırlaması hedefli UPDATE'tir (eşzamanlı giriş kaydı ezemez).
 */
@Service
public class SaasAdminManagementService {

  private static final Logger log = LoggerFactory.getLogger(SaasAdminManagementService.class);

  private final SaasAdminRepository admins;
  private final PasswordEncoder passwordEncoder;
  private final AccountMailer mailer;
  private final AuditService audit;

  public SaasAdminManagementService(
      SaasAdminRepository admins,
      PasswordEncoder passwordEncoder,
      AccountMailer mailer,
      AuditService audit) {
    this.admins = admins;
    this.passwordEncoder = passwordEncoder;
    this.mailer = mailer;
    this.audit = audit;
  }

  @Transactional(readOnly = true)
  public List<SaasAdmin> list() {
    return admins.findAll(Sort.by("email"));
  }

  @Transactional
  public SaasAdmin create(String rawEmail, String temporaryPassword) {
    String email = AuthService.normalize(rawEmail);
    if (admins.findByEmail(email).isPresent()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "SAAS_ADMIN_EMAIL_TAKEN", "Bu e-posta zaten kayıtlı.");
    }
    PasswordPolicy.check(temporaryPassword);
    SaasAdmin admin = admins.save(new SaasAdmin(email, passwordEncoder.encode(temporaryPassword)));
    audit.record(AuditEvent.SAAS_ADMIN_CREATED, target(admin), null);
    notify(
        admin,
        "SaaS yöneticisi hesabınız açıldı",
        "ZTO Lojistik SaaS konsolu için yönetici hesabınız açıldı. Geçici şifreniz size ayrıca"
            + " iletilecektir; ilk girişte iki adımlı doğrulamayı kurmanız istenebilir.");
    return admin;
  }

  @Transactional
  public void resetPassword(UUID id, String newPassword) {
    SaasAdmin admin = findOther(id);
    PasswordPolicy.check(newPassword);
    admins.changePassword(admin.getId(), passwordEncoder.encode(newPassword), Instant.now());
    audit.record(AuditEvent.SAAS_ADMIN_PASSWORD_RESET, target(admin), null);
    notify(
        admin,
        "SaaS yöneticisi şifreniz sıfırlandı",
        "ZTO Lojistik SaaS konsolu şifreniz başka bir yönetici tarafından sıfırlandı. Yeni şifreniz"
            + " size ayrıca iletilecektir. Bu işlemden haberiniz yoksa hemen bildirin.");
  }

  @Transactional
  public void resetTwoFactor(UUID id) {
    SaasAdmin admin = findOther(id);
    admins.resetTwoFactor(admin.getId(), Instant.now());
    audit.record(AuditEvent.SAAS_ADMIN_TWO_FACTOR_RESET, target(admin), null);
    notify(
        admin,
        "SaaS yöneticisi iki adımlı doğrulamanız sıfırlandı",
        "ZTO Lojistik SaaS konsolu iki adımlı doğrulamanız başka bir yönetici tarafından sıfırlandı."
            + " Bir sonraki girişte yeniden kurmanız gerekir.");
  }

  private SaasAdmin findOther(UUID id) {
    SaasAdmin admin =
        admins
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "SAAS_ADMIN_NOT_FOUND",
                        "SaaS yöneticisi bulunamadı."));
    if (admin.getId().equals(AuthenticatedUser.require().id())) {
      throw UserSecurityAdminService.selfResetNotAllowed();
    }
    return admin;
  }

  private void notify(SaasAdmin admin, String subject, String text) {
    try {
      mailer.sendNotice(admin.getEmail(), subject, text);
    } catch (RuntimeException ex) {
      log.warn("SaaS yöneticisi bildirimi gönderilemedi", ex);
    }
  }

  private static String target(SaasAdmin admin) {
    return "SAAS_ADMIN:" + admin.getId();
  }
}
