package org.ece.blackrose.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.Cookie;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.AbstractIntegrationTest;
import org.ece.blackrose.identity.web.AuthController;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

/** DA 3.14: yönetici şifre tanımlar/sıfırlar, ilk girişte değiştir, devre dışı bırakma. */
class UserPasswordAdminIT extends AbstractIntegrationTest {

  private static final String USERS = "/api/v1/identity/users/";
  private static final String NEW_PASSWORD = "Yeni-Sifre-67890";

  @Autowired JdbcTemplate jdbc;
  @Autowired TenantRepository tenants;

  @Test
  void davetliKullaniciyaTanimlananSifreyleGirilirVeHesapEtkinlesir() throws Exception {
    String t = "upw-a";
    createTenant(t);
    String email = "ops@" + t + ".test";
    String id = invite(t, email, "OPERATIONS");

    setUserPassword(t, asOwner(t), id, PASSWORD, false).andExpect(status().isNoContent());

    String token = login(t, email, PASSWORD, null).get("accessToken").asText();
    mvc.perform(get("/api/v1/auth/me").with(tenant(t)).with(bearer(token)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.mustChangePassword").value(false));
    mvc.perform(get(USERS + id).with(asOwner(t)))
        .andExpect(jsonPath("$.status").value("ACTIVE"))
        .andExpect(jsonPath("$.mustChangePassword").value(false));
    // Davet bağlantısı artık kullanılamaz.
    setPassword(t, SENT_TOKENS.get(email), "Baska-Sifre-11111").andExpect(status().isBadRequest());
    assertThat(auditCount(t, "USER_PASSWORD_SET", email)).isEqualTo(1);
  }

  @Test
  void ilkGiristeDegistirZorunluysaDigerUclarKapaliDegistirinceAcilir() throws Exception {
    String t = "upw-b";
    createTenant(t);
    String email = "ops@" + t + ".test";
    String id = invite(t, email, "OPERATIONS");
    setUserPassword(t, asOwner(t), id, PASSWORD, true).andExpect(status().isNoContent());

    String token = login(t, email, PASSWORD, null).get("accessToken").asText();
    mvc.perform(get("/api/v1/auth/me").with(tenant(t)).with(bearer(token)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.mustChangePassword").value(true));
    mvc.perform(get("/api/v1/shipment/shipments").with(tenant(t)).with(bearer(token)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
    mvc.perform(get("/api/v1/organization/branches").with(tenant(t)).with(bearer(token)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));

    mvc.perform(
            post("/api/v1/auth/password")
                .with(tenant(t))
                .with(bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    json.writeValueAsString(
                        Map.of("currentPassword", PASSWORD, "newPassword", NEW_PASSWORD))))
        .andExpect(status().isNoContent());

    String fresh = login(t, email, NEW_PASSWORD, null).get("accessToken").asText();
    mvc.perform(get("/api/v1/auth/me").with(tenant(t)).with(bearer(fresh)))
        .andExpect(jsonPath("$.mustChangePassword").value(false));
    mvc.perform(get("/api/v1/shipment/shipments").with(tenant(t)).with(bearer(fresh)))
        .andExpect(status().isOk());
  }

  @Test
  void sifreSifirlamaOturumlariDusururVeDevreDisiKullaniciGiremez() throws Exception {
    String t = "upw-c";
    createTenant(t);
    String email = "ops@" + t + ".test";
    String id = invite(t, email, "OPERATIONS");
    setUserPassword(t, asOwner(t), id, PASSWORD, false).andExpect(status().isNoContent());
    MockHttpServletResponse session =
        postLogin(t, email, PASSWORD, null).andExpect(status().isOk()).andReturn().getResponse();
    String access = json.readTree(session.getContentAsString()).get("accessToken").asText();
    String refresh = session.getCookie(AuthController.REFRESH_COOKIE).getValue();

    // Yönetici şifreyi sıfırlar: açık oturum ve yenileme token'ı düşer.
    setUserPassword(t, asOwner(t), id, NEW_PASSWORD, false).andExpect(status().isNoContent());
    mvc.perform(get("/api/v1/auth/me").with(tenant(t)).with(bearer(access)))
        .andExpect(status().isUnauthorized());
    refresh(t, refresh).andExpect(status().isUnauthorized());
    postLogin(t, email, PASSWORD, null).andExpect(status().isUnauthorized());

    MockHttpServletResponse second =
        postLogin(t, email, NEW_PASSWORD, null)
            .andExpect(status().isOk())
            .andReturn()
            .getResponse();
    String secondRefresh = second.getCookie(AuthController.REFRESH_COOKIE).getValue();

    updateUser(t, id, email, false).andExpect(status().isOk());
    refresh(t, secondRefresh).andExpect(status().isUnauthorized());
    postLogin(t, email, NEW_PASSWORD, null).andExpect(status().isUnauthorized());
    // Devre dışı kullanıcıya şifre tanımlamak hesabı açmaz.
    setUserPassword(t, asOwner(t), id, PASSWORD, false)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("USER_DISABLED"));

    updateUser(t, id, email, true).andExpect(status().isOk());
    postLogin(t, email, NEW_PASSWORD, null).andExpect(status().isOk());
    assertThat(auditCount(t, "USER_DISABLED", email)).isEqualTo(1);
    assertThat(auditCount(t, "USER_ENABLED", email)).isEqualTo(1);
  }

  /**
   * SaaS konsolundan şifre sıfırlama kiracı içi yolla aynıdır: açık oturum ve yenileme token'ı
   * düşer, bekleyen bağlantılar geçersizleşir, ilk girişte değiştirmek zorunludur; devre dışı hesap
   * açılmaz (409); denetim olayı doğru.
   */
  @Test
  void saasKonsolSifirlamasiOturumlariDusururDevreDisiHesabiAcmaz() throws Exception {
    String t = "upw-s";
    createTenant(t);
    String email = "ops@" + t + ".test";
    String id = invite(t, email, "OPERATIONS");
    setUserPassword(t, asOwner(t), id, PASSWORD, false).andExpect(status().isNoContent());
    MockHttpServletResponse session =
        postLogin(t, email, PASSWORD, null).andExpect(status().isOk()).andReturn().getResponse();
    String refresh = session.getCookie(AuthController.REFRESH_COOKIE).getValue();
    String tenantId = tenants.findByCode(t).orElseThrow().getId().toString();

    saasReset(tenantId, email, NEW_PASSWORD).andExpect(status().isNoContent());
    refresh(t, refresh).andExpect(status().isUnauthorized());
    String token = login(t, email, NEW_PASSWORD, null).get("accessToken").asText();
    mvc.perform(get("/api/v1/auth/me").with(tenant(t)).with(bearer(token)))
        .andExpect(jsonPath("$.mustChangePassword").value(true));
    assertThat(auditCount(t, "USER_PASSWORD_SET", email)).isEqualTo(2);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from admin.audit_log where event_type = ? and target = ?",
                Long.class,
                "TENANT_USER_PASSWORD_RESET",
                t))
        .isEqualTo(1);

    updateUser(t, id, email, false).andExpect(status().isOk());
    saasReset(tenantId, email, PASSWORD)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("USER_DISABLED"));
    postLogin(t, email, PASSWORD, null).andExpect(status().isUnauthorized());
  }

  private ResultActions saasReset(String tenantId, String email, String password) throws Exception {
    return mvc.perform(
        put("/api/v1/admin/tenants/" + tenantId + "/users/password")
            .with(bearer(saasToken()))
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", email, "newPassword", password))));
  }

  @Test
  void kendiHesabiDevreDisiBirakilamazVeSifresiBuUctanTanimlanamaz() throws Exception {
    String t = "upw-d";
    createTenant(t);
    String ownerId = userIdOf(t, ownerEmail(t));

    updateUser(t, ownerId, ownerEmail(t), false)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SELF_DISABLE_NOT_ALLOWED"));
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                    USERS + ownerId)
                .with(asOwner(t)))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SELF_DISABLE_NOT_ALLOWED"));
    setUserPassword(t, asOwner(t), ownerId, NEW_PASSWORD, false)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SELF_RESET_NOT_ALLOWED"));
  }

  @Test
  void sahipOlmayanYoneticiSahibinSifresiniDegistiremezYetkisizReddedilir() throws Exception {
    String t = "upw-e";
    createTenant(t);
    String adminEmail = "admin@" + t + ".test";
    mvc.perform(
            post("/api/v1/identity/roles")
                .with(asOwner(t))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    json.writeValueAsString(
                        Map.of(
                            "code", "USER_ADMIN",
                            "name", "Kullanıcı yöneticisi",
                            "priority", 50,
                            "landingPath", "/dashboard",
                            "permissions", List.of("USER_VIEW", "USER_MANAGE")))))
        .andExpect(status().isCreated());
    createRole(t, "USER_READER", List.of("USER_VIEW"));
    String adminId = invite(t, adminEmail, "USER_ADMIN");
    setUserPassword(t, asOwner(t), adminId, PASSWORD, false).andExpect(status().isNoContent());
    String adminToken = login(t, adminEmail, PASSWORD, null).get("accessToken").asText();
    String opsEmail = "ops@" + t + ".test";
    String opsId = invite(t, opsEmail, "USER_READER");
    String ownerId = userIdOf(t, ownerEmail(t));

    setUserPassword(t, withToken(t, adminToken), ownerId, NEW_PASSWORD, false)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("OWNER_PASSWORD_OWNER_ONLY"));
    // Sahip olmayan yönetici diğer kullanıcının şifresini tanımlayabilir.
    setUserPassword(t, withToken(t, adminToken), opsId, PASSWORD, true)
        .andExpect(status().isNoContent());

