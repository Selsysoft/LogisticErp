package org.ece.blackrose.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.AbstractIntegrationTest;
import org.ece.blackrose.identity.service.Totp;
import org.ece.blackrose.identity.web.AuthController;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;

/** DA 0.9: kiracı kullanıcısının 2FA'sını yönetici sıfırlar. */
class UserTwoFactorResetIT extends AbstractIntegrationTest {

  private static final String ID = "/api/v1/identity/users/";

  @Autowired JdbcTemplate jdbc;
  @Autowired TenantRepository tenants;

  @Test
  void yoneticiKullanicininIkiAdimliDogrulamasiniSifirlarOturumlariIptalEder() throws Exception {
    String t = "tfr-a";
    createTenant(t);
    String email = "ops@" + t + ".test";
    String userId = invite(t, email);
    String userToken = acceptInviteAndLogin(t, email);
    String secret = enableTwoFactor(t, userToken);
    long step = Totp.stepAt(Instant.now().getEpochSecond());
    MockHttpServletResponse session =
        postLogin(t, email, PASSWORD, Totp.codeAt(secret, step))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse();
    String access = json.readTree(session.getContentAsString()).get("accessToken").asText();
    String refresh = session.getCookie(AuthController.REFRESH_COOKIE).getValue();

    mvc.perform(post(ID + userId + "/two-factor/reset").with(asOwner(t)))
        .andExpect(status().isNoContent());

    mvc.perform(get("/api/v1/auth/me").with(tenant(t)).with(bearer(access)))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            post("/api/v1/auth/refresh")
                .with(tenant(t))
                .cookie(new Cookie(AuthController.REFRESH_COOKIE, refresh)))
        .andExpect(status().isUnauthorized());
    postLogin(t, email, PASSWORD, null).andExpect(status().isOk());
    mvc.perform(get(ID + userId).with(asOwner(t)))
        .andExpect(jsonPath("$.twoFactorEnabled").value(false));
    String schema = tenants.findByCode(t).orElseThrow().getSchemaName();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from \"%s\".audit_log where event_type = ? and target = ?"
                    .formatted(schema),
                Long.class,
                "USER_TWO_FACTOR_RESET",
                "USER:" + userId))
        .isEqualTo(1);
    assertThat(SENT_NOTICES)
        .anyMatch(n -> n.email().equals(email) && n.subject().contains("İki adımlı doğrulama"));
  }

  @Test
  void yetkisizKullaniciSifirlayamaz() throws Exception {
    String t = "tfr-b";
    createTenant(t);
    String email = "ops@" + t + ".test";
    invite(t, email);
    String userToken = acceptInviteAndLogin(t, email);
    String ownerId = userIdOf(t, ownerEmail(t));

    mvc.perform(post(ID + ownerId + "/two-factor/reset").with(tenant(t)).with(bearer(userToken)))
        .andExpect(status().isForbidden());
  }

  @Test
  void kendiHesabinaUygulanamaz() throws Exception {
    String t = "tfr-c";
    createTenant(t);
    String ownerId = userIdOf(t, ownerEmail(t));

    mvc.perform(post(ID + ownerId + "/two-factor/reset").with(asOwner(t)))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SELF_RESET_NOT_ALLOWED"));
  }

  @Test
  void baskaKiracininKullanicisiBulunamaz() throws Exception {
    createTenant("tfr-d");
    createTenant("tfr-e");
    String otherUser = invite("tfr-d", "ops@tfr-d.test");

    mvc.perform(post(ID + otherUser + "/two-factor/reset").with(asOwner("tfr-e")))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
    mvc.perform(post(ID + UUID.randomUUID() + "/two-factor/reset").with(asOwner("tfr-e")))
        .andExpect(status().isNotFound());
  }

  // Yardımcılar

  private String invite(String t, String email) throws Exception {
    String operations = null;
    for (JsonNode role : body(mvc.perform(get("/api/v1/identity/roles").with(asOwner(t))))) {
      if ("OPERATIONS".equals(role.get("code").asText())) {
        operations = role.get("id").asText();
      }
    }
    return body(mvc.perform(
                post("/api/v1/identity/users")
                    .with(asOwner(t))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        json.writeValueAsString(
                            Map.of(
                                "email",
                                email,
                                "fullName",
                                "Operasyon",
                                "roleIds",
                                List.of(operations)))))
            .andExpect(status().isCreated()))
        .get("id")
        .asText();
  }

  private String enableTwoFactor(String t, String token) throws Exception {
    String secret =
        body(mvc.perform(post("/api/v1/auth/2fa/setup").with(tenant(t)).with(bearer(token)))
                .andExpect(status().isOk()))
            .get("secret")
            .asText();
    long step = Totp.stepAt(Instant.now().getEpochSecond());
    mvc.perform(
            post("/api/v1/auth/2fa/enable")
                .with(tenant(t))
                .with(bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("code", Totp.codeAt(secret, step - 1)))))
        .andExpect(status().isNoContent());
    return secret;
  }

  private String userIdOf(String t, String email) throws Exception {
    for (JsonNode user :
        body(mvc.perform(get("/api/v1/identity/users").with(asOwner(t)))).path("content")) {
      if (user.get("email").asText().equals(email)) {
        return user.get("id").asText();
      }
    }
    throw new AssertionError("Kullanıcı yok: " + email);
  }
}
