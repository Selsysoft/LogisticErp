package org.ece.blackrose.common.changelog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * P9-B1: silme yollarının denetim olayı (etap, sefer gideri, sefer dosyası), mesafe satırının
 * pasife alınması ve araç/sürücü/tarife alan düzeyi değişiklik günlüğü (kişisel alanda değer yok,
 * iş yeri kapsamı, izin).
 */
class DeleteAuditAndChangeLogIT extends AbstractIntegrationTest {

  private static final String SHIPMENT = "/api/v1/shipment";
  private static final String FLEET = "/api/v1/fleet";
  private static final String CRM = "/api/v1/crm";
  private static final String VALID_TCKN = "10000000146";
  private static final Instant START =
      Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
  private static final Instant END = START.plus(2, ChronoUnit.DAYS);

  @Autowired JdbcTemplate jdbc;

  @Test
  void everyDeletePathWritesAnAuditEventAndDistanceIsDeactivated() throws Exception {
    String t = "dal-del";
    createTenant(t);
    String branch = branch(t);
    String customer =
        created(
            post(
                t,
                "/api/v1/finance/accounts",
                Map.of("code", "M1", "name", "Müşteri", "type", "CUSTOMER")));
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer);
    body.put("branchId", branch);
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", START.toString());
    body.put("plannedDelivery", END.toString());
    body.put("currency", "TRY");
    body.put("manualNet", "1000");
    body.put("cargo", List.of(Map.of("description", "Kumaş", "quantity", "1", "weightKg", "5000")));
    String shipment =
        body(post(t, SHIPMENT + "/shipments", body).andExpect(status().isCreated()))
            .get("id")
            .asText();

    // Etap: ikinci etap eklenir ve silinir.
    String leg =
        created(
            post(
                t,
                SHIPMENT + "/shipments/" + shipment + "/legs",
                Map.of(
                    "origin",
                    "Ankara",
                    "destination",
                    "Konya",
                    "plannedStart",
                    START.toString(),
                    "plannedEnd",
                    END.toString())));
    send(t, null, MockMvcRequestBuilders.delete(SHIPMENT + "/legs/" + leg))
        .andExpect(status().isNoContent());
    assertThat(audits(t, "SHIPMENT_LEG_DELETED")).isEqualTo(1);

