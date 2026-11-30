package org.ece.blackrose.saas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** P12-B2 (14.1): plan fiyatı, sürücü hesabı sınırı ve elle son ödeme kaydı. */
class DriverSeatAndPaymentIT extends AbstractIntegrationTest {

  private static final String ADMIN = "/api/v1/admin";

  @Autowired JdbcTemplate jdbc;

  @Test
  void planKaydiFiyatVeSurucuSiniriniSaklar() throws Exception {
    Map<String, Object> body = planBody("SEAT-FIYAT", 2);
    body.put("monthlyPrice", "1250.50");
    JsonNode created = body(admin(post(ADMIN + "/plans"), body).andExpect(status().isCreated()));
    assertThat(created.get("monthlyPrice").decimalValue()).isEqualByComparingTo("1250.50");
    assertThat(created.get("maxDriverSeats").asInt()).isEqualTo(2);

    body.put("maxDriverSeats", 7);
    body.put("monthlyPrice", "1500");
    admin(put(ADMIN + "/plans/" + created.get("id").asText()), body)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.maxDriverSeats").value(7))
        .andExpect(jsonPath("$.monthlyPrice").value(1500));

    body.put("maxDriverSeats", 0);
    admin(put(ADMIN + "/plans/" + created.get("id").asText()), body)
        .andExpect(status().isBadRequest());
  }

  @Test
  void surucuHesabiSiniriAsilirsa409VeAracSinirindenBagimsizdir() throws Exception {
    String t = "seat-a";
    createTenant(t);
    UUID id = tenantId(t);
    String plan = body(admin(post(ADMIN + "/plans"), planBody("SEAT-A", 1))).get("id").asText();
    admin(put(ADMIN + "/tenants/" + id + "/plan"), Map.of("planId", plan))
        .andExpect(status().isNoContent());
    String driverRole = roleId(t, "DRIVER");
    String fleetRole = roleId(t, "FLEET_MANAGER");

    // Sürücü olmayan kullanıcı koltuk tüketmez.
    invite(t, "ops@" + t + ".test", fleetRole).andExpect(status().isCreated());
    invite(t, "s1@" + t + ".test", driverRole).andExpect(status().isCreated());
    invite(t, "s2@" + t + ".test", driverRole)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PLAN_DRIVER_LIMIT"));

    JsonNode row = limit(overview(t).get("limits"), "DRIVER_SEATS");
    assertThat(row.get("used").asInt()).isEqualTo(1);
    assertThat(row.get("limit").asInt()).isEqualTo(1);
    assertThat(row.get("reached").asBoolean()).isTrue();

    // Kiracıya özel sınır planı ezer.
    admin(put(ADMIN + "/tenants/" + id + "/limits"), Map.of("maxDriverSeats", 2))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.maxDriverSeats").value(2));
    invite(t, "s2@" + t + ".test", driverRole).andExpect(status().isCreated());

    // Sürücü olmayan hesaba sürücü rolü eklemek de sınıra takılır.
    JsonNode ops = userByEmail(t, "ops@" + t + ".test");
    owner(
            t,
            put("/api/v1/identity/users/" + ops.get("id").asText()),
            Map.of("fullName", "Ops", "roleIds", List.of(fleetRole, driverRole), "enabled", true))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PLAN_DRIVER_LIMIT"));
  }