    String opsToken = login(t, opsEmail, PASSWORD, null).get("accessToken").asText();
    mvc.perform(
            post("/api/v1/auth/password")
                .with(tenant(t))
                .with(bearer(opsToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    json.writeValueAsString(
                        Map.of("currentPassword", PASSWORD, "newPassword", NEW_PASSWORD))))
        .andExpect(status().isNoContent());
    String opsFresh = login(t, opsEmail, NEW_PASSWORD, null).get("accessToken").asText();
    // USER_MANAGE yetkisi olmayan kullanıcı başkasının şifresini tanımlayamaz.
    setUserPassword(t, withToken(t, opsFresh), adminId, NEW_PASSWORD, false)
        .andExpect(status().isForbidden());
    // Parola kuralı geçerli.
    setUserPassword(t, asOwner(t), opsId, "kisa1", false).andExpect(status().isBadRequest());
    setUserPassword(t, asOwner(t), opsId, "sadeceharflerden", false)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("PASSWORD_POLICY"));
  }

  @Test
  void isYerineSinirliYoneticiKapsamDisindakiKullanicininSifresiniTanimlayamaz() throws Exception {
    String t = "upw-f";
    createTenant(t);
    createRole(t, "USER_ADMIN", List.of("USER_VIEW", "USER_MANAGE"));
    String adminEmail = "admin@" + t + ".test";
    String adminId = invite(t, adminEmail, "USER_ADMIN");
    String outsiderId = invite(t, "dis@" + t + ".test", "USER_ADMIN");
    String branch = anyBranch(t);
    Map<String, Object> scope = new HashMap<>();
    scope.put("scope", "LIMITED");
    scope.put("branchIds", List.of(branch));
    scope.put("defaultBranchId", branch);
    mvc.perform(
            put(USERS + adminId + "/branch-scope")
                .with(asOwner(t))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(scope)))
        .andExpect(status().isOk());
    setUserPassword(t, asOwner(t), adminId, PASSWORD, false).andExpect(status().isNoContent());
    String adminToken = login(t, adminEmail, PASSWORD, null).get("accessToken").asText();

    // Tüm iş yerlerini gören (ALL) kullanıcı LIMITED yöneticinin kapsamı dışındadır.
    setUserPassword(t, withToken(t, adminToken), outsiderId, NEW_PASSWORD, false)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("BRANCH_OUT_OF_SCOPE"));
    mvc.perform(get(USERS + outsiderId).with(asOwner(t)))
        .andExpect(jsonPath("$.status").value("INVITED"));
  }

  // Yardımcılar

  private void createRole(String t, String code, List<String> permissions) throws Exception {
    mvc.perform(
            post("/api/v1/identity/roles")
                .with(asOwner(t))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    json.writeValueAsString(
                        Map.of(
                            "code", code,
                            "name", code,
                            "priority", 50,
                            "landingPath", "/dashboard",
                            "permissions", permissions))))
        .andExpect(status().isCreated());
  }

  private org.springframework.test.web.servlet.request.RequestPostProcessor withToken(
      String t, String token) {
    return request -> {
      tenant(t).postProcessRequest(request);
      bearer(token).postProcessRequest(request);
      return request;
    };
  }

  private ResultActions setUserPassword(
      String t,
      org.springframework.test.web.servlet.request.RequestPostProcessor actor,
      String id,
      String password,
      boolean mustChange)
      throws Exception {
    return mvc.perform(
        put(USERS + id + "/password")
            .with(actor)
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                json.writeValueAsString(
                    Map.of("newPassword", password, "mustChangePassword", mustChange))));
  }

  private ResultActions refresh(String t, String refreshToken) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/refresh")
            .with(tenant(t))
            .cookie(new Cookie(AuthController.REFRESH_COOKIE, refreshToken)));
  }

  private ResultActions updateUser(String t, String id, String email, boolean enabled)
      throws Exception {
    JsonNode user = body(mvc.perform(get(USERS + id).with(asOwner(t))));
    List<String> roleIds = new java.util.ArrayList<>();
    for (JsonNode role : user.get("roles")) {
      roleIds.add(role.get("id").asText());
    }
    Map<String, Object> request = new HashMap<>();
    request.put("fullName", user.get("fullName").asText());
    request.put("roleIds", roleIds);
    request.put("enabled", enabled);
    return mvc.perform(
        put(USERS + id)
            .with(asOwner(t))
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(request)));
  }

  private String invite(String t, String email, String roleCode) throws Exception {
    String roleId = null;
    for (JsonNode role : body(mvc.perform(get("/api/v1/identity/roles").with(asOwner(t))))) {
      if (roleCode.equals(role.get("code").asText())) {
        roleId = role.get("id").asText();
      }
    }
    assertThat(roleId).as(roleCode).isNotNull();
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
                                "Kullanıcı",
                                "roleIds",
                                List.of(roleId)))))
            .andExpect(status().isCreated()))
        .get("id")
        .asText();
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

  private long auditCount(String t, String event, String target) {
    String schema = tenants.findByCode(t).orElseThrow().getSchemaName();
    return jdbc.queryForObject(
        "select count(*) from \"%s\".audit_log where event_type = ? and target = ?"
            .formatted(schema),
        Long.class,
        event,
        target);
  }
}
