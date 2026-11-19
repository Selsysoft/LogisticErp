package org.ece.blackrose.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.AbstractIntegrationTest;
import org.ece.blackrose.identity.domain.SaasAdmin;
import org.ece.blackrose.identity.domain.UserAccount;
import org.ece.blackrose.identity.repository.IdentityRepositories.SaasAdminRepository;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserAccountRepository;
import org.ece.blackrose.tenant.TenantContext;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Eşzamanlı giriş ile kilit açma yarışı: giriş yolunda okunmuş bayat kayıt kaydedildiğinde araya
 * giren sıfırlamanın {@code token_version} artışı ve 2FA temizliği ezilmez (@DynamicUpdate +
 * hedefli UPDATE).
 */
class LoginResetRaceIT extends AbstractIntegrationTest {

  @Autowired SaasAdminRepository admins;
  @Autowired UserAccountRepository users;
  @Autowired TenantRepository tenants;
  @Autowired PlatformTransactionManager transactionManager;
  @Autowired JdbcTemplate jdbc;

  private TransactionTemplate outer() {
    return new TransactionTemplate(transactionManager);
  }

  private TransactionTemplate concurrent() {
    TransactionTemplate template = new TransactionTemplate(transactionManager);
    template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    return template;
  }

  @Test
  void bayatYoneticiKaydiSifirlamayiEzmez() {
    SaasAdmin created =
        new SaasAdmin("race" + UUID.randomUUID().toString().substring(0, 8) + "@b.test", "hash");
    created.startTotpSetup("sifreli-gizli");
    created.enableTotp();
    UUID id = admins.save(created).getId();

    outer()
        .executeWithoutResult(
            status -> {
              SaasAdmin stale = admins.findById(id).orElseThrow();
              concurrent()
                  .executeWithoutResult(
                      inner -> assertThat(admins.resetTwoFactor(id, Instant.now())).isOne());
              // Giriş yolu: hatalı deneme sayılır, son TOTP adımı işlenir.
              stale.getLoginLock().recordFailure(Instant.now());
              stale.consumeTotpStep(42);
              admins.save(stale);
            });

    Map<String, Object> row =
        jdbc.queryForMap(
            "select token_version, totp_secret, totp_enabled, failed_login_count"
                + " from admin.saas_admin where id = ?",
            id);
    assertThat(row.get("token_version")).isEqualTo(1);
    assertThat(row.get("totp_secret")).isNull();
    assertThat(row.get("totp_enabled")).isEqualTo(false);
    assertThat(row.get("failed_login_count")).isEqualTo(1);
  }

  @Test
  void bayatKullaniciKaydiSifirlamayiEzmez() throws Exception {
    String t = "lrr-a";
    createTenant(t);
    String schema = tenants.findByCode(t).orElseThrow().getSchemaName();
    TenantContext.set(t, schema);
    try {
      UUID id = users.findByEmail(ownerEmail(t)).orElseThrow().getId();
      int before =
          jdbc.queryForObject(
              "select token_version from \"%s\".app_user where id = ?".formatted(schema),
              Integer.class,
              id);

      outer()
          .executeWithoutResult(
              status -> {
                UserAccount stale = users.findById(id).orElseThrow();
                concurrent()
                    .executeWithoutResult(
                        inner -> assertThat(users.resetTwoFactor(id, Instant.now())).isOne());
                stale.getLoginLock().recordFailure(Instant.now());
                users.save(stale);
              });

      assertThat(
              jdbc.queryForObject(
                  "select token_version from \"%s\".app_user where id = ?".formatted(schema),
                  Integer.class,
                  id))
          .isEqualTo(before + 1);
      assertThat(
              jdbc.queryForObject(
                  "select failed_login_count from \"%s\".app_user where id = ?".formatted(schema),
                  Integer.class,
                  id))
          .isEqualTo(1);
    } finally {
      TenantContext.clear();
    }
  }
}