  @Test
  void roleSurucuIzniEklemekSinirAsilirsa409() throws Exception {
    String t = "seat-r";
    createTenant(t);
    UUID id = tenantId(t);
    String plan = body(admin(post(ADMIN + "/plans"), planBody("SEAT-R", 2))).get("id").asText();
    admin(put(ADMIN + "/tenants/" + id + "/plan"), Map.of("planId", plan))
        .andExpect(status().isNoContent());
    String driverRole = roleId(t, "DRIVER");
    Map<String, Object> role = new HashMap<>();
    role.put("code", "SAHA");
    role.put("name", "Saha");
    role.put("priority", 10);
    role.put("landingPath", "/fleet");
    role.put("permissions", List.of("FLEET_VIEW"));
    String saha =
        body(owner(t, post("/api/v1/identity/roles"), role).andExpect(status().isCreated()))
            .get("id")
            .asText();
    // s1 zaten sürücü (ikinci rolü saha); a1 ve a2 yalnız saha: ekleme 2 yeni koltuk ister.
    invite(t, "s1@" + t + ".test", driverRole).andExpect(status().isCreated());
    JsonNode s1 = userByEmail(t, "s1@" + t + ".test");
    owner(
            t,
            put("/api/v1/identity/users/" + s1.get("id").asText()),
            Map.of("fullName", "S1", "roleIds", List.of(driverRole, saha), "enabled", true))
        .andExpect(status().isOk());
    invite(t, "a1@" + t + ".test", saha).andExpect(status().isCreated());
    invite(t, "a2@" + t + ".test", saha).andExpect(status().isCreated());

    role.put("permissions", List.of("FLEET_VIEW", "DRIVER_APP"));
    owner(t, put("/api/v1/identity/roles/" + saha), role)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PLAN_DRIVER_LIMIT"));
    assertThat(limit(overview(t).get("limits"), "DRIVER_SEATS").get("used").asInt()).isEqualTo(1);

    // Sınır 3 olunca (1 + 2 yeni) ekleme geçer; zaten sürücü olan s1 iki kez sayılmaz.
    admin(put(ADMIN + "/tenants/" + id + "/limits"), Map.of("maxDriverSeats", 3))
        .andExpect(status().isOk());
    owner(t, put("/api/v1/identity/roles/" + saha), role).andExpect(status().isOk());
    assertThat(limit(overview(t).get("limits"), "DRIVER_SEATS").get("used").asInt()).isEqualTo(3);
  }

  @Test
  void esZamanliDavetlerSurucuSiniriniAsmaz() throws Exception {
    String t = "seat-c";
    createTenant(t);
    UUID id = tenantId(t);
    String plan = body(admin(post(ADMIN + "/plans"), planBody("SEAT-C", 1))).get("id").asText();
    admin(put(ADMIN + "/tenants/" + id + "/plan"), Map.of("planId", plan))
        .andExpect(status().isNoContent());
    String driverRole = roleId(t, "DRIVER");
    int parallel = 4;
    ExecutorService pool = Executors.newFixedThreadPool(parallel);
    CountDownLatch start = new CountDownLatch(1);
    try {
      List<Future<Integer>> results = new ArrayList<>();
      for (int i = 0; i < parallel; i++) {
        String email = "p" + i + "@" + t + ".test";
        results.add(
            pool.submit(
                () -> {
                  start.await();
                  return invite(t, email, driverRole).andReturn().getResponse().getStatus();
                }));
      }
      start.countDown();
      List<Integer> statuses = new ArrayList<>();
      for (Future<Integer> result : results) {
        statuses.add(result.get(60, TimeUnit.SECONDS));
      }
      assertThat(statuses).containsOnlyOnce(201);
      assertThat(statuses.stream().filter(s -> s == 409).count()).isEqualTo(parallel - 1L);
    } finally {
      pool.shutdownNow();
    }
    assertThat(limit(overview(t).get("limits"), "DRIVER_SEATS").get("used").asInt()).isEqualTo(1);
  }

  @Test
  void sinirsizPlandaSurucuSayisiSinirlanmaz() throws Exception {
    String t = "seat-b";
    createTenant(t);
    String driverRole = roleId(t, "DRIVER");
    for (int i = 0; i < 3; i++) {
      invite(t, "d" + i + "@" + t + ".test", driverRole).andExpect(status().isCreated());
    }
    assertThat(limit(overview(t).get("limits"), "DRIVER_SEATS").get("used").asInt()).isEqualTo(3);
  }

