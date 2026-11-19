package org.ece.blackrose.saas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.AbstractIntegrationTest;
import org.ece.blackrose.identity.repository.IdentityRepositories.SaasAdminRepository;
import org.ece.blackrose.identity.security.TokenService;
import org.ece.blackrose.identity.service.Totp;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

/** DA 0.9: ikinci SaaS yöneticisi, şifre ve 2FA sıfırlama. Paylaşılan yönetici değişmez. */
class SaasAdminManagementIT extends AbstractIntegrationTest {

  private static final String URL = "/api/v1/admin/saas-admins";
  private static final String NEW_PASSWORD = "Yeni-Yonetici-123";

  @Autowired SaasAdminRepository admins;
  @Autowired JdbcTemplate jdbc;
  @Autowired TokenService tokenService;

  private static String newEmail() {
    return "y" + UUID.randomUUID().toString().substring(0, 8) + "@blackrose.test";
  }

  private ResultActions postJson(String path, String token, Object payload) throws Exception {
    var request = post(path).with(bearer(token));
    if (payload != null) {
      request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(payload));
    }
    return mvc.perform(request);
  }

  private ResultActions adminLogin(String email, String password, String code) throws Exception {
    return mvc.perform(
        post("/api/v1/admin/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content(loginJson(email, password, code)));
  }

  private String create(String token, String email) throws Exception {
    return body(postJson(URL, token, Map.of("email", email, "password", NEW_PASSWORD))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.email").value(email))
            .andExpect(jsonPath("$.active").value(true))
            .andExpect(jsonPath("$.twoFactorEnabled").value(false)))
        .get("id")
        .asText();
  }

  /**
   * Kilitli hesap için token doğrudan üretilir: sıfırlamadan önce açılmış bir oturumu temsil eder.
   */
  private String sessionOf(String id) {
    return tokenService.issueSaasToken(admins.findById(UUID.fromString(id)).orElseThrow());
  }

  private long auditCount(String event, String target) {
    return jdbc.queryForObject(
        "select count(*) from admin.audit_log where event_type = ? and target = ?",
        Long.class,
        event,
        target);
  }

  @Test
  void yoneticiEklenirListelenirVeGirisYapabilir() throws Exception {
    String token = saasToken();
    String email = newEmail();
    String id = create(token, email);

    JsonNode list = body(mvc.perform(get(URL).with(bearer(token))).andExpect(status().isOk()));
    assertThat(list.findValuesAsText("email")).contains(email, "saas@blackrose.test");
    assertThat(list.findValues("passwordHash")).isEmpty();
    assertThat(list.findValues("totpSecret")).isEmpty();
    adminLogin(email, NEW_PASSWORD, null).andExpect(status().isOk());
    assertThat(auditCount("SAAS_ADMIN_CREATED", "SAAS_ADMIN:" + id)).isEqualTo(1);
    assertThat(SENT_NOTICES).anyMatch(n -> n.email().equals(email));
    assertThat(SENT_NOTICES).noneMatch(n -> n.text().contains(NEW_PASSWORD));

    postJson(URL, token, Map.of("email", email.toUpperCase(), "password", NEW_PASSWORD))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("SAAS_ADMIN_EMAIL_TAKEN"));
  }

  @Test
  void eklemeDogrulanir() throws Exception {
    String token = saasToken();
    postJson(URL, token, Map.of("email", "gecersiz", "password", NEW_PASSWORD))
        .andExpect(status().isBadRequest());
    postJson(URL, token, Map.of("email", newEmail(), "password", "kisa"))
        .andExpect(status().isBadRequest());
    postJson(URL, token, Map.of("email", newEmail(), "password", "sadeceharfsifre"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("PASSWORD_POLICY"));
  }

  @Test
  void sifreSifirlanirKilitAcilir() throws Exception {
    String token = saasToken();
    String email = newEmail();
    String id = create(token, email);
    for (int i = 0; i < 5; i++) {
      adminLogin(email, "Yanlis-Sifre-123", null).andExpect(status().isUnauthorized());
    }
    adminLogin(email, NEW_PASSWORD, null).andExpect(status().isUnauthorized());
    String oldSession = sessionOf(id);

    postJson(URL + "/" + id + "/password-reset", token, Map.of("newPassword", "Baska-Sifre-456"))
        .andExpect(status().isNoContent());

    adminLogin(email, NEW_PASSWORD, null).andExpect(status().isUnauthorized());
    adminLogin(email, "Baska-Sifre-456", null).andExpect(status().isOk());
    mvc.perform(get(URL).with(bearer(oldSession))).andExpect(status().isUnauthorized());
    assertThat(auditCount("SAAS_ADMIN_PASSWORD_RESET", "SAAS_ADMIN:" + id)).isEqualTo(1);

    postJson(URL + "/" + id + "/password-reset", token, Map.of("newPassword", ""))
        .andExpect(status().isBadRequest());
    postJson(
            URL + "/" + UUID.randomUUID() + "/password-reset",
            token,
            Map.of("newPassword", "Baska-Sifre-456"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("SAAS_ADMIN_NOT_FOUND"));
  }

  @Test
  void ikiAdimliDogrulamaSifirlanir() throws Exception {
    String token = saasToken();
    String email = newEmail();
    String id = create(token, email);
    String secret =
        body(mvc.perform(
                    post("/api/v1/admin/auth/2fa/setup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(email, NEW_PASSWORD, null)))
                .andExpect(status().isOk()))
            .get("secret")
            .asText();
    long step = Totp.stepAt(Instant.now().getEpochSecond());
    mvc.perform(
            post("/api/v1/admin/auth/2fa/enable")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    json.writeValueAsString(
                        Map.of(
                            "email",
                            email,
                            "password",
                            NEW_PASSWORD,
                            "code",
                            Totp.codeAt(secret, step - 1)))))
        .andExpect(status().isOk());
    adminLogin(email, NEW_PASSWORD, null).andExpect(jsonPath("$.code").value("TOTP_REQUIRED"));
    String oldSession =
        body(adminLogin(email, NEW_PASSWORD, Totp.codeAt(secret, step)).andExpect(status().isOk()))
            .get("accessToken")
            .asText();
    mvc.perform(get(URL).with(bearer(oldSession))).andExpect(status().isOk());

    postJson(URL + "/" + id + "/two-factor/reset", token, null).andExpect(status().isNoContent());

    adminLogin(email, NEW_PASSWORD, null).andExpect(status().isOk());
    mvc.perform(get(URL).with(bearer(oldSession))).andExpect(status().isUnauthorized());
    assertThat(admins.findById(UUID.fromString(id)).orElseThrow().getTotpSecret()).isNull();
    assertThat(auditCount("SAAS_ADMIN_TWO_FACTOR_RESET", "SAAS_ADMIN:" + id)).isEqualTo(1);
  }

  @Test
  void kendiHesabinaUygulanamaz() throws Exception {
    String token = saasToken();
    String self = admins.findByEmail("saas@blackrose.test").orElseThrow().getId().toString();

    postJson(URL + "/" + self + "/password-reset", token, Map.of("newPassword", "Baska-Sifre-456"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SELF_RESET_NOT_ALLOWED"));
    postJson(URL + "/" + self + "/two-factor/reset", token, null)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SELF_RESET_NOT_ALLOWED"));
    adminLogin("saas@blackrose.test", "Test-Admin-12345", null).andExpect(status().isOk());
  }

  private static final String CHANGE = "/api/v1/admin/auth/change-password";

  private String accessToken(ResultActions login) throws Exception {
    return body(login.andExpect(status().isOk())).get("accessToken").asText();
  }

  @Test
  void yoneticiKendiSifresiniDegistirirOturumlarKapanir() throws Exception {
    String email = newEmail();
    String id = create(saasToken(), email);
    String session = accessToken(adminLogin(email, NEW_PASSWORD, null));

    postJson(
            CHANGE,
            session,
            Map.of("currentPassword", "Yanlis-Sifre-123", "newPassword", "Kendi-Sifrem-789"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("PASSWORD_INCORRECT"));
    postJson(CHANGE, session, Map.of("currentPassword", NEW_PASSWORD, "newPassword", "zayifsifre"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("PASSWORD_POLICY"));
    postJson(CHANGE, session, Map.of("currentPassword", NEW_PASSWORD))
        .andExpect(status().isBadRequest());

    postJson(
            CHANGE,
            session,
            Map.of("currentPassword", NEW_PASSWORD, "newPassword", "Kendi-Sifrem-789"))
        .andExpect(status().isNoContent());

    mvc.perform(get(URL).with(bearer(session))).andExpect(status().isUnauthorized());
    adminLogin(email, NEW_PASSWORD, null).andExpect(status().isUnauthorized());
    adminLogin(email, "Kendi-Sifrem-789", null).andExpect(status().isOk());
    assertThat(auditCount("SAAS_ADMIN_PASSWORD_CHANGED", "SAAS_ADMIN:" + id)).isEqualTo(1);
  }

  @Test
  void ikiAdimliYoneticiSifreDegistirirkenKodVerir() throws Exception {
    String email = newEmail();
    create(saasToken(), email);
    String secret =
        body(mvc.perform(
                    post("/api/v1/admin/auth/2fa/setup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(email, NEW_PASSWORD, null)))
                .andExpect(status().isOk()))
            .get("secret")
            .asText();
    long step = Totp.stepAt(Instant.now().getEpochSecond());
    String session =
        body(mvc.perform(
                    post("/api/v1/admin/auth/2fa/enable")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            json.writeValueAsString(
                                Map.of(
                                    "email",
                                    email,
                                    "password",
                                    NEW_PASSWORD,
                                    "code",
                                    Totp.codeAt(secret, step - 1)))))
                .andExpect(status().isOk()))
            .get("accessToken")
            .asText();

    postJson(
            CHANGE,
            session,
            Map.of("currentPassword", NEW_PASSWORD, "newPassword", "Kendi-Sifrem-789"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("TOTP_REQUIRED"));
    postJson(
            CHANGE,
            session,
            Map.of(
                "currentPassword",
                NEW_PASSWORD,
                "newPassword",
                "Kendi-Sifrem-789",
                "totpCode",
                "000000"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("TOTP_INVALID"));
    postJson(
            CHANGE,
            session,
            Map.of(
                "currentPassword",
                NEW_PASSWORD,
                "newPassword",
                "Kendi-Sifrem-789",
                "totpCode",
                Totp.codeAt(secret, step)))
        .andExpect(status().isNoContent());

    adminLogin(email, "Kendi-Sifrem-789", Totp.codeAt(secret, step + 1)).andExpect(status().isOk());
  }

  @Test
  void kiraciKullanicisiSifreDegistiremez() throws Exception {
    createTenant("sadm-b");
    var payload = Map.of("currentPassword", PASSWORD, "newPassword", "Kendi-Sifrem-789");
    mvc.perform(
            post(CHANGE)
                .with(asOwner("sadm-b"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(payload)))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            post(CHANGE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(payload)))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void kiraciKullanicisiVeOturumsuzErisemez() throws Exception {
    createTenant("sadm-a");
    String id = admins.findByEmail("saas@blackrose.test").orElseThrow().getId().toString();

    mvc.perform(get(URL)).andExpect(status().isUnauthorized());
    mvc.perform(get(URL).with(asOwner("sadm-a"))).andExpect(status().isUnauthorized());
    mvc.perform(post(URL + "/" + id + "/two-factor/reset").with(asOwner("sadm-a")))
        .andExpect(status().isUnauthorized());
  }
}
