package org.ece.blackrose.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.ece.blackrose.AbstractIntegrationTest;
import org.ece.blackrose.saas.service.SubscriptionService;
import org.ece.blackrose.tenant.domain.TenantStatus;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.ece.blackrose.tenant.service.TenantMigrator;
import org.ece.blackrose.tenant.service.TenantService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;

/** DA 0.9: takılan kiracı kurulumu SaaS konsolundan yeniden denenir. */
class TenantRecoveryIT extends AbstractIntegrationTest {

  @MockitoSpyBean TenantMigrator migrator;
  @Autowired TenantRepository tenants;
  @Autowired JdbcTemplate jdbc;

  @MockitoSpyBean SubscriptionService subscriptions;
  @Autowired TenantService tenantService;

  @AfterEach
  void restoreMigrator() {
    doCallRealMethod().when(migrator).migrate(anyString());
    doCallRealMethod().when(subscriptions).startTrial(any(), any(), any(), any());
  }

  private ResultActions retry(String code, Object payload) throws Exception {
    var request = post("/api/v1/admin/tenants/" + code + "/retry-provisioning");
    if (payload != null) {
      request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(payload));
    }
    return mvc.perform(request.with(bearer(saasToken())));
  }

  private void failProvisioning(String code) throws Exception {
    doThrow(new IllegalStateException("göç hatası")).when(migrator).migrate(anyString());
    postTenant(code).andExpect(status().isInternalServerError());
    doCallRealMethod().when(migrator).migrate(anyString());
  }

  private TenantStatus statusOf(String code) {
    return tenants.findByCode(code).orElseThrow().getStatus();
  }

  @Test
  void basarisizKurulumYenidenDenenirSahipDavetEdilir() throws Exception {
    failProvisioning("rcv-a");
    doThrow(new IllegalStateException("yine hata")).when(migrator).migrate(anyString());
    retry("rcv-a", null)
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.code").value("TENANT_PROVISIONING_FAILED"));
    assertThat(statusOf("rcv-a")).isEqualTo(TenantStatus.FAILED);
    doCallRealMethod().when(migrator).migrate(anyString());

    retry("rcv-a", Map.of("ownerEmail", ownerEmail("rcv-a"), "ownerFullName", "Firma Sahibi"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"));

    assertThat(statusOf("rcv-a")).isEqualTo(TenantStatus.ACTIVE);
    String token = acceptInviteAndLogin("rcv-a", ownerEmail("rcv-a"));
    mvc.perform(get("/api/v1/organization/branches").with(tenant("rcv-a")).with(bearer(token)))
        .andExpect(status().isOk());
    assertThat(
            jdbc.queryForObject(
                "select count(*) from admin.audit_log where event_type = ? and target = ?",
                Long.class,
                "TENANT_PROVISIONING_RETRIED",
                "rcv-a"))
        .isEqualTo(2);
    assertThat(lastRetryDetails("rcv-a")).contains(ownerEmail("rcv-a")).contains("FAILED");
  }

  private String lastRetryDetails(String code) {
    return jdbc.queryForObject(
        "select details from admin.audit_log where event_type = 'TENANT_PROVISIONING_RETRIED'"
            + " and target = ? order by created_at desc limit 1",
        String.class,
        code);
  }

  private void failSubscription(String code) throws Exception {
    doThrow(new IllegalStateException("abonelik hatası"))
        .when(subscriptions)
        .startTrial(any(), any(), any(), any());
    postTenant(code).andExpect(status().isInternalServerError());
    doCallRealMethod().when(subscriptions).startTrial(any(), any(), any(), any());
  }

  @Test
  void sahipVarkenIstenenYeniSahipAcilmaz() throws Exception {
    failSubscription("rcv-h");
    String schema = tenants.findByCode("rcv-h").orElseThrow().getSchemaName();

    retry("rcv-h", Map.of("ownerEmail", "baska@rcv-h.test", "ownerFullName", "Başka Sahip"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("TENANT_OWNER_EXISTS"));

    assertThat(
            jdbc.queryForObject(
                "select count(*) from \"%s\".app_user where email = ?".formatted(schema),
                Long.class,
                "baska@rcv-h.test"))
        .isZero();
    assertThat(statusOf("rcv-h")).isEqualTo(TenantStatus.FAILED);
    retry("rcv-h", null).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
    assertThat(lastRetryDetails("rcv-h")).doesNotContain("@");
  }

  @Test
  void askidakiKiraciYenidenDenenmezDurumuKorunur() throws Exception {
    createTenant("rcv-i");
    jdbc.update(
        "update admin.tenant set status = 'SUSPENDED', updated_at = now() - interval '1 day'"
            + " where code = ?",
        "rcv-i");

    retry("rcv-i", null)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("TENANT_NOT_RECOVERABLE"));

    assertThat(statusOf("rcv-i")).isEqualTo(TenantStatus.SUSPENDED);
  }

  @Test
  void acilistaYarimKalanKurulumBasarisizSayilir() throws Exception {
    failProvisioning("rcv-g");
    jdbc.update(
        "update admin.tenant set status = 'PROVISIONING', updated_at = now() where code = ?",
        "rcv-g");

    tenantService.failInterruptedProvisioning();

    assertThat(statusOf("rcv-g")).isEqualTo(TenantStatus.FAILED);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from admin.audit_log where event_type = ? and target = ?",
                Long.class,
                "TENANT_PROVISIONING_INTERRUPTED",
                "rcv-g"))
        .isEqualTo(1);
    retry("rcv-g", Map.of("ownerEmail", ownerEmail("rcv-g"), "ownerFullName", "Firma Sahibi"))
        .andExpect(status().isOk());
  }

  @Test
  void takilanKurulumOnBesDakikadanSonraYenidenDenenir() throws Exception {
    failProvisioning("rcv-b");
    jdbc.update(
        "update admin.tenant set status = 'PROVISIONING', updated_at = now() where code = ?",
        "rcv-b");
    retry("rcv-b", null)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("TENANT_NOT_RECOVERABLE"));

    jdbc.update(
        "update admin.tenant set updated_at = now() - interval '16 minutes' where code = ?",
        "rcv-b");
    retry("rcv-b", Map.of("ownerEmail", ownerEmail("rcv-b")))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("TENANT_OWNER_NAME_REQUIRED"));
    // Göç sahip davetinden önce düştü: sahipsiz kiracı etkinleştirilmez, FAILED kalır.
    retry("rcv-b", null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("TENANT_OWNER_REQUIRED"));
    assertThat(statusOf("rcv-b")).isEqualTo(TenantStatus.FAILED);
    retry("rcv-b", Map.of("ownerEmail", ownerEmail("rcv-b"), "ownerFullName", "Firma Sahibi"))
        .andExpect(status().isOk());
    assertThat(statusOf("rcv-b")).isEqualTo(TenantStatus.ACTIVE);
  }

  @Test
  void sahipVarsaGovdesizDenemeEtkinlestirirPlanKorunur() throws Exception {
    doThrow(new IllegalStateException("abonelik hatası"))
        .when(subscriptions)
        .startTrial(any(), any(), any(), any());
    mvc.perform(
            post("/api/v1/admin/tenants")
                .with(bearer(saasToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(tenantJson("rcv-e").replace("}", ",\"trialDays\":7}")))
        .andExpect(status().isInternalServerError());
    doCallRealMethod().when(subscriptions).startTrial(any(), any(), any(), any());
    assertThat(statusOf("rcv-e")).isEqualTo(TenantStatus.FAILED);

    retry("rcv-e", null).andExpect(status().isOk());

    assertThat(statusOf("rcv-e")).isEqualTo(TenantStatus.ACTIVE);
    assertThat(
            jdbc.queryForObject(
                "select s.trial_ends_on - current_date from admin.subscription s"
                    + " join admin.tenant t on t.id = s.tenant_id where t.code = ?",
                Integer.class,
                "rcv-e"))
        .isBetween(6, 8);
  }

  @Test
  void suranKurulumIkinciKezBaslatilmaz() throws Exception {
    failProvisioning("rcv-f");
    var id = tenants.findByCode("rcv-f").orElseThrow().getId();
    Instant now = Instant.now();
    Instant stuckBefore = now.minus(Duration.ofMinutes(15));
    assertThat(tenants.claimProvisioning(id, now, stuckBefore)).isEqualTo(1);
    assertThat(tenants.claimProvisioning(id, now, stuckBefore)).isZero();
    retry("rcv-f", null)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("TENANT_NOT_RECOVERABLE"));
  }

  @Test
  void etkinKiraciVeBilinmeyenKodReddedilir() throws Exception {
    createTenant("rcv-c");
    retry("rcv-c", null)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("TENANT_NOT_RECOVERABLE"));
    retry("rcv-yok", null)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("TENANT_NOT_FOUND"));
    retry("rcv-c", Map.of("ownerEmail", "gecersiz", "ownerFullName", "X"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void kiraciKullanicisiErisemez() throws Exception {
    createTenant("rcv-d");
    mvc.perform(post("/api/v1/admin/tenants/rcv-d/retry-provisioning").with(asOwner("rcv-d")))
        .andExpect(status().isUnauthorized());
    mvc.perform(post("/api/v1/admin/tenants/rcv-d/retry-provisioning"))
        .andExpect(status().isUnauthorized());
  }
}