  @Test
  void sonOdemeEklenirListelenirVeDenetimeYazilir() throws Exception {
    String t = "pay-a";
    createTenant(t);
    UUID id = tenantId(t);

    admin(get(ADMIN + "/tenants/" + id + "/payments"), null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(0));

    Map<String, Object> first = payment("2026-11-01", "1500.00", "Havale");
    admin(post(ADMIN + "/tenants/" + id + "/payments"), first)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.amount").value(1500))
        .andExpect(jsonPath("$.note").value("Havale"));
    admin(post(ADMIN + "/tenants/" + id + "/payments"), payment("2026-11-20", "800", null))
        .andExpect(status().isCreated());

    JsonNode list = body(admin(get(ADMIN + "/tenants/" + id + "/payments"), null));
    assertThat(list).hasSize(2);
    assertThat(list.get(0).get("paidOn").asText()).isEqualTo("2026-11-20");
    assertThat(list.get(1).get("paidOn").asText()).isEqualTo("2026-11-01");

    assertThat(
            jdbc.queryForObject(
                "select count(*) from admin.audit_log where event_type = 'TENANT_PAYMENT_RECORDED'"
                    + " and target = ?",
                Long.class,
                t))
        .isEqualTo(2);

    admin(post(ADMIN + "/tenants/" + id + "/payments"), payment("2026-11-01", "0", null))
        .andExpect(status().isBadRequest());
    admin(post(ADMIN + "/tenants/" + id + "/payments"), payment(null, "10", null))
        .andExpect(status().isBadRequest());
    admin(post(ADMIN + "/tenants/" + UUID.randomUUID() + "/payments"), first)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("TENANT_NOT_FOUND"));
    admin(get(ADMIN + "/tenants/" + UUID.randomUUID() + "/payments"), null)
        .andExpect(status().isNotFound());
  }

  @Test
  void platformYoneticisiDisindakiErisimReddedilir() throws Exception {
    String t = "pay-b";
    createTenant(t);
    UUID id = tenantId(t);
    // Firma kullanıcısının token'ı konsolda geçersizdir (mevcut sözleşme: 401, SaasIT).
    mvc.perform(
            post(ADMIN + "/tenants/" + id + "/payments")
                .with(asOwner(t))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(payment("2026-11-01", "10", null))))
        .andExpect(status().isUnauthorized());
    mvc.perform(get(ADMIN + "/tenants/" + id + "/payments").with(asOwner(t)))
        .andExpect(status().isUnauthorized());
    mvc.perform(get(ADMIN + "/tenants/" + id + "/payments")).andExpect(status().isUnauthorized());
  }

  // Yardımcılar

  private static Map<String, Object> payment(String paidOn, String amount, String note) {
    Map<String, Object> body = new HashMap<>();
    body.put("paidOn", paidOn);
    body.put("amount", amount);
    body.put("currency", "TRY");
    body.put("note", note);
    return body;
  }

  private static Map<String, Object> planBody(String code, Integer seats) {
    Map<String, Object> body = new HashMap<>();
    body.put("code", code);
    body.put("name", code);
    body.put("monthlyPrice", "0");
    body.put("currency", "TRY");
    body.put("maxDriverSeats", seats);
    body.put("active", true);
    return body;
  }

  private ResultActions admin(MockHttpServletRequestBuilder request, Object body) throws Exception {
    request.with(bearer(saasToken()));
    if (body != null) {
      request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }
    return mvc.perform(request);
  }

  private ResultActions owner(String t, MockHttpServletRequestBuilder request, Object body)
      throws Exception {
    request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    return mvc.perform(request.with(asOwner(t)));
  }

  private ResultActions invite(String t, String email, String roleId) throws Exception {
    return owner(
        t,
        post("/api/v1/identity/users"),
        Map.of("email", email, "fullName", "Kullanıcı", "roleIds", List.of(roleId)));
  }

  private String roleId(String t, String code) throws Exception {
    for (JsonNode role : body(mvc.perform(get("/api/v1/identity/roles").with(asOwner(t))))) {
      if (code.equals(role.get("code").asText())) {
        return role.get("id").asText();
      }
    }
    throw new IllegalStateException("rol yok: " + code);
  }

  private JsonNode userByEmail(String t, String email) throws Exception {
    JsonNode page =
        body(
            mvc.perform(get("/api/v1/identity/users").param("size", "100").with(asOwner(t)))
                .andExpect(status().isOk()));
    for (JsonNode user : page.get("content")) {
      if (email.equals(user.get("email").asText())) {
        return user;
      }
    }
    throw new IllegalStateException("kullanıcı yok: " + email);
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
