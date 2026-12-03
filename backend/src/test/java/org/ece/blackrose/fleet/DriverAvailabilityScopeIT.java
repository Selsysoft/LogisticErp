package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * DA-19: aday listeleri ve seçiciler onaylı izni "kullanılamaz", bekleyen izni uyarı gösterir; yurt
 * dışı seferde ülkeye bağlı zorunlu personel belgesi eksik sürücü elenir ve atanamaz.
 */
class DriverAvailabilityScopeIT extends AbstractIntegrationTest {

  private static final Instant START =
      Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
  private static final Instant END = START.plus(2, ChronoUnit.DAYS);
  private static final LocalDate FAR = tenantToday().plusDays(400);
  private static final String FLEET = "/api/v1/fleet";
  private static final String TYPES = FLEET + "/personnel-document-types";

  private record Ctx(String t, String branch, String customer) {}

  @Test
  void approvedLeaveBlocksListingPendingLeaveWarnsAssignmentStillWarns() throws Exception {
    Ctx c = ctx("lv");
    String onLeave = compliantDriver(c, "S1");
    String pending = compliantDriver(c, "S2");
    String free = compliantDriver(c, "S3");
    String truck = compliantVehicle(c.t(), "34LV01");
    LocalDate from = tenantToday().plusDays(3);
    String approvedId = leave(c.t(), onLeave, from, from.plusDays(1));
    post(c.t(), FLEET + "/leave-requests/" + approvedId + "/approve", Map.of())
        .andExpect(status().isOk());
    leave(c.t(), pending, from, from.plusDays(1));

    JsonNode rows =
        body(
            send(
                    c.t(),
                    get(FLEET + "/availability")
                        .param("type", "DRIVER")
                        .param("from", from.toString())
                        .param("to", from.plusDays(2).toString()))
                .andExpect(status().isOk()));
    assertThat(row(rows, onLeave).get("availability").asText()).isEqualTo("BLOCKED");
    assertThat(texts(row(rows, onLeave).get("issues"))).contains("LEAVE");
    assertThat(row(rows, pending).get("availability").asText()).isEqualTo("WARNING");
    assertThat(texts(row(rows, pending).get("issues"))).containsExactly("LEAVE_PENDING");
    assertThat(row(rows, free).get("availability").asText()).isEqualTo("AVAILABLE");

    // Etap adayları da aynı kuralı izler.
    String leg = legOf(createShipment(c));
    JsonNode candidates =
        body(
            send(c.t(), get("/api/v1/shipment/legs/" + leg + "/candidates"))
                .andExpect(status().isOk()));
    assertThat(row(candidates.get("drivers"), onLeave).get("availability").asText())
        .isEqualTo("BLOCKED");
    assertThat(row(candidates.get("drivers"), pending).get("availability").asText())
        .isEqualTo("WARNING");

    // Sunucu ataması onaylı izinde engellemez, uyarı döner (P4b-B2b).
    JsonNode assigned =
        body(
            post(
                    c.t(),
                    "/api/v1/shipment/legs/" + leg + "/assign",
                    Map.of("vehicleId", truck, "driverId", onLeave))
                .andExpect(status().isOk()));
    assertThat(assigned.get("warnings").toString()).contains("Sürücü S1");

    // Atanmış etabın kendi kaynakları adaylarında "seferde" görünmez.
    JsonNode again =
        body(
            send(c.t(), get("/api/v1/shipment/legs/" + leg + "/candidates"))
                .andExpect(status().isOk()));
    assertThat(texts(row(again.get("vehicles"), truck).get("issues"))).doesNotContain("BUSY");
  }

