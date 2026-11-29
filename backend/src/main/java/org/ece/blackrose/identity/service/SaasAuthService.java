package org.ece.blackrose.identity.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.OptionalLong;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.domain.SaasAdmin;
import org.ece.blackrose.identity.domain.SaasRevokedToken;
import org.ece.blackrose.identity.repository.IdentityRepositories.SaasAdminRepository;
import org.ece.blackrose.identity.repository.IdentityRepositories.SaasRevokedTokenRepository;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.identity.security.SecurityProperties;
import org.ece.blackrose.identity.security.TokenService;
import org.ece.blackrose.identity.web.IdentityDtos.TokenResponse;
import org.ece.blackrose.identity.web.IdentityDtos.TwoFactorSetupResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Platform yöneticisi girişi. İlk yönetici açılışta ortam değişkenlerinden oluşturulur.
 *
 * <p>Giriş yolları işlem içindedir ve iş kuralı hatasında geri alınmaz (hatalı deneme sayacı
 * kalıcı). Kayıt yönetilir; {@code @DynamicUpdate} ile yalnız kilit ve son TOTP adımı yazılır,
 * araya giren şifre/2FA sıfırlamasının {@code token_version} artışı ezilmez.
 */
@Service
public class SaasAuthService implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(SaasAuthService.class);
  private static final String DUMMY_HASH =
      "$2a$10$7EqJtq98hPqEX7fNZaFWoOa8wS7Yy0N8m0n4m3RzQ0Xn0E6m1u0pC";

  private final SaasAdminRepository admins;
  private final PasswordEncoder passwordEncoder;
  private final TokenService tokens;
  private final SecurityProperties properties;
  private final AuditService audit;
  private final TextEncryptor totpEncryptor;
  private final SaasRevokedTokenRepository revokedTokens;
  private final String recoveryEmail;
  private final AccountMailer mailer;

  public SaasAuthService(
      SaasAdminRepository admins,
      PasswordEncoder passwordEncoder,
      TokenService tokens,
      SecurityProperties properties,
      AuditService audit,
      @Qualifier("totpEncryptor") TextEncryptor totpEncryptor,
      SaasRevokedTokenRepository revokedTokens,
      AccountMailer mailer,
      @Value("${blackrose.saas.recovery-email:}") String recoveryEmail) {
    this.mailer = mailer;
    this.recoveryEmail = recoveryEmail;
    this.totpEncryptor = totpEncryptor;
    this.revokedTokens = revokedTokens;
    this.admins = admins;
    this.passwordEncoder = passwordEncoder;
    this.tokens = tokens;
    this.properties = properties;
    this.audit = audit;
  }

  /** Erişim token'ını süresi dolmadan geçersiz kılar. */
  public void logout() {
    AuthenticatedUser actor = AuthenticatedUser.require();
    revokedTokens.save(new SaasRevokedToken(actor.jti(), actor.tokenExpiresAt()));
    audit.record(AuditEvent.SAAS_LOGOUT, actor.id(), actor.email(), null, null);
  }

  @Transactional(noRollbackFor = BusinessException.class)
  public TokenResponse login(String rawEmail, String password, String totpCode) {
    Instant now = Instant.now();
    SaasAdmin admin = authenticate(rawEmail, password, now);
    if (admin.isTotpEnabled()) {
      verifySecondFactor(admin, totpCode, now);
    } else if (properties.saasTwoFactorRequired()) {
      throw new BusinessException(
          HttpStatus.FORBIDDEN,
          "TWO_FACTOR_SETUP_REQUIRED",
          "Giriş için iki adımlı doğrulamayı kurmanız gerekiyor.");
    }
    return completeLogin(admin);
  }

  /** Parola doğruysa yeni gizli anahtar üretir. Doğrulanana kadar 2FA açılmaz. */
  @Transactional(noRollbackFor = BusinessException.class)
  public TwoFactorSetupResponse startTwoFactorSetup(String rawEmail, String password) {
    SaasAdmin admin = authenticate(rawEmail, password, Instant.now());
    if (admin.isTotpEnabled()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "TWO_FACTOR_ALREADY_ENABLED", "İki adımlı doğrulama zaten açık.");
    }
    String secret = Totp.newSecret();
    admin.startTotpSetup(totpEncryptor.encrypt(secret));
    admins.save(admin);
    String label = URLEncoder.encode(admin.getEmail(), StandardCharsets.UTF_8);
    return new TwoFactorSetupResponse(
        secret,
        "otpauth://totp/ZTO%%20Lojistik%%20SaaS:%s?secret=%s&issuer=ZTO%%20Lojistik%%20SaaS"
            .formatted(label, secret));
  }

  /** Aynı kod ikinci kez kullanılamadığı için kurulum oturumu da başlatır. */
  @Transactional(noRollbackFor = BusinessException.class)
  public TokenResponse enableTwoFactor(String rawEmail, String password, String code) {
    Instant now = Instant.now();
    SaasAdmin admin = authenticate(rawEmail, password, now);
    if (admin.isTotpEnabled()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "TWO_FACTOR_ALREADY_ENABLED", "İki adımlı doğrulama zaten açık.");
    }
    if (admin.getTotpSecret() == null) {
      throw invalidCode();
    }
    verifySecondFactor(admin, code, now);
    admin.enableTotp();
    audit.record(AuditEvent.TWO_FACTOR_ENABLED, admin.getId(), admin.getEmail(), null, "SAAS");
    return completeLogin(admin);
  }

  /**
   * Oturumdaki yöneticinin kendi şifresini değiştirmesi: mevcut şifre ve (2FA açıksa) TOTP kodu
   * doğrulanır, şifre politikası uygulanır; tüm açık oturumlar ({@code token_version}) kapanır.
   */
  @Transactional(noRollbackFor = BusinessException.class)
  public void changeOwnPassword(String currentPassword, String newPassword, String totpCode) {
    AuthenticatedUser actor = AuthenticatedUser.require();
    SaasAdmin admin =
        admins
            .findById(actor.id())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "SAAS_ADMIN_NOT_FOUND",
                        "SaaS yöneticisi bulunamadı."));
    if (!passwordEncoder.matches(currentPassword, admin.getPasswordHash())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PASSWORD_INCORRECT", "Mevcut şifre hatalı.");
    }
    PasswordPolicy.check(newPassword);
    Instant now = Instant.now();
    if (admin.isTotpEnabled()) {
      if (!StringUtils.hasText(totpCode)) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "TOTP_REQUIRED", "Doğrulama kodu gerekli.");
      }
      OptionalLong step =
          Totp.matchingStep(
              totpEncryptor.decrypt(admin.getTotpSecret()),
              totpCode.trim(),
              now.getEpochSecond(),
              admin.getTotpLastStep());
      if (step.isEmpty()) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "TOTP_INVALID", "Doğrulama kodu hatalı.");
      }
      admin.consumeTotpStep(step.getAsLong());
    }
    admins.changePassword(admin.getId(), passwordEncoder.encode(newPassword), now);
    audit.record(
        AuditEvent.SAAS_ADMIN_PASSWORD_CHANGED,
        admin.getId(),
        admin.getEmail(),
        "SAAS_ADMIN:" + admin.getId(),
        null);
    notify(
        admin.getEmail(),
        "SaaS yöneticisi şifreniz değiştirildi",
        "ZTO Lojistik SaaS konsolu şifreniz değiştirildi ve açık oturumlarınız kapatıldı. Bu"
            + " işlemi siz yapmadıysanız diğer yöneticilere hemen bildirin.");
  }

  private void notify(String email, String subject, String text) {
    try {
      mailer.sendNotice(email, subject, text);
    } catch (RuntimeException ex) {
      log.warn("SaaS yöneticisi bildirimi gönderilemedi", ex);
    }
  }

  private SaasAdmin authenticate(String rawEmail, String password, Instant now) {
    String email = AuthService.normalize(rawEmail);
    Optional<SaasAdmin> found = admins.findByEmail(email);
    if (found.isEmpty()) {
      passwordEncoder.matches(password, DUMMY_HASH);
      throw failed(null, email);
    }
    SaasAdmin admin = found.get();
    if (admin.getLoginLock().isLocked(now)
        || !admin.isActive()
        || !passwordEncoder.matches(password, admin.getPasswordHash())) {
      admin.getLoginLock().recordFailure(now);
      admins.save(admin);
      throw failed(admin, email);
    }
    return admin;
  }

  private TokenResponse completeLogin(SaasAdmin admin) {
    admin.getLoginLock().reset();
    admins.save(admin);
    audit.record(AuditEvent.SAAS_LOGIN_SUCCESS, admin.getId(), admin.getEmail(), null, null);
    return new TokenResponse(tokens.issueSaasToken(admin), null, tokens.saasTokenTtlSeconds());
  }

  private void verifySecondFactor(SaasAdmin admin, String code, Instant now) {
    if (code == null || code.isBlank()) {
      throw new BusinessException(
          HttpStatus.UNAUTHORIZED, "TOTP_REQUIRED", "Doğrulama kodu gerekli.");
    }
    OptionalLong step =
        Totp.matchingStep(
            totpEncryptor.decrypt(admin.getTotpSecret()),
            code.trim(),
            now.getEpochSecond(),
            admin.getTotpLastStep());
    if (step.isEmpty()) {
      admin.getLoginLock().recordFailure(now);
      admins.save(admin);
      audit.record(AuditEvent.SAAS_LOGIN_FAILED, admin.getId(), admin.getEmail(), null, "TOTP");
      throw invalidCode();
    }
    admin.consumeTotpStep(step.getAsLong());
  }

  private static BusinessException invalidCode() {
    return new BusinessException(HttpStatus.UNAUTHORIZED, "TOTP_INVALID", "Doğrulama kodu hatalı.");
  }

  @Override
  public void run(ApplicationArguments args) {
    bootstrap();
    recover();
  }

  /**
   * Tek yönetici kilitlendiğinde kurtarma (DA 0.9): {@code BLACKROSE_SAAS_RECOVERY_EMAIL} {@code
   * eposta;YYYY-MM-DD} biçiminde tanımlıysa ve tarih geçmemişse açılışta o yöneticinin 2FA'sı ve
   * giriş kilidi sıfırlanır, tüm etkin yöneticilere bildirim gider. Tarihsiz ya da süresi geçmiş
   * değer uyarıyla yok sayılır. Değişken kullanımdan sonra kaldırılmalıdır
   * (docs/devreye-alma/yurutme/KILIT_ACMA.md); temiz hesapta bir şey yapılmaz.
   */
  private void recover() {
    Optional<String> target = recoveryTarget();
    if (target.isEmpty()) {
      return;
    }
    String email = target.get();
    log.warn("BLACKROSE_SAAS_RECOVERY_EMAIL tanımlı; kurtarmadan sonra kaldırın");
    Optional<SaasAdmin> found = admins.findByEmail(email);
    if (found.isEmpty()) {
      log.warn("Kurtarma: SaaS yöneticisi bulunamadı");
      return;
    }
    SaasAdmin admin = found.get();
    Instant now = Instant.now();
    if (!admin.isTotpEnabled()
        && admin.getTotpSecret() == null
        && !admin.getLoginLock().isLocked(now)) {
      return;
    }
    admins.resetTwoFactor(admin.getId(), now);
    audit.record(
        AuditEvent.SAAS_ADMIN_RECOVERED,
        admin.getId(),
        admin.getEmail(),
        "SAAS_ADMIN:" + admin.getId(),
        "Ortam değişkeniyle kurtarma");
    log.warn("Kurtarma: SaaS yöneticisinin 2FA'sı ve kilidi sıfırlandı");
    for (SaasAdmin recipient : admins.findByActiveTrue()) {
      notify(
          recipient.getEmail(),
          "SaaS yöneticisi ortam değişkeniyle kurtarıldı",
          "ZTO Lojistik SaaS konsolunda "
              + admin.getEmail()
              + " hesabının iki adımlı doğrulaması ve giriş kilidi sunucu ortam değişkeniyle"
              + " (BLACKROSE_SAAS_RECOVERY_EMAIL) sıfırlandı. Bu işlemden haberiniz yoksa"
              + " sunucu erişimini hemen denetleyin ve değişkeni kaldırın.");
    }
  }

  /** {@code eposta;YYYY-MM-DD}; tarih yoksa, okunamıyorsa ya da geçmişse değer yok sayılır. */
  private Optional<String> recoveryTarget() {
    if (!StringUtils.hasText(recoveryEmail)) {
      return Optional.empty();
    }
    int separator = recoveryEmail.indexOf(';');
    if (separator < 0) {
      log.warn(
          "BLACKROSE_SAAS_RECOVERY_EMAIL son kullanma tarihi taşımıyor (eposta;YYYY-MM-DD);"
              + " yok sayıldı");
      return Optional.empty();
    }
    LocalDate validUntil;
    try {
      validUntil = LocalDate.parse(recoveryEmail.substring(separator + 1).trim());
    } catch (DateTimeParseException ex) {
      log.warn("BLACKROSE_SAAS_RECOVERY_EMAIL tarihi okunamadı (YYYY-MM-DD); yok sayıldı");
      return Optional.empty();
    }
    // Tarih, kurulumu yapan yöneticinin takvimiyle yazılır: Türkiye saati.
    if (validUntil.isBefore(LocalDate.now(java.time.ZoneId.of("Europe/Istanbul")))) {
      log.warn("BLACKROSE_SAAS_RECOVERY_EMAIL süresi geçmiş; yok sayıldı, değişkeni kaldırın");
      return Optional.empty();
    }
    return Optional.of(AuthService.normalize(recoveryEmail.substring(0, separator)));
  }

  private void bootstrap() {
    String email = properties.bootstrapAdminEmail();
    String password = properties.bootstrapAdminPassword();
    if (!StringUtils.hasText(email) || !StringUtils.hasText(password)) {
      return;
    }
    String normalized = AuthService.normalize(email);
    if (admins.findByEmail(normalized).isEmpty()) {
      SaasAdmin admin = admins.save(new SaasAdmin(normalized, passwordEncoder.encode(password)));
      audit.record(
          AuditEvent.SAAS_ADMIN_BOOTSTRAPPED,
          admin.getId(),
          admin.getEmail(),
          "SAAS_ADMIN:" + admin.getId(),
          "Ortam değişkeniyle ilk yönetici");
      log.info("İlk SaaS yöneticisi oluşturuldu; bootstrap değişkenlerini kaldırın");
    }
  }

  private BusinessException failed(SaasAdmin admin, String email) {
    audit.record(
        AuditEvent.SAAS_LOGIN_FAILED, admin != null ? admin.getId() : null, email, null, null);
    return new BusinessException(
        HttpStatus.UNAUTHORIZED,
        "INVALID_CREDENTIALS",
        "E-posta veya şifre hatalı ya da hesap geçici olarak kilitli.");
  }
}