    // Sefer gideri.
    String cost =
        created(
            post(
                t,
                SHIPMENT + "/shipments/" + shipment + "/costs",
                Map.of(
                    "kind",
                    "TOLL",
                    "accountId",
                    customer,
                    "date",
                    LocalDate.now().toString(),
                    "money",
                    Map.of("amount", "100", "currency", "TRY"))));
    send(t, null, MockMvcRequestBuilders.delete(SHIPMENT + "/costs/" + cost))
        .andExpect(status().isNoContent());
    assertThat(audits(t, "SHIPMENT_COST_DELETED")).isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "select details from \"%s\".audit_log where event_type = 'SHIPMENT_COST_DELETED'"
                    .formatted(schema(t)),
                String.class))
        .doesNotContain("100");

    // Sefer dosyası.
    String file =
        body(send(
                    t,
                    null,
                    multipart("/api/v1/files")
                        .file(
                            new MockMultipartFile(
                                "file",
                                "teslim.pdf",
                                "application/pdf",
                                "%PDF-1.4 teslim".getBytes(StandardCharsets.UTF_8)))
                        .param("ownerType", "SHIPMENT")
                        .param("ownerId", shipment))
                .andExpect(status().isCreated()))
            .get("id")
            .asText();
    send(t, null, MockMvcRequestBuilders.delete("/api/v1/files/" + file))
        .andExpect(status().isNoContent());
    assertThat(audits(t, "FILE_DELETED")).isEqualTo(1);

    // Mesafe satırı: silinmez, pasife alınır; aynı güzergâh yeniden eklenebilir.
    Map<String, Object> distance =
        Map.of("origin", "Bursa", "destination", "İzmir", "distanceKm", "330", "minutes", 240);
    String route = created(post(t, "/api/v1/integration/distances", distance));
    send(t, null, MockMvcRequestBuilders.delete("/api/v1/integration/distances/" + route))
        .andExpect(status().isNoContent());
    assertThat(
            jdbc.queryForObject(
                "select deleted from \"%s\".route_distance where id = ?::uuid".formatted(schema(t)),
                Boolean.class,
                route))
        .isTrue();
    assertThat(audits(t, "ROUTE_DISTANCE_DEACTIVATED")).isEqualTo(1);
    assertThat(body(send(t, null, get("/api/v1/integration/distances")))).isEmpty();
    post(t, "/api/v1/integration/distances", distance).andExpect(status().isCreated());
    // Olmayan satırı silmek sessizce geçer, olay yazmaz.
    send(
            t,
            null,
            MockMvcRequestBuilders.delete(
                "/api/v1/integration/distances/00000000-0000-0000-0000-000000000001"))
        .andExpect(status().isNoContent());
    assertThat(audits(t, "ROUTE_DISTANCE_DEACTIVATED")).isEqualTo(1);
  }

  @Test
  void vehicleAndDriverChangeLogHasFieldValuesButNoPersonalValues() throws Exception {
    String t = "dal-flt";
    createTenant(t);
    String branch = branch(t);

    Map<String, Object> vehicle = new HashMap<>();
    vehicle.put("plate", "34 ABC 123");
    vehicle.put("kind", "TRUCK");
    vehicle.put("ownership", "OWNED");
    vehicle.put("status", "ACTIVE");
    vehicle.put("branchId", branch);
    vehicle.put("brand", "Volvo");
    String vehicleId = created(post(t, FLEET + "/vehicles", vehicle));
    assertThat(body(send(t, null, get(FLEET + "/vehicles/" + vehicleId + "/change-log"))))
        .isEmpty();
    vehicle.put("brand", "Scania");
    put(t, null, FLEET + "/vehicles/" + vehicleId, vehicle).andExpect(status().isOk());
    // Değişmeyen kayıt yeni satır yazmaz.
    put(t, null, FLEET + "/vehicles/" + vehicleId, vehicle).andExpect(status().isOk());
    JsonNode vlog = body(send(t, null, get(FLEET + "/vehicles/" + vehicleId + "/change-log")));
    assertThat(vlog).hasSize(1);
    assertThat(vlog.get(0).get("field").asText()).isEqualTo("brand");
    assertThat(vlog.get(0).get("oldValue").asText()).isEqualTo("Volvo");
    assertThat(vlog.get(0).get("newValue").asText()).isEqualTo("Scania");
    assertThat(vlog.get(0).get("valueHidden").asBoolean()).isFalse();
    assertThat(vlog.get(0).get("createdBy").asText()).isNotBlank();
    assertThat(vlog.get(0).get("createdAt").asText()).isNotBlank();

    String driverId =
        created(
            post(
                t,
                FLEET + "/drivers",
                Map.of(
                    "code", "S1", "fullName", "Ali Veli", "status", "ACTIVE", "branchId", branch)));
    Map<String, Object> update = new HashMap<>();
    update.put("fullName", "Ali Veli Yılmaz");
    update.put("phone", "05321112233");
    update.put("status", "ACTIVE");
    update.put("branchId", branch);
    update.put("nationalId", VALID_TCKN);
    update.put("address", "Gizli Mah. 5 Kadıköy");
    put(t, null, FLEET + "/drivers/" + driverId, update).andExpect(status().isOk());
    JsonNode dlog = body(send(t, null, get(FLEET + "/drivers/" + driverId + "/change-log")));
    Map<String, JsonNode> byField = new HashMap<>();
    dlog.forEach(row -> byField.put(row.get("field").asText(), row));
    assertThat(byField).containsKeys("fullName", "phone", "nationalId", "address");
    assertThat(byField.get("fullName").get("oldValue").asText()).isEqualTo("Ali Veli");
    assertThat(byField.get("fullName").get("newValue").asText()).isEqualTo("Ali Veli Yılmaz");
    for (String personal : List.of("phone", "nationalId", "address")) {
      JsonNode row = byField.get(personal);
      assertThat(row.get("valueHidden").asBoolean()).isTrue();
      assertThat(row.get("oldValue").isNull()).isTrue();
      assertThat(row.get("newValue").isNull()).isTrue();
    }
    String raw = dlog.toString();
    assertThat(raw).doesNotContain(VALID_TCKN, "05321112233", "Gizli Mah");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from \"%s\".entity_change_log where old_value like ? or new_value like ? or old_value like ? or new_value like ?"
                    .formatted(schema(t)),
                Long.class,
                "%" + VALID_TCKN + "%",
                "%" + VALID_TCKN + "%",
                "%05321112233%",
                "%Gizli%"))
        .isZero();
    // Kimliği aynı bırakan güncelleme "değişti" satırı üretmez.
    put(t, null, FLEET + "/drivers/" + driverId, update).andExpect(status().isOk());
    assertThat(body(send(t, null, get(FLEET + "/drivers/" + driverId + "/change-log"))))
        .hasSize(dlog.size());
  }

  @Test
  void tariffChangeLogHidesPricesWithoutFinancialPermissionAndRecordsLines() throws Exception {
    String t = "dal-trf";
    createTenant(t);
    Map<String, Object> tariff = new HashMap<>();
    tariff.put("code", "T1");
    tariff.put("name", "Ana tarife");
    tariff.put("currency", "TRY");
    tariff.put("validFrom", LocalDate.now().toString());
    tariff.put("active", true);
    tariff.put("fuelSurchargePercent", "5");
    String id = created(post(t, CRM + "/tariffs", tariff));
    tariff.put("name", "Yeni ad");
    tariff.put("fuelSurchargePercent", "7");
    put(t, null, CRM + "/tariffs/" + id, tariff).andExpect(status().isOk());
    String line =
        created(
            post(
                t,
                CRM + "/tariffs/" + id + "/lines",
                Map.of(
                    "kind",
                    "ROUTE",
                    "origin",
                    "İstanbul",
                    "destination",
                    "Ankara",
                    "unit",
                    "TRIP",
                    "unitPrice",
                    "1000")));
    send(t, null, MockMvcRequestBuilders.delete(CRM + "/tariff-lines/" + line))
        .andExpect(status().isNoContent());

    JsonNode full = body(send(t, null, get(CRM + "/tariffs/" + id + "/change-log")));
    Map<String, List<JsonNode>> rows = new HashMap<>();
    full.forEach(
        row ->
            rows.computeIfAbsent(row.get("field").asText(), k -> new java.util.ArrayList<>())
                .add(row));
    assertThat(rows.get("name").get(0).get("newValue").asText()).isEqualTo("Yeni ad");
    assertThat(rows.get("fuelSurchargePercent").get(0).get("oldValue").asText()).isEqualTo("5");
    assertThat(rows.get("fuelSurchargePercent").get(0).get("newValue").asText()).isEqualTo("7");
    assertThat(rows.get("line")).hasSize(2);
    assertThat(rows.get("line").get(0).get("oldValue").isNull()).isTrue();
    assertThat(rows.get("line").get(1).get("newValue").isNull()).isTrue();

    // Mali izni olmayan okuyucuda ücret değerleri gizli, ad değeri açık.
    String viewer = crmViewer(t, "TARIFF_VIEWER", List.of("CRM_VIEW"));
    JsonNode masked = body(send(t, viewer, get(CRM + "/tariffs/" + id + "/change-log")));
    for (JsonNode row : masked) {
      if ("fuelSurchargePercent".equals(row.get("field").asText())) {
        assertThat(row.get("valueHidden").asBoolean()).isTrue();
        assertThat(row.get("newValue").isNull()).isTrue();
      }
      if ("name".equals(row.get("field").asText())) {
        assertThat(row.get("newValue").asText()).isEqualTo("Yeni ad");
      }
    }
    // İzinsiz kullanıcı 403, olmayan tarife 404.
    String none = crmViewer(t, "NO_CRM", List.of("BRANCH_VIEW"));
    send(t, none, get(CRM + "/tariffs/" + id + "/change-log")).andExpect(status().isForbidden());
    send(t, null, get(CRM + "/tariffs/00000000-0000-0000-0000-000000000001/change-log"))
        .andExpect(status().isNotFound());
  }

  @Test
  void changeLogRespectsPermissionAndBranchScope() throws Exception {
    String t = "dal-scp";
    createTenant(t);
    String own = branch(t);
    String other = branch(t);
    Map<String, Object> vehicle = new HashMap<>();
    vehicle.put("plate", "06 XYZ 999");
    vehicle.put("kind", "TRUCK");
    vehicle.put("ownership", "OWNED");
    vehicle.put("status", "ACTIVE");
    vehicle.put("branchId", other);
    String foreignVehicle = created(post(t, FLEET + "/vehicles", vehicle));
    String foreignDriver =
        created(
            post(
                t,
                FLEET + "/drivers",
                Map.of(
                    "code",
                    "D9",
                    "fullName",
                    "Başka Şube",
                    "status",
                    "ACTIVE",
                    "branchId",
                    other)));
    vehicle.put("plate", "34 ABC 001");
    vehicle.put("branchId", own);
    String ownVehicle = created(post(t, FLEET + "/vehicles", vehicle));

    String limited = limitedUser(t, own, "FLT_LIMITED", List.of("FLEET_VIEW", "BRANCH_VIEW"));
    send(t, limited, get(FLEET + "/vehicles/" + ownVehicle + "/change-log"))
        .andExpect(status().isOk());
    send(t, limited, get(FLEET + "/vehicles/" + foreignVehicle + "/change-log"))
        .andExpect(status().isForbidden());
    send(t, limited, get(FLEET + "/drivers/" + foreignDriver + "/change-log"))
        .andExpect(status().isForbidden());

    String noFleet = limitedUser(t, own, "NO_FLEET", List.of("BRANCH_VIEW"));
    send(t, noFleet, get(FLEET + "/vehicles/" + ownVehicle + "/change-log"))
        .andExpect(status().isForbidden());
    send(t, noFleet, get(FLEET + "/drivers/" + foreignDriver + "/change-log"))
        .andExpect(status().isForbidden());
  }

  // --- yardımcılar

  private long audits(String t, String event) {
    Long count =
        jdbc.queryForObject(
            "select count(*) from \"%s\".audit_log where event_type = ?".formatted(schema(t)),
            Long.class,
            event);
    return count == null ? 0 : count;
  }

  private static String schema(String t) {
    return "tenant_" + t.replace('-', '_');
  }

  private String branch(String t) throws Exception {
    return created(
        post(
            t,
            "/api/v1/organization/branches",
            Map.of("code", "S" + System.nanoTime(), "name", "Şube")));
  }

  private String crmViewer(String t, String roleCode, List<String> permissions) throws Exception {
    String role =
        created(
            post(
                t,
                "/api/v1/identity/roles",
                Map.of(
                    "code",
                    roleCode,
                    "name",
                    roleCode,
                    "priority",
                    5,
                    "landingPath",
                    "/operations",
                    "permissions",
                    permissions)));
    String email = roleCode.toLowerCase() + "@" + t + ".test";
    post(
            t,
            "/api/v1/identity/users",
            Map.of("email", email, "fullName", roleCode, "roleIds", List.of(role)))
        .andExpect(status().isCreated());
    return acceptInviteAndLogin(t, email);
  }

  private String limitedUser(String t, String branchId, String roleCode, List<String> permissions)
      throws Exception {
    String token = crmViewer(t, roleCode, permissions);
    String email = roleCode.toLowerCase() + "@" + t + ".test";
    String userId = null;
    for (JsonNode user :
        body(send(t, null, get("/api/v1/identity/users").param("size", "100"))).get("content")) {
      if (email.equals(user.get("email").asText())) {
        userId = user.get("id").asText();
      }
    }
    Map<String, Object> scope = new HashMap<>();
    scope.put("scope", "LIMITED");
    scope.put("branchIds", List.of(branchId));
    scope.put("defaultBranchId", branchId);
    send(
            t,
            null,
            json(
                MockMvcRequestBuilders.put("/api/v1/identity/users/" + userId + "/branch-scope"),
                scope))
        .andExpect(status().isOk());
    return token;
  }

  private ResultActions put(String t, String token, String path, Object body) throws Exception {
    return send(t, token, json(MockMvcRequestBuilders.put(path), body));
  }

  private ResultActions post(String t, String path, Object body) throws Exception {
    return send(t, null, json(MockMvcRequestBuilders.post(path), body));
  }

  private String created(ResultActions actions) throws Exception {
    return body(actions.andExpect(status().isCreated())).get("id").asText();
  }

  private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body)
      throws Exception {
    return request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
  }

  /** {@code token} null ise patron. */
  private ResultActions send(String t, String token, MockHttpServletRequestBuilder request)
      throws Exception {
    return mvc.perform(request.with(token == null ? asOwner(t) : bearer(token)).with(tenant(t)));
  }
}