  @Test
  void internationalDocumentScopedByCountryBlocksForeignTripOnly() throws Exception {
    Ctx c = ctx("in");
    Map<String, Object> type = typeBody("GREEN_CARD", "Yeşil kart");
    type.put("requiredInternational", true);
    type.put("internationalCountries", " de , at ");
    JsonNode created = body(post(c.t(), TYPES, type).andExpect(status().isCreated()));
    assertThat(created.get("requiredInternational").asBoolean()).isTrue();
    assertThat(created.get("internationalCountries").asText()).isEqualTo("DE,AT");
    String typeId = created.get("id").asText();

    Map<String, Object> bad = typeBody("BAD_SCOPE", "Hatalı");
    bad.put("internationalCountries", "DEU");
    post(c.t(), TYPES, bad).andExpect(status().isBadRequest());

    String withDoc = compliantDriver(c, "S1");
    String withoutDoc = compliantDriver(c, "S2");
    post(
            c.t(),
            FLEET + "/drivers/" + withDoc + "/personnel-documents",
            Map.of("documentTypeId", typeId, "number", "GK-1", "expiresOn", FAR.toString()))
        .andExpect(status().isCreated());
    String truck = compliantVehicle(c.t(), "34IN01");
    LocalDate from = tenantToday().plusDays(3);

    // Yurt içi: belge kuralı işlemez.
    JsonNode domestic = availability(c.t(), from, null);
    assertThat(row(domestic, withoutDoc).get("availability").asText()).isEqualTo("AVAILABLE");
    // Listede olmayan ülke: işlemez.
    JsonNode france = availability(c.t(), from, "TR,FR");
    assertThat(row(france, withoutDoc).get("availability").asText()).isEqualTo("AVAILABLE");
    // Almanya: belgesiz sürücü elenir.
    JsonNode germany = availability(c.t(), from, "TR,DE");
    assertThat(row(germany, withoutDoc).get("availability").asText()).isEqualTo("BLOCKED");
    assertThat(texts(row(germany, withoutDoc).get("issues")))
        .containsExactly("INTL_MISSING:GREEN_CARD");
    assertThat(row(germany, withDoc).get("availability").asText()).isEqualTo("AVAILABLE");

    // Öneri isteği ülkeleri alır.
    Map<String, Object> suggest = new HashMap<>();
    suggest.put("from", from.toString());
    suggest.put("to", from.plusDays(2).toString());
    suggest.put("countries", List.of("TR", "DE"));
    // Belgesiz sürücü önerilmez; belgeli sürücü önerilir.
    String suggestions =
        body(post(c.t(), FLEET + "/assignment-suggestions", suggest).andExpect(status().isOk()))
            .toString();
    assertThat(suggestions).contains(withDoc);
    if (suggestions.contains(withoutDoc)) {
      assertThat(suggestions).contains("INTL_DOCUMENT_MISSING");
    }

    // TR → DE sefer: adaylarda elenir, atama 422.
    JsonNode shipment = createShipment(c);
    send(
            c.t(),
            json(
                MockMvcRequestBuilders.put(
                    "/api/v1/shipment/shipments/" + shipment.get("id").asText() + "/international"),
                Map.of("originCountry", "TR", "destinationCountry", "DE")))
        .andExpect(status().isOk());
    String leg = legOf(shipment);
    JsonNode candidates =
        body(
            send(c.t(), get("/api/v1/shipment/legs/" + leg + "/candidates"))
                .andExpect(status().isOk()));
    assertThat(row(candidates.get("drivers"), withoutDoc).get("availability").asText())
        .isEqualTo("BLOCKED");
    post(
            c.t(),
            "/api/v1/shipment/legs/" + leg + "/assign",
            Map.of("vehicleId", truck, "driverId", withoutDoc))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("DOCUMENTS_INVALID"))
        .andExpect(jsonPath("$.details[0]").value("Sürücü S2 · INTL_MISSING:GREEN_CARD"));
    post(
            c.t(),
            "/api/v1/shipment/legs/" + leg + "/assign",
            Map.of("vehicleId", truck, "driverId", withDoc))
        .andExpect(status().isOk());
  }

  // --- yardımcılar ---

  private JsonNode availability(String t, LocalDate from, String countries) throws Exception {
    MockHttpServletRequestBuilder request =
        get(FLEET + "/availability")
            .param("type", "DRIVER")
            .param("from", from.toString())
            .param("to", from.plusDays(2).toString());
    if (countries != null) {
      request.param("countries", countries.split(","));
    }
    return body(send(t, request).andExpect(status().isOk()));
  }

  private static JsonNode row(JsonNode rows, String id) {
    for (JsonNode row : rows) {
      if (id.equals(row.get("subjectId").asText())) {
        return row;
      }
    }
    throw new AssertionError("satır yok: " + id);
  }

  private static List<String> texts(JsonNode array) {
    List<String> result = new ArrayList<>();
    array.forEach(node -> result.add(node.asText()));
    return result;
  }

  private static Map<String, Object> typeBody(String code, String name) {
    Map<String, Object> body = new HashMap<>();
    body.put("code", code);
    body.put("name", name);
    body.put("hasExpiry", true);
    body.put("warningDays", 15);
    body.put("required", false);
    body.put("driverOnly", true);
    return body;
  }

  private String leave(String t, String driver, LocalDate start, LocalDate end) throws Exception {
    return created(
        post(
            t,
            FLEET + "/drivers/" + driver + "/leave-requests",
            Map.of(
                "leaveType",
                "PAID",
                "startDate",
                start.toString(),
                "endDate",
                end.toString(),
                "channel",
                "OFFICE")));
  }

  private Ctx ctx(String prefix) throws Exception {
    String t = "das-" + prefix;
    createTenant(t);
    String branch =
        created(
            post(
                t,
                "/api/v1/organization/branches",
                Map.of("code", "S" + System.nanoTime(), "name", "Şube")));
    String customer =
        created(
            post(
                t,
                "/api/v1/finance/accounts",
                Map.of("code", "M1", "name", "M1", "type", "CUSTOMER")));
    return new Ctx(t, branch, customer);
  }

  private String compliantVehicle(String t, String plate) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", "TRUCK");
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    String id = created(post(t, FLEET + "/vehicles", body));
    document(t, "VEHICLE", id, "INSPECTION");
    document(t, "VEHICLE", id, "TRAFFIC_INSURANCE");
    return id;
  }

  private String compliantDriver(Ctx c, String code) throws Exception {
    String id =
        created(
            post(
                c.t(),
                FLEET + "/drivers",
                Map.of(
                    "code",
                    code,
                    "fullName",
                    "Sürücü " + code,
                    "status",
                    "ACTIVE",
                    "branchId",
                    c.branch())));
    document(c.t(), "DRIVER", id, "LICENSE");
    document(c.t(), "DRIVER", id, "SRC");
    document(c.t(), "DRIVER", id, "PSYCHOTECHNIC");
    return id;
  }

  private void document(String t, String subject, String id, String type) throws Exception {
    post(
            t,
            FLEET + "/" + subject + "/" + id + "/documents",
            Map.of("docType", type, "expiresOn", FAR.toString()))
        .andExpect(status().isCreated());
  }

  private JsonNode createShipment(Ctx c) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", c.customer());
    body.put("branchId", c.branch());
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", "Münih");
    body.put("plannedPickup", START.toString());
    body.put("plannedDelivery", END.toString());
    body.put("currency", "TRY");
    body.put("manualNet", "100");
    body.put(
        "cargo",
        List.of(
            Map.of(
                "description", "Kumaş", "quantity", "1", "packaging", "Palet", "weightKg", "100")));
    return body(post(c.t(), "/api/v1/shipment/shipments", body).andExpect(status().isCreated()));
  }

  private static String legOf(JsonNode shipment) {
    return shipment.get("legs").get(0).get("id").asText();
  }

  private ResultActions post(String t, String path, Object body) throws Exception {
    return send(t, json(MockMvcRequestBuilders.post(path), body));
  }

  private String created(ResultActions actions) throws Exception {
    return body(actions.andExpect(status().isCreated())).get("id").asText();
  }

  private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body)
      throws Exception {
    return request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
  }

  private ResultActions send(String t, MockHttpServletRequestBuilder request) throws Exception {
    return mvc.perform(request.with(asOwner(t)).with(tenant(t)));
  }
}
