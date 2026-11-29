package org.ece.blackrose.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/**
 * P9-B6: kullanıcı kodu ve cep telefonu (tenant V83), kiracı türü DEMO/TRIAL/REAL (admin V12) ve
 * {@code /auth/me} yanıtında türün görünmesi.
 */
class UserFieldsTenantTypeIT extends AbstractIntegrationTest {

  private static final String USERS = "/api/v1/identity/users";
  private static final String ADMIN = "/api/v1/admin";

  @Test
  void kullaniciKoduVeCepTelefonuKaydedilirTekilKodCakismada409Verir() throws Exception {
    String t = "uf-a";
    createTenant(t);
    String role = ownerRole(t);

    JsonNode created =
        body(
            invite(t, "a@" + t + ".test", role, "kd-01", "0532 111 22 33")
                .andExpect(status().isCreated()));
    assertThat(created.get("userCode").asText()).isEqualTo("KD-01");
    assertThat(created.get("mobilePhone").asText()).isEqualTo("0532 111 22 33");

    // Büyük/küçük harf farkı aynı kod sayılır.
    invite(t, "b@" + t + ".test", role, "Kd-01", null)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("USER_CODE_TAKEN"));
    // Kodsuz kullanıcılar çakışmaz.
    invite(t, "c@" + t + ".test", role, null, null).andExpect(status().isCreated());
    invite(t, "d@" + t + ".test", role, "", null).andExpect(status().isCreated());
    // Geçersiz karakter 400.
    invite(t, "e@" + t + ".test", role, "kod bosluklu", null).andExpect(status().isBadRequest());

    // USER_MANAGE olmayan kullanıcı kod/telefonla kullanıcı ekleyemez.
    String viewer = role(t, "GORUNTULEYEN", List.of("USER_VIEW"));
    mvc.perform(
            post(USERS)
                .with(bearer(viewerToken(t, viewer)))
                .with(tenant(t))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    json.writeValueAsString(
                        Map.of(
                            "email",
                            "x@" + t + ".test",
                            "fullName",
                            "X",
                            "roleIds",
                            List.of(role),
                            "userCode",
                            "ZZ-9"))))
        .andExpect(status().isForbidden());

    String id = created.get("id").asText();
    Map<String, Object> update = new HashMap<>();
    update.put("fullName", "Ali");
    update.put("roleIds", List.of(role));
    update.put("enabled", true);
    // Alan gönderilmezse kayıtlı değer korunur.
    JsonNode kept =
        body(
            mvc.perform(
                    put(USERS + "/" + id)
                        .with(asOwner(t))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(update)))
                .andExpect(status().isOk()));
    assertThat(kept.get("userCode").asText()).isEqualTo("KD-01");
    assertThat(kept.get("mobilePhone").asText()).isEqualTo("0532 111 22 33");
    // Boş metin siler, yeni değer değiştirir.
    update.put("userCode", "");
    update.put("mobilePhone", "0555 000 00 00");
    JsonNode changed =
        body(
            mvc.perform(
                    put(USERS + "/" + id)
                        .with(asOwner(t))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(update)))
                .andExpect(status().isOk()));
    assertThat(changed.path("userCode").isNull() || changed.path("userCode").isMissingNode())
        .isTrue();
    assertThat(changed.get("mobilePhone").asText()).isEqualTo("0555 000 00 00");
    // Serbest kalan kod başkasına verilebilir; kendi koduna güncelleme çakışmaz.
    invite(t, "f@" + t + ".test", role, "KD-01", null).andExpect(status().isCreated());
    update.put("userCode", "KD-02");
    mvc.perform(
            put(USERS + "/" + id)
                .with(asOwner(t))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(update)))
        .andExpect(status().isOk());
    update.put("userCode", "KD-01");
    mvc.perform(
            put(USERS + "/" + id)
                .with(asOwner(t))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(update)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("USER_CODE_TAKEN"));
  }

  @Test
  void kiraciTuruKaydedilirListedeVeMedeGorunurYetkisizKullanici403Alir() throws Exception {
    String t = "uf-b";
    createTenant(t);
    UUID id = tenantId(t);
    // Yeni kiracı deneme türünde başlar.
    assertThat(overview(t).get("tenantType").asText()).isEqualTo("TRIAL");
    assertThat(me(t).get("tenantType").asText()).isEqualTo("TRIAL");

    setType(id, "REAL")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tenantType").value("REAL"));
    assertThat(overview(t).get("tenantType").asText()).isEqualTo("REAL");
    assertThat(me(t).get("tenantType").asText()).isEqualTo("REAL");
    setType(id, "DEMO").andExpect(status().isOk());
    assertThat(me(t).get("tenantType").asText()).isEqualTo("DEMO");

    setType(id, "BILINMEZ").andExpect(status().isBadRequest());
    setType(UUID.randomUUID(), "REAL").andExpect(status().isNotFound());
    // Kiracı kullanıcısı ve kimliksiz istek konsol ucuna ulaşamaz.
    mvc.perform(
            put(ADMIN + "/tenants/" + id + "/type")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tenantType\":\"REAL\"}"))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            put(ADMIN + "/tenants/" + id + "/type")
                .with(asOwner(t))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tenantType\":\"REAL\"}"))
        .andExpect(status().isUnauthorized());
    assertThat(me(t).get("tenantType").asText()).isEqualTo("DEMO");
  }

  private String role(String t, String code, List<String> permissions) throws Exception {
    return body(mvc.perform(
                post("/api/v1/identity/roles")
                    .with(asOwner(t))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        json.writeValueAsString(
                            Map.of(
                                "code", code,
                                "name", code,
                                "priority", 5,
                                "landingPath", "/dashboard",
                                "permissions", permissions))))
            .andExpect(status().isCreated()))
        .get("id")
        .asText();
  }

  private String viewerToken(String t, String roleId) throws Exception {
    String email = "viewer@" + t + ".test";
    invite(t, email, roleId, null, null).andExpect(status().isCreated());
    return acceptInviteAndLogin(t, email);
  }

  private ResultActions setType(UUID id, String type) throws Exception {
    return mvc.perform(
        put(ADMIN + "/tenants/" + id + "/type")
            .with(bearer(saasToken()))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"tenantType\":\"" + type + "\"}"));
  }

  private JsonNode me(String t) throws Exception {
    return body(mvc.perform(get("/api/v1/auth/me").with(asOwner(t))).andExpect(status().isOk()));
  }

  private JsonNode overview(String code) throws Exception {
    for (JsonNode row :
        body(
            mvc.perform(get(ADMIN + "/tenants").with(bearer(saasToken())))
                .andExpect(status().isOk()))) {
      if (code.equals(row.get("code").asText())) {
        return row;
      }
    }
    throw new AssertionError(code);
  }

  private UUID tenantId(String code) throws Exception {
    return UUID.fromString(overview(code).get("id").asText());
  }

  private String ownerRole(String t) throws Exception {
    for (JsonNode role : body(mvc.perform(get("/api/v1/identity/roles").with(asOwner(t))))) {
      if ("PATRON".equals(role.get("code").asText())) {
        return role.get("id").asText();
      }
    }
    throw new AssertionError("OWNER rolü yok");
  }

  private ResultActions invite(String t, String email, String role, String code, String phone)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("email", email);
    body.put("fullName", "Kullanıcı");
    body.put("roleIds", List.of(role));
    if (code != null) {
      body.put("userCode", code);
    }
    if (phone != null) {
      body.put("mobilePhone", phone);
    }
    return mvc.perform(
        post(USERS)
            .with(asOwner(t))
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(body)));
  }
}
