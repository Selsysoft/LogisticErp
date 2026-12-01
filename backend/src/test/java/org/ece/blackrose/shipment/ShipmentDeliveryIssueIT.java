package org.ece.blackrose.shipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * P3 Paket 16 K6 (DA 1.33): eksik/hasarlı teslim. Teslim kanıtı teslim edilen/eksik miktar, ağırlık
 * ve hasar bilgisini taşır; teslim sorunu türetilir. Negatif miktar ve yükü aşan eksik 422 {@code
 * POD_QUANTITY_INVALID}; sürücü biçimindeki kayıt (hasar alanı yok) ofisin girdiği bilgiyi silmez;
 * teslim edilmiş seferde düzeltilebilir. Sefer listesi {@code deliveryIssue} süzgeci ve adedi,
 * sefer detayı teslim özeti, hasar fotoğrafı dosya türü ve müşteri karnesi sütunları.
 */
class ShipmentDeliveryIssueIT extends AbstractIntegrationTest {

  private static final String API = "/api/v1/shipment";
  private static final LocalDate FAR = tenantToday().plusDays(400);
  private static final Instant DAY1 =
      Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);

  @Autowired JdbcTemplate jdbc;

  @Test
  void podCarriesShortageAndDamageAndDetailShowsDeliverySummary() throws Exception {
    String t = "sdi-pod";
    createTenant(t);
    String customer = account(t, "M1");
    String shipment = inTransit(t, customer, 0);

    JsonNode saved =
        body(
            pod(t, null, shipment, issue("8", "2", "1500.5", true, "  Koli ezik  "))
                .andExpect(status().isOk()));
    assertThat(saved.get("deliveredQuantity").decimalValue()).isEqualByComparingTo("8");
    assertThat(saved.get("missingQuantity").decimalValue()).isEqualByComparingTo("2");
    assertThat(saved.get("deliveredWeightKg").decimalValue()).isEqualByComparingTo("1500.5");
    assertThat(saved.get("damaged").asBoolean()).isTrue();
    assertThat(saved.get("damageNote").asText()).isEqualTo("Koli ezik");
    assertThat(saved.get("deliveryIssue").asText()).isEqualTo("SHORT_AND_DAMAGED");

    JsonNode read =
        body(
            send(t, null, get(API + "/shipments/" + shipment + "/pod")).andExpect(status().isOk()));
    assertThat(read.get("deliveryIssue").asText()).isEqualTo("SHORT_AND_DAMAGED");

    // Sürücü biçimi (hasar alanı yok): ofisin girdiği teslim sorunu bilgisi korunur.
    pod(t, null, shipment, Map.of("recipientName", "Sürücü", "deliveredAt", DAY1.toString()))
        .andExpect(status().isOk());
    JsonNode kept = body(send(t, null, get(API + "/shipments/" + shipment + "/pod")));
    assertThat(kept.get("recipientName").asText()).isEqualTo("Sürücü");
    assertThat(kept.get("missingQuantity").decimalValue()).isEqualByComparingTo("2");
    assertThat(kept.get("damaged").asBoolean()).isTrue();

    moveTo(t, shipment, "DELIVERED");
    JsonNode detail = body(send(t, null, get(API + "/shipments/" + shipment)));
    JsonNode delivery = detail.get("delivery");
    assertThat(delivery.get("issue").asText()).isEqualTo("SHORT_AND_DAMAGED");
    assertThat(delivery.get("loadQuantity").decimalValue()).isEqualByComparingTo("10");
    assertThat(delivery.get("deliveredQuantity").decimalValue()).isEqualByComparingTo("8");
    assertThat(delivery.get("missingQuantity").decimalValue()).isEqualByComparingTo("2");
    assertThat(delivery.get("recipientName").asText()).isEqualTo("Sürücü");
    assertThat(delivery.get("damageNote").asText()).isEqualTo("Koli ezik");

    // Teslim edilmiş seferde düzeltme: hasar kaldırılır, eksik yük miktarına eşit (bilgi).
    JsonNode fixed =
        body(pod(t, null, shipment, issue("0", "10", null, false, " ")).andExpect(status().isOk()));
    assertThat(fixed.get("deliveryIssue").asText()).isEqualTo("SHORT");
    assertThat(fixed.get("damageNote").isNull()).isTrue();
    assertThat(fixed.get("deliveredWeightKg").isNull()).isTrue();
    pod(t, null, shipment, issue(null, "0", null, false, null)).andExpect(status().isOk());
    assertThat(
            body(send(t, null, get(API + "/shipments/" + shipment)))
                .get("delivery")
                .get("issue")
                .asText())
        .isEqualTo("NONE");
  }

  @Test
  void invalidQuantitiesAreRejectedWith422AndDatabaseCheck() throws Exception {
    String t = "sdi-neg";
    createTenant(t);
    String shipment = inTransit(t, account(t, "M1"), 0);

    for (Map<String, Object> body :
        List.of(
            issue("-1", null, null, false, null),
            issue(null, "-0.001", null, false, null),
            issue(null, null, "-5", true, null),
            // Yük miktarı 10: eksik 10,5 yükü aşar.
            issue("0", "10.5", null, false, null))) {
      pod(t, null, shipment, body)
          .andExpect(status().isUnprocessableEntity())
          .andExpect(jsonPath("$.code").value("POD_QUANTITY_INVALID"));
    }
    send(t, null, get(API + "/shipments/" + shipment + "/pod")).andExpect(status().isNoContent());

    pod(t, null, shipment, issue("9", "1", null, false, null)).andExpect(status().isOk());
    String schema = "tenant_" + t.replace('-', '_');
    assertThatThrownBy(
            () ->
                jdbc.update(
                    "update \"%s\".proof_of_delivery set missing_quantity = -1".formatted(schema)))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("proof_of_delivery_quantities_ck");
  }

  @Test
  void podSaveNeedsDispatchPermission() throws Exception {
    String t = "sdi-perm";
    createTenant(t);
    String branch = anyBranch(t);
    String shipment = inTransit(t, account(t, "M1"), 0);
    String viewer = limitedUser(t, branch, List.of("SHIPMENT_VIEW"));
    pod(t, viewer, shipment, issue("1", "1", null, true, null)).andExpect(status().isForbidden());
    send(t, viewer, get(API + "/shipments?deliveryIssue=SHORT")).andExpect(status().isOk());
  }

  @Test
  void damagePhotoIsABuiltInShipmentFileType() throws Exception {
    String t = "sdi-photo";
    createTenant(t);
    String shipment = inTransit(t, account(t, "M1"), 0);
    String typeId = null;
    for (JsonNode type : body(send(t, null, get(API + "/file-types")))) {
      if ("DAMAGE_PHOTO".equals(type.get("code").asText())) {
        assertThat(type.get("builtin").asBoolean()).isTrue();
        assertThat(type.get("name").asText()).isEqualTo("Hasar fotoğrafı");
        typeId = type.get("id").asText();
      }
    }
    assertThat(typeId).isNotNull();
    JsonNode saved =
        body(
            send(
                    t,
                    null,
                    multipart(API + "/shipments/" + shipment + "/files")
                        .file(
                            new MockMultipartFile(
                                "file",
                                "hasar.png",
                                "image/png",
                                "%PDF-1.4 hasar.png".getBytes(StandardCharsets.UTF_8)))
                        .param("documentTypeId", typeId)
                        .param("description", "Ön kapı ezik"))
                .andExpect(status().isCreated()));
    assertThat(saved.get("documentTypeCode").asText()).isEqualTo("DAMAGE_PHOTO");
    assertThat(saved.get("previewable").asBoolean()).isTrue();
  }

  @Test
  void listFiltersAndCountsByDeliveryIssueAndScorecardShowsRate() throws Exception {
    String t = "sdi-list";
    createTenant(t);
    String customer = account(t, "M1");
    String shortTrip = inTransit(t, customer, 0);
    String damagedTrip = inTransit(t, customer, 1);
    String cleanTrip = inTransit(t, customer, 2);
    pod(t, null, shortTrip, issue("7", "3", null, false, null)).andExpect(status().isOk());
    pod(t, null, damagedTrip, issue("10", "0", null, true, "Islak")).andExpect(status().isOk());

    assertThat(ids(t, "deliveryIssue=SHORT")).containsExactly(shortTrip);
    assertThat(ids(t, "deliveryIssue=DAMAGED&deliveryIssue=SHORT"))
        .containsExactlyInAnyOrder(shortTrip, damagedTrip);
    assertThat(ids(t, "deliveryIssue=NONE")).containsExactly(cleanTrip);
    assertThat(ids(t, "deliveryIssue=SHORT_AND_DAMAGED")).isEmpty();

    Map<String, String> rows = new HashMap<>();
    for (JsonNode row : body(send(t, null, get(API + "/shipments?size=50"))).get("content")) {
      rows.put(row.get("id").asText(), row.get("deliveryIssue").asText());
    }
    assertThat(rows)
        .containsEntry(shortTrip, "SHORT")
        .containsEntry(damagedTrip, "DAMAGED")
        .containsEntry(cleanTrip, "NONE");

    // Adet kendi süzgeci hariç sayılır (kaskad): SHORT seçiliyken de dört değer görünür.
    Map<String, Long> counts = facet(t, "deliveryIssue=SHORT");
    assertThat(counts)
        .containsExactly(
            Map.entry("NONE", 1L),
            Map.entry("SHORT", 1L),
            Map.entry("DAMAGED", 1L),
            Map.entry("SHORT_AND_DAMAGED", 0L));
    // Başka alanın süzgeci adedi daraltır.
    assertThat(facet(t, "statusGroup=CANCELLED").values()).allMatch(count -> count == 0L);
    // Tüm alanlar istendiğinde teslim sorunu da gelir.
    List<String> fields = new ArrayList<>();
    body(send(t, null, get(API + "/shipments/facets")).andExpect(status().isOk()))
        .forEach(f -> fields.add(f.get("field").asText()));
    assertThat(fields).contains("deliveryIssue");

    JsonNode grid =
        body(
            send(
                    t,
                    null,
                    get("/api/v1/reports/management/customer-scorecard")
                        .param("from", tenantToday().minusDays(1).toString())
                        .param("to", tenantToday().plusDays(10).toString()))
                .andExpect(status().isOk()));
    assertThat(grid.get("rows")).hasSize(1);
    JsonNode row = grid.get("rows").get(0);
    assertThat(row.get(column(grid, "trips")).asInt()).isEqualTo(3);
    assertThat(row.get(column(grid, "deliveryIssues")).asInt()).isEqualTo(2);
    assertThat(row.get(column(grid, "deliveryIssueRate")).decimalValue())
        .isEqualByComparingTo("66.67");
    assertThat(row.get(column(grid, "shortDeliveries")).asInt()).isEqualTo(1);
    assertThat(row.get(column(grid, "damagedDeliveries")).asInt()).isEqualTo(1);
  }

  // --- yardımcılar

  private static Map<String, Object> issue(
      String delivered, String missing, String weight, boolean damaged, String note) {
    Map<String, Object> body = new HashMap<>();
    body.put("recipientName", "Teslim Alan");
    body.put("deliveredAt", DAY1.toString());
    body.put("deliveredQuantity", delivered == null ? null : new BigDecimal(delivered));
    body.put("missingQuantity", missing == null ? null : new BigDecimal(missing));
    body.put("deliveredWeightKg", weight == null ? null : new BigDecimal(weight));
    body.put("damaged", damaged);
    body.put("damageNote", note);
    return body;
  }

  private ResultActions pod(String t, String token, String shipment, Map<String, Object> body)
      throws Exception {
    return sendJson(t, token, post(API + "/shipments/" + shipment + "/pod"), body);
  }

  private List<String> ids(String t, String query) throws Exception {
    List<String> result = new ArrayList<>();
    body(send(t, null, get(API + "/shipments?size=50&" + query)).andExpect(status().isOk()))
        .get("content")
        .forEach(row -> result.add(row.get("id").asText()));
    return result;
  }

  private Map<String, Long> facet(String t, String query) throws Exception {
    JsonNode facets =
        body(
            send(t, null, get(API + "/shipments/facets?facet=deliveryIssue&" + query))
                .andExpect(status().isOk()));
    assertThat(facets).hasSize(1);
    assertThat(facets.get(0).get("field").asText()).isEqualTo("deliveryIssue");
    Map<String, Long> counts = new LinkedHashMap<>();
    facets
        .get(0)
        .get("values")
        .forEach(v -> counts.put(v.get("value").asText(), v.get("count").asLong()));
    return counts;
  }

  private static int column(JsonNode grid, String id) {
    int i = 0;
    for (JsonNode c : grid.get("columns")) {
      if (id.equals(c.get("id").asText())) {
        return i;
      }
      i++;
    }
    throw new AssertionError(id + " sütunu yok: " + grid.get("columns"));
  }

  /** Yük miktarı 10 olan, aracı ve sürücüsü atanmış yoldaki sefer; {@code n} gün kaydırılır. */
  private String inTransit(String t, String customer, int n) throws Exception {
    Instant pickup = DAY1.plus(n, ChronoUnit.DAYS);
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer);
    body.put("branchId", anyBranch(t));
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", pickup.toString());
    body.put("plannedDelivery", pickup.plus(12, ChronoUnit.HOURS).toString());
    body.put("currency", "TRY");
    body.put("manualNet", "1000");
    body.put("cargo", List.of(Map.of("description", "Koli", "quantity", 10)));
    String shipment = id(sendJson(t, null, post(API + "/shipments"), body));
    JsonNode detail = body(send(t, null, get(API + "/shipments/" + shipment)));
    String leg = detail.get("legs").get(0).get("id").asText();
    sendJson(
            t,
            null,
            post(API + "/legs/" + leg + "/assign"),
            Map.of("vehicleId", vehicle(t, "34 SDI " + (10 + n)), "driverId", driver(t, "D" + n)))
        .andExpect(status().isOk());
    for (String target : List.of("PLANNED", "LOADED", "IN_TRANSIT")) {
      moveTo(t, shipment, target);
    }
    return shipment;
  }

  private void moveTo(String t, String shipment, String target) throws Exception {
    sendJson(t, null, post(API + "/shipments/" + shipment + "/status"), Map.of("status", target))
        .andExpect(status().isOk());
  }

  private String vehicle(String t, String plate) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", "TRUCK");
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    String id = id(sendJson(t, null, post("/api/v1/fleet/vehicles"), body));
    document(t, "VEHICLE", id, "INSPECTION");
    document(t, "VEHICLE", id, "TRAFFIC_INSURANCE");
    return id;
  }

  private String driver(String t, String code) throws Exception {
    String id =
        id(
            sendJson(
                t,
                null,
                post("/api/v1/fleet/drivers"),
                Map.of(
                    "code",
                    code,
                    "fullName",
                    "Sürücü " + code,
                    "status",
                    "ACTIVE",
                    "branchId",
                    anyBranch(t))));
    document(t, "DRIVER", id, "LICENSE");
    document(t, "DRIVER", id, "SRC");
    document(t, "DRIVER", id, "PSYCHOTECHNIC");
    return id;
  }

  private void document(String t, String subject, String id, String type) throws Exception {
    sendJson(
            t,
            null,
            post("/api/v1/fleet/" + subject + "/" + id + "/documents"),
            Map.of("docType", type, "expiresOn", FAR.toString()))
        .andExpect(status().isCreated());
  }

  private String account(String t, String code) throws Exception {
    return id(
        sendJson(
            t,
            null,
            post("/api/v1/finance/accounts"),
            Map.of("code", code, "name", "Müşteri " + code, "type", "CUSTOMER")));
  }

  private String limitedUser(String t, String branch, List<String> permissions) throws Exception {
    String code = "R" + System.nanoTime();
    String role =
        id(
            sendJson(
                t,
                null,
                post("/api/v1/identity/roles"),
                Map.of(
                    "code",
                    code,
                    "name",
                    "Rol " + code,
                    "priority",
                    5,
                    "landingPath",
                    "/operations",
                    "permissions",
                    permissions)));
    String email = code.toLowerCase() + "@" + t + ".test";
    sendJson(
            t,
            null,
            post("/api/v1/identity/users"),
            Map.of("email", email, "fullName", "Şube", "roleIds", List.of(role)))
        .andExpect(status().isCreated());
    String token = acceptInviteAndLogin(t, email);
    String userId = null;
    for (JsonNode user :
        body(send(t, null, get("/api/v1/identity/users").param("size", "100"))).get("content")) {
      if (email.equals(user.get("email").asText())) {
        userId = user.get("id").asText();
      }
    }
    Map<String, Object> scope = new HashMap<>();
    scope.put("scope", "LIMITED");
    scope.put("branchIds", List.of(branch));
    scope.put("defaultBranchId", branch);
    sendJson(t, null, put("/api/v1/identity/users/" + userId + "/branch-scope"), scope)
        .andExpect(status().isOk());
    return token;
  }

  private String id(ResultActions actions) throws Exception {
    return body(actions.andExpect(status().isCreated())).get("id").asText();
  }

  private ResultActions send(String t, String token, MockHttpServletRequestBuilder request)
      throws Exception {
    return mvc.perform(request.with(token == null ? asOwner(t) : bearer(token)).with(tenant(t)));
  }

  private ResultActions sendJson(
      String t, String token, MockHttpServletRequestBuilder request, Object body) throws Exception {
    return send(
        t,
        token,
        request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
  }
}
