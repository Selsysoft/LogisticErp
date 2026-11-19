package org.ece.blackrose.identity.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.domain.SaasAdmin;
import org.ece.blackrose.identity.repository.IdentityRepositories.SaasAdminRepository;
import org.ece.blackrose.identity.repository.IdentityRepositories.SaasRevokedTokenRepository;
import org.ece.blackrose.identity.security.SecurityProperties;
import org.ece.blackrose.identity.security.TokenService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * DA 0.9: BLACKROSE_SAAS_RECOVERY_EMAIL ({@code eposta;YYYY-MM-DD}) açılışta yöneticinin 2FA'sını
 * ve kilidini sıfırlar; tarihsiz ya da süresi geçmiş değer yok sayılır.
 */
class SaasRecoveryTest {

  private static final String EMAIL = "kurtar@blackrose.test";
  private static final String OTHER = "diger@blackrose.test";

  private final SaasAdminRepository admins = mock(SaasAdminRepository.class);
  private final AuditService audit = mock(AuditService.class);
  private final AccountMailer mailer = mock(AccountMailer.class);
  private final PasswordEncoder encoder = mock(PasswordEncoder.class);

  private SaasAuthService service(String recoveryValue) {
    return service(recoveryValue, null, null);
  }

  private SaasAuthService service(String recoveryValue, String bootEmail, String bootPassword) {
    SecurityProperties properties =
        new SecurityProperties(
            "x".repeat(32),
            "y".repeat(32),
            Duration.ofMinutes(5),
            Duration.ofDays(1),
            Duration.ofHours(1),
            "http://localhost",
            "no-reply@blackrose.test",
            bootEmail,
            bootPassword,
            true);
    return new SaasAuthService(
        admins,
        encoder,
        mock(TokenService.class),
        properties,
        audit,
        mock(TextEncryptor.class),
        mock(SaasRevokedTokenRepository.class),
        mailer,
        recoveryValue);
  }

  private static SaasAdmin lockedTwoFactorAdmin() {
    SaasAdmin admin = new SaasAdmin(EMAIL, "hash");
    admin.startTotpSetup("sifreli-gizli");
    admin.enableTotp();
    for (int i = 0; i < 5; i++) {
      admin.getLoginLock().recordFailure(Instant.now());
    }
    return admin;
  }

  private static String validUntil(LocalDate date) {
    return " Kurtar@Blackrose.test ; " + date;
  }

  @Test
  void kurtarmaDegiskeniSifirlarVeTumYoneticilereBildirir() {
    SaasAdmin admin = lockedTwoFactorAdmin();
    SaasAdmin other = new SaasAdmin(OTHER, "hash");
    when(admins.findByEmail(EMAIL)).thenReturn(Optional.of(admin));
    when(admins.findByActiveTrue()).thenReturn(List.of(admin, other));

    service(validUntil(LocalDate.now())).run(new DefaultApplicationArguments());

    verify(admins).resetTwoFactor(eq(admin.getId()), any());
    verify(admins, never()).save(any());
    verify(audit)
        .record(
            eq(AuditEvent.SAAS_ADMIN_RECOVERED),
            eq(admin.getId()),
            eq(EMAIL),
            eq("SAAS_ADMIN:" + admin.getId()),
            anyString());
    verify(mailer).sendNotice(eq(EMAIL), anyString(), anyString());
    verify(mailer).sendNotice(eq(OTHER), anyString(), anyString());
  }

  @Test
  void tarihsizYaDaSuresiGecmisDegerYokSayilir() {
    SaasAdmin admin = lockedTwoFactorAdmin();
    when(admins.findByEmail(EMAIL)).thenReturn(Optional.of(admin));

    service(EMAIL).run(new DefaultApplicationArguments());
    service(validUntil(LocalDate.now().minusDays(1))).run(new DefaultApplicationArguments());
    service(EMAIL + ";2026-13-45").run(new DefaultApplicationArguments());

    verify(admins, never()).resetTwoFactor(any(), any());
    verify(audit, never()).record(eq(AuditEvent.SAAS_ADMIN_RECOVERED), any(), any(), any(), any());
    verify(mailer, never()).sendNotice(anyString(), anyString(), anyString());
  }

  @Test
  void temizHesaptaTekrarYazmaz() {
    SaasAdmin admin = new SaasAdmin(EMAIL, "hash");
    when(admins.findByEmail(EMAIL)).thenReturn(Optional.of(admin));

    service(validUntil(LocalDate.now().plusDays(1))).run(new DefaultApplicationArguments());

    verify(admins, never()).resetTwoFactor(any(), any());
    verify(audit, never()).record(eq(AuditEvent.SAAS_ADMIN_RECOVERED), any(), any(), any(), any());
  }

  @Test
  void bilinmeyenYoneticiVeBosDegiskenHicbirSeyYapmaz() {
    when(admins.findByEmail(anyString())).thenReturn(Optional.empty());

    service("yok@blackrose.test;" + LocalDate.now()).run(new DefaultApplicationArguments());
    service("").run(new DefaultApplicationArguments());
    service(null).run(new DefaultApplicationArguments());

    verify(admins, never()).resetTwoFactor(any(), any());
    verify(audit, never()).record(any(), any(), any(), any(), any());
  }

  @Test
  void ilkYoneticiOlusturulmasiDenetimeYazilir() {
    when(admins.findByEmail(EMAIL)).thenReturn(Optional.empty());
    when(encoder.encode("Ilk-Sifre-12345")).thenReturn("hash");
    when(admins.save(any())).thenAnswer(call -> call.getArgument(0));

    service(null, " Kurtar@Blackrose.test ", "Ilk-Sifre-12345")
        .run(new DefaultApplicationArguments());

    verify(admins).save(any(SaasAdmin.class));
    verify(audit)
        .record(
            eq(AuditEvent.SAAS_ADMIN_BOOTSTRAPPED),
            any(),
            eq(EMAIL),
            anyString(),
            eq("Ortam değişkeniyle ilk yönetici"));
  }
}
