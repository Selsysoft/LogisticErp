package org.ece.blackrose.saas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** DA 3.15 (ilk yarı): kiracıya özel sınır planı ezer; boş değer plana döner. */
class TenantLimitOverrideIT extends AbstractIntegrationTest {

  private static final String ADMIN = "/api/v1/admin";

  @Autowired JdbcTemplate jdbc;

  @Test
  void kiraciSiniriPlaniEzerKullanimAltinaInerseYalnizYeniKaydiEngellerKaldirilincaPlanaDoner()
      throws Exception {
    String t = "tlim-a";
    createTenant(t);
    UUID id = tenantId(t);
    String plan = plan("TLIM-KUCUK", 1);
    admin(put(ADMIN + "/tenants/" + id + "/plan"), Map.of("planId", plan))
        .andExpect(status().isNoContent());
    vehicle(t, "34TL01").andExpect(status().isCreated());
    vehicle(t, "34TL02").andExpect(status().isConflict());

    admin(put(ADMIN + "/tenants/" + id + "/limits"), limits(2))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.maxVehicles").value(2))
        .andExpect(jsonPath("$.maxUsers").doesNotExist());
    admin(get(ADMIN + "/tenants/" + id + "/limits"), null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.maxVehicles").value(2));
    vehicle(t, "34TL02").andExpect(status().isCreated());
    vehicle(t, "34TL03")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PLAN_LIMIT_EXCEEDED"));

    JsonNode row = limit(overview(t).get("limits"), "VEHICLES");
    assertThat(row.get("limit").asInt()).isEqualTo(2);
    assertThat(row.get("planLimit").asInt()).isEqualTo(1);
    assertThat(row.get("tenantLimit").asInt()).isEqualTo(2);
    JsonNode mine =
        body(mvc.perform(get("/api/v1/subscription").with(asOwner(t))).andExpect(status().isOk()));
    assertThat(limit(mine.get("limits"), "VEHICLES").get("limit").asInt()).isEqualTo(2);

    // Kullanımın altına inen sınır kabul edilir; mevcut kayıtlar kalır, yeni kayıt engellenir.
    admin(put(ADMIN + "/tenants/" + id + "/limits"), limits(1)).andExpect(status().isOk());
    row = limit(overview(t).get("limits"), "VEHICLES");
    assertThat(row.get("used").asInt()).isEqualTo(2);
    assertThat(row.get("reached").asBoolean()).isTrue();
    vehicle(t, "34TL03").andExpect(status().isConflict());

    // Boş değer plana döner.
    admin(put(ADMIN + "/tenants/" + id + "/limits"), limits(null))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.maxVehicles").doesNotExist());
    row = limit(overview(t).get("limits"), "VEHICLES");
    assertThat(row.get("limit").asInt()).isEqualTo(1);
    assertThat(row.get("tenantLimit").isNull()).isTrue();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from admin.audit_log where event_type = 'TENANT_LIMITS_CHANGED'"
                    + " and target = ?",
                Long.class,
                t))
        .isEqualTo(3);
  }

  @Test
  void plansizKiracidaDaKiraciSiniriGecerli() throws Exception {
    String t = "tlim-b";
    createTenant(t);
    UUID id = tenantId(t);
    jdbc.update("delete from admin.subscription where tenant_id = ?", id);

    admin(put(ADMIN + "/tenants/" + id + "/limits"), limits(1)).andExpect(status().isOk());
    vehicle(t, "34TP01").andExpect(status().isCreated());
    vehicle(t, "34TP02")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PLAN_LIMIT_EXCEEDED"));
    JsonNode row = limit(overview(t).get("limits"), "VEHICLES");
    assertThat(row.get("limit").asInt()).isEqualTo(1);
    assertThat(row.get("planLimit").isNull()).isTrue();

    admin(put(ADMIN + "/tenants/" + id + "/limits"), limits(null)).andExpect(status().isOk());
    vehicle(t, "34TP02").andExpect(status().isCreated());
  }

  @Test
  void yetkisizVeGecersizIstekReddedilir() throws Exception {
    String t = "tlim-c";
    createTenant(t);
    UUID id = tenantId(t);
    // Firma kullanıcısının token'ı konsolda geçersizdir (mevcut sözleşme: 401, SaasIT).

    mvc.perform(
            put(ADMIN + "/tenants/" + id + "/limits")
                .with(asOwner(t))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(limits(5))))
        .andExpect(status().isUnauthorized());
    mvc.perform(get(ADMIN + "/tenants/" + id + "/limits").with(asOwner(t)))
        .andExpect(status().isUnauthorized());
    admin(put(ADMIN + "/tenants/" + id + "/limits"), limits(0)).andExpect(status().isBadRequest());
    admin(put(ADMIN + "/tenants/" + UUID.randomUUID() + "/limits"), limits(5))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("TENANT_NOT_FOUND"));
  }

  // Yardımcılar

  private static Map<String, Object> limits(Integer vehicles) {
    Map<String, Object> body = new HashMap<>();
    body.put("maxVehicles", vehicles);
    return body;
  }

  private ResultActions admin(MockHttpServletRequestBuilder request, Object body) throws Exception {
    request.with(bearer(saasToken()));
    if (body != null) {
      request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }
    return mvc.perform(request);
  }

  private String plan(String code, int vehicles) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("code", code);
    body.put("name", code);
    body.put("monthlyPrice", "0");
    body.put("currency", "TRY");
    body.put("maxVehicles", vehicles);
    body.put("active", true);
    return body(admin(post(ADMIN + "/plans"), body).andExpect(status().isCreated()))
        .get("id")
        .asText();
  }

  private ResultActions vehicle(String code, String plate) throws Exception {
    return mvc.perform(
        post("/api/v1/fleet/vehicles")
            .with(asOwner(code))
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                json.writeValueAsString(
                    Map.of(
                        "plate",
                        plate,
                        "kind",
                        "TRUCK",
                        "ownership",
                        "OWNED",
                        "status",
                        "ACTIVE"))));
  }

  private JsonNode overview(String code) throws Exception {
    for (JsonNode row : body(admin(get(ADMIN + "/tenants"), null).andExpect(status().isOk()))) {
      if (code.equals(row.get("code").asText())) {
        return row;
      }
    }
    throw new AssertionError(code);
  }

  private UUID tenantId(String code) throws Exception {
    return UUID.fromString(overview(code).get("id").asText());
  }

  private static JsonNode limit(JsonNode limits, String resource) {
    for (JsonNode row : limits) {
      if (resource.equals(row.get("resource").asText())) {
        return row;
      }
    }
    throw new AssertionError(resource);
  }
}
