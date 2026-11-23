package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

/** P6-B10 (4.3): araç operasyon durumu - türetme, elle üst yazım, süzgeç, öneri, denetim. */
class VehicleOperationStatusIT extends AbstractIntegrationTest {

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final String FLEET = "/api/v1/fleet";
  private static final String SHIPMENTS = "/api/v1/shipment/shipments/";
  private static final LocalDate FROM = tenantToday().plusDays(1);
  private static final LocalDate TO = tenantToday().plusDays(3);
  private static final LocalDate FAR = tenantToday().plusDays(400);
  private static final Instant START =
      Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
  private static final Instant END = START.plus(2, ChronoUnit.DAYS);

  @Test
  void deliveryMakesTheVehicleAvailableAtTheLastDestinationAndSuggestionShowsIt() throws Exception {
    String t = "ops-deliver";
    createTenant(t);
    String customer = customer(t);
    String truck = vehicle(t, "34OP01", "TRUCK", "ACTIVE");
    String driver = driver(t, "S1");
    mapDriver(t, truck, driver);

    assertThat(operation(t, truck).get("status").asText()).isEqualTo("AT_GARAGE");

    String shipment = shipment(t, customer, "İzmir");
    assign(t, shipment, truck);
    move(t, shipment, "PLANNED");
    move(t, shipment, "LOADED");
    JsonNode onRoad = operation(t, truck);
    assertThat(onRoad.get("status").asText()).isEqualTo("LOADED_EN_ROUTE");
    assertThat(onRoad.get("expectedPlace").asText()).isEqualTo("İzmir");
    assertThat(onRoad.get("expectedAt").isNull()).isFalse();
    JsonNode onRoadRow = suggestionRow(t, "34OP01");
    assertThat(onRoadRow.get("operation").get("status").asText()).isEqualTo("LOADED_EN_ROUTE");
    assertThat(onRoadRow.get("operation").get("expectedPlace").asText()).isEqualTo("İzmir");

    move(t, shipment, "IN_TRANSIT");
    owner(
            t,
            MockMvcRequestBuilders.post(SHIPMENTS + shipment + "/pod"),
            Map.of("recipientName", "Teslim Alan", "deliveredAt", Instant.now().toString()))
        .andExpect(status().isOk());
    move(t, shipment, "DELIVERED");

    JsonNode available = operation(t, truck);
    assertThat(available.get("status").asText()).isEqualTo("UNLOADED_AVAILABLE");
    assertThat(available.get("location").asText()).isEqualTo("İzmir");
    assertThat(available.get("since").isNull()).isFalse();
    JsonNode row = suggestionRow(t, "34OP01");
    assertThat(row.get("eligible").asBoolean()).isTrue();
    assertThat(row.get("operation").get("status").asText()).isEqualTo("UNLOADED_AVAILABLE");
    assertThat(row.get("operation").get("location").asText()).isEqualTo("İzmir");
  }

  @Test
  void manualStatusFiltersTheListAndIsAudited() throws Exception {
    String t = "ops-manual";
    createTenant(t);
    String returning = vehicle(t, "34RT01", "TRUCK", "ACTIVE");
    String garage = vehicle(t, "34GR01", "TRACTOR", "ACTIVE");
    String idle = vehicle(t, "34ID01", "VAN", "ACTIVE");
    String repair = vehicle(t, "34MT01", "TRUCK", "MAINTENANCE");
    String parked = vehicle(t, "34OS01", "TRUCK", "OUT_OF_SERVICE");
    String trailer = vehicle(t, "34DR01", "TRAILER", "ACTIVE");

    JsonNode set =
        body(
            owner(
                    t,
                    MockMvcRequestBuilders.put(
                        FLEET + "/vehicles/" + returning + "/operation-status"),
                    Map.of("status", "EMPTY_RETURN", "note", "Bursa'ya dönüyor"))
                .andExpect(status().isOk()));
    assertThat(set.get("status").asText()).isEqualTo("EMPTY_RETURN");
    assertThat(set.get("location").asText()).isEqualTo("Bursa'ya dönüyor");
    assertThat(set.get("since").isNull()).isFalse();
    owner(
            t,
            MockMvcRequestBuilders.put(FLEET + "/vehicles/" + garage + "/operation-status"),
            Map.of("status", "AT_GARAGE", "note", "Gebze deposu"))
        .andExpect(status().isOk());
    // Aynı araç tekrar yazılınca tek etkin satır güncellenir.
    owner(
            t,
            MockMvcRequestBuilders.put(FLEET + "/vehicles/" + garage + "/operation-status"),
            Map.of("status", "AT_GARAGE"))
        .andExpect(status().isOk());

    assertThat(plates(t, "operationStatus", "EMPTY_RETURN")).containsExactly("34RT01");
    assertThat(plates(t, "operationStatus", "AT_GARAGE"))
        .containsExactlyInAnyOrder("34GR01", "34ID01");
    assertThat(plates(t, "operationStatus", "IN_MAINTENANCE")).containsExactly("34MT01");
    assertThat(plates(t, "operationStatus", "OUT_OF_SERVICE")).containsExactly("34OS01");
    assertThat(plates(t, "operationStatus", "EMPTY_RETURN,IN_MAINTENANCE"))
        .containsExactlyInAnyOrder("34RT01", "34MT01");
    assertThat(plates(t, "operationStatus", "LOADED_EN_ROUTE")).isEmpty();
    // Süzgeç sayfalamayla birlikte çalışır: ikinci sayfa boş, toplam doğru.
    JsonNode paged = list(t, Map.of("operationStatus", "AT_GARAGE", "size", "1", "page", "1"));
    assertThat(paged.get("totalElements").asInt()).isEqualTo(2);
    assertThat(paged.get("content")).hasSize(1);
    // Liste satırı ve detay aynı durumu verir; dorsede durum yoktur.
    JsonNode detail = vehicleJson(t, returning);
    assertThat(detail.get("operation").get("status").asText()).isEqualTo("EMPTY_RETURN");
    assertThat(vehicleJson(t, trailer).get("operation").isNull()).isTrue();
    assertThat(vehicleJson(t, idle).get("operation").get("status").asText()).isEqualTo("AT_GARAGE");
    assertThat(repair).isNotBlank();
    assertThat(parked).isNotBlank();

    // Elle yazım kaldırılınca türetilmiş değere döner.
    owner(t, MockMvcRequestBuilders.delete(FLEET + "/vehicles/" + returning + "/operation-status"))
        .andExpect(status().isOk());
    assertThat(operation(t, returning).get("status").asText()).isEqualTo("AT_GARAGE");

    JsonNode audit = body(owner(t, get("/api/v1/identity/audit-logs").param("size", "50")));
    List<String> events = new ArrayList<>(audit.get("content").findValuesAsText("eventType"));
    assertThat(events).contains("VEHICLE_OPERATION_STATUS_SET");
    assertThat(audit.toString()).contains("VEHICLE:34RT01");
  }

  @Test
  void invalidAndLockedChangesAreRefused() throws Exception {
    String t = "ops-refuse";
    createTenant(t);
    String truck = vehicle(t, "34RF01", "TRUCK", "ACTIVE");
    String repair = vehicle(t, "34RF02", "TRUCK", "MAINTENANCE");
    String trailer = vehicle(t, "34RF03", "TRAILER", "ACTIVE");
    String url = "/operation-status";

    errorCode(t, truck, Map.of("status", "UNLOADED_AVAILABLE"), 422)
        .isEqualTo("OPERATION_STATUS_NOT_MANUAL");
    errorCode(t, repair, Map.of("status", "AT_GARAGE"), 422).isEqualTo("OPERATION_STATUS_LOCKED");
    errorCode(t, trailer, Map.of("status", "AT_GARAGE"), 422).isEqualTo("OPERATION_STATUS_TRAILER");
    owner(
            t,
            MockMvcRequestBuilders.put(FLEET + "/vehicles/" + truck + url),
            Map.of("note", "durum yok"))
        .andExpect(status().isBadRequest());
    owner(
            t,
            MockMvcRequestBuilders.put(FLEET + "/vehicles/" + truck + url),
            Map.of("status", "AT_GARAGE", "note", "x".repeat(201)))
        .andExpect(status().isBadRequest());
    owner(
            t,
            MockMvcRequestBuilders.put(
                FLEET + "/vehicles/00000000-0000-0000-0000-000000000001" + url),
            Map.of("status", "AT_GARAGE"))
        .andExpect(status().isNotFound());

    // Yoldaki araç için de elle değişiklik yok.
    String customer = customer(t);
    mapDriver(t, truck, driver(t, "S1"));
    String shipment = shipment(t, customer, "Ankara");
    assign(t, shipment, truck);
    move(t, shipment, "PLANNED");
    move(t, shipment, "LOADED");
    errorCode(t, truck, Map.of("status", "EMPTY_RETURN"), 422).isEqualTo("OPERATION_STATUS_LOCKED");

    // Silmek de iş yeri kapsamındaki yetkiyle aynıdır; olmayan kayıt 404.
    owner(
            t,
            MockMvcRequestBuilders.delete(
                FLEET + "/vehicles/00000000-0000-0000-0000-000000000001" + url))
        .andExpect(status().isNotFound());
  }

  @Test
  void newAssignmentResetsTheManualStatusAndLoadingMakesItEnRoute() throws Exception {
    String t = "ops-assign";
    createTenant(t);
    String customer = customer(t);
    String truck = vehicle(t, "34AS01", "TRUCK", "ACTIVE");
    mapDriver(t, truck, driver(t, "S1"));
    owner(
            t,
            MockMvcRequestBuilders.put(FLEET + "/vehicles/" + truck + "/operation-status"),
            Map.of("status", "EMPTY_RETURN", "note", "Bursa"))
        .andExpect(status().isOk());
    assertThat(operation(t, truck).get("status").asText()).isEqualTo("EMPTY_RETURN");

    String shipment = shipment(t, customer, "Ankara");
    assign(t, shipment, truck);
    assertThat(operation(t, truck).get("status").asText()).isEqualTo("AT_GARAGE");
    move(t, shipment, "PLANNED");
    move(t, shipment, "LOADED");
    assertThat(operation(t, truck).get("status").asText()).isEqualTo("LOADED_EN_ROUTE");
  }

  @Test
  void permissionAndBranchScopeAreEnforced() throws Exception {
    String t = "ops-guard";
    createTenant(t);
    String branch = anyBranch(t);
    String other =
        created(
            owner(
                t,
                MockMvcRequestBuilders.post("/api/v1/organization/branches"),
                Map.of("code", "S" + System.nanoTime(), "name", "Diğer")));
    String mine = vehicle(t, "34SC01", "TRUCK", "ACTIVE");
    String theirs = vehicle(t, "34SC02", "TRUCK", "ACTIVE");
    moveBranch(t, theirs, other);
    assertThat(branch).isNotEqualTo(other);

    String viewer = user(t, branch, "OPSVIEW", List.of("FLEET_VIEW"), false);
    as(
            t,
            viewer,
            MockMvcRequestBuilders.put(FLEET + "/vehicles/" + mine + "/operation-status"),
            Map.of("status", "AT_GARAGE"))
        .andExpect(status().isForbidden());
    as(
            t,
            viewer,
            MockMvcRequestBuilders.delete(FLEET + "/vehicles/" + mine + "/operation-status"),
            null)
        .andExpect(status().isForbidden());
    as(t, viewer, get(FLEET + "/vehicles").param("operationStatus", "AT_GARAGE"), null)
        .andExpect(status().isOk());

    String limited = user(t, branch, "OPSLIM", List.of("FLEET_VIEW", "FLEET_EDIT"), true);
    as(
            t,
            limited,
            MockMvcRequestBuilders.put(FLEET + "/vehicles/" + mine + "/operation-status"),
            Map.of("status", "AT_GARAGE"))
        .andExpect(status().isOk());
    as(
            t,
            limited,
            MockMvcRequestBuilders.put(FLEET + "/vehicles/" + theirs + "/operation-status"),
            Map.of("status", "AT_GARAGE"))
        .andExpect(status().isForbidden());
    JsonNode scoped =
        body(
            as(t, limited, get(FLEET + "/vehicles").param("operationStatus", "AT_GARAGE"), null)
                .andExpect(status().isOk()));
    assertThat(scoped.get("content").findValuesAsText("plate"))
        .contains("34SC01")
        .doesNotContain("34SC02");
  }

  // --- yardımcılar ---

  private org.assertj.core.api.AbstractStringAssert<?> errorCode(
      String t, String vehicle, Map<String, Object> body, int expected) throws Exception {
    JsonNode error =
        body(
            owner(
                    t,
                    MockMvcRequestBuilders.put(
                        FLEET + "/vehicles/" + vehicle + "/operation-status"),
                    body)
                .andExpect(status().is(expected)));
    return assertThat(error.get("code").asText());
  }

  private JsonNode vehicleJson(String t, String id) throws Exception {
    return body(owner(t, get(FLEET + "/vehicles/" + id)).andExpect(status().isOk()));
  }

  private JsonNode operation(String t, String id) throws Exception {
    return vehicleJson(t, id).get("operation");
  }

  private JsonNode list(String t, Map<String, String> params) throws Exception {
    MockHttpServletRequestBuilder request = get(FLEET + "/vehicles");
    params.forEach(request::param);
    if (!params.containsKey("size")) {
      request.param("size", "100");
    }
    return body(owner(t, request).andExpect(status().isOk()));
  }

  private List<String> plates(String t, String param, String value) throws Exception {
    List<String> plates = new ArrayList<>();
    for (String v : value.split(",")) {
      plates.addAll(list(t, Map.of(param, v)).get("content").findValuesAsText("plate"));
    }
    if (value.contains(",")) {
      // Çoklu değer tek istekte de çalışır; sonuç birleşimle aynıdır.
      List<String> single = list(t, Map.of(param, value)).get("content").findValuesAsText("plate");
      assertThat(single).containsExactlyInAnyOrderElementsOf(plates);
    }
    return plates;
  }

  private JsonNode suggestionRow(String t, String plate) throws Exception {
    Map<String, Object> request = new HashMap<>();
    request.put("from", FROM.toString());
    request.put("to", TO.toString());
    request.put("origin", "İstanbul");
    request.put("destination", "Ankara");
    request.put("dangerousGoods", false);
    JsonNode rows =
        body(
            owner(t, MockMvcRequestBuilders.post(FLEET + "/assignment-suggestions"), request)
                .andExpect(status().isOk()));
    for (JsonNode row : rows) {
      if (plate.equals(row.get("vehicle").get("plate").asText())) {
        return row;
      }
    }
    throw new AssertionError("Öneri satırı yok: " + plate);
  }

  private String customer(String t) throws Exception {
    return created(
        owner(
            t,
            MockMvcRequestBuilders.post("/api/v1/finance/accounts"),
            Map.of("code", "M1", "name", "M1", "type", "CUSTOMER")));
  }

  private String shipment(String t, String customer, String destination) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer);
    body.put("branchId", anyBranch(t));
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", destination);
    body.put("plannedPickup", START.toString());
    body.put("plannedDelivery", END.toString());
    body.put("currency", "TRY");
    body.put("manualNet", "100");
    body.put(
        "cargo",
        List.of(
            Map.of(
                "description", "Kumaş", "quantity", "1", "packaging", "Palet", "weightKg", "100")));
    return body(owner(t, MockMvcRequestBuilders.post("/api/v1/shipment/shipments"), body)
            .andExpect(status().isCreated()))
        .get("id")
        .asText();
  }

  private void assign(String t, String shipment, String vehicle) throws Exception {
    JsonNode legs =
        body(owner(t, get(SHIPMENTS + shipment)).andExpect(status().isOk())).get("legs");
    String leg = legs.get(0).get("id").asText();
    owner(
            t,
            MockMvcRequestBuilders.post("/api/v1/shipment/legs/" + leg + "/assign"),
            Map.of("vehicleId", vehicle))
        .andExpect(status().isOk());
  }

  private void move(String t, String shipment, String target) throws Exception {
    owner(
            t,
            MockMvcRequestBuilders.post(SHIPMENTS + shipment + "/status"),
            Map.of("status", target))
        .andExpect(status().isOk());
  }

  private String vehicle(String t, String plate, String kind, String vehicleStatus)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", kind);
    body.put("ownership", "OWNED");
    body.put("status", vehicleStatus);
    String id = created(owner(t, MockMvcRequestBuilders.post(FLEET + "/vehicles"), body));
    document(t, "VEHICLE", id, "INSPECTION");
    document(t, "VEHICLE", id, "TRAFFIC_INSURANCE");
    return id;
  }

  private String driver(String t, String code) throws Exception {
    String id =
        created(
            owner(
                t,
                MockMvcRequestBuilders.post(FLEET + "/drivers"),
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
    owner(
            t,
            MockMvcRequestBuilders.post(FLEET + "/" + subject + "/" + id + "/documents"),
            Map.of("docType", type, "expiresOn", FAR.toString()))
        .andExpect(status().isCreated());
  }

  private void mapDriver(String t, String vehicle, String driver) throws Exception {
    owner(
            t,
            MockMvcRequestBuilders.post(FLEET + "/vehicles/" + vehicle + "/drivers"),
            Map.of("driverId", driver, "validFrom", tenantToday().toString()))
        .andExpect(status().isCreated());
  }

  private void moveBranch(String t, String vehicle, String branch) throws Exception {
    JsonNode current = vehicleJson(t, vehicle);
    Map<String, Object> body = new HashMap<>();
    body.put("plate", current.get("plate").asText());
    body.put("kind", current.get("kind").asText());
    body.put("ownership", current.get("ownership").asText());
    body.put("status", current.get("status").asText());
    body.put("branchId", branch);
    owner(t, MockMvcRequestBuilders.put(FLEET + "/vehicles/" + vehicle), body)
        .andExpect(status().isOk());
  }

  private String user(String t, String branch, String roleCode, List<String> perms, boolean limited)
      throws Exception {
    List<String> all = new ArrayList<>(perms);
    all.add("BRANCH_VIEW");
    String role =
        created(
            owner(
                t,
                MockMvcRequestBuilders.post("/api/v1/identity/roles"),
                Map.of(
                    "code", roleCode,
                    "name", roleCode,
                    "priority", 5,
                    "landingPath", "/fleet",
                    "permissions", all)));
    String email = roleCode.toLowerCase() + "@" + t + ".test";
    owner(
            t,
            MockMvcRequestBuilders.post("/api/v1/identity/users"),
            Map.of("email", email, "fullName", "Kullanıcı", "roleIds", List.of(role)))
        .andExpect(status().isCreated());
    String token = acceptInviteAndLogin(t, email);
    if (!limited) {
      return token;
    }
    String userId = null;
    for (JsonNode u :
        body(owner(t, get("/api/v1/identity/users").param("size", "100"))).get("content")) {
      if (email.equals(u.get("email").asText())) {
        userId = u.get("id").asText();
      }
    }
    Map<String, Object> scope = new HashMap<>();
    scope.put("scope", "LIMITED");
    scope.put("branchIds", List.of(branch));
    scope.put("defaultBranchId", branch);
    owner(
            t,
            MockMvcRequestBuilders.put("/api/v1/identity/users/" + userId + "/branch-scope"),
            scope)
        .andExpect(status().isOk());
    return token;
  }

  private String created(ResultActions actions) throws Exception {
    var response = actions.andReturn().getResponse();
    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(201);
    return MAPPER.readTree(response.getContentAsString()).get("id").asText();
  }

  private ResultActions owner(String t, MockHttpServletRequestBuilder request) throws Exception {
    return owner(t, request, null);
  }

  private ResultActions owner(String t, MockHttpServletRequestBuilder request, Object body)
      throws Exception {
    return send(request, body, asOwner(t), t);
  }

  private ResultActions as(
      String t, String token, MockHttpServletRequestBuilder request, Object body) throws Exception {
    return send(request, body, bearer(token), t);
  }

  private ResultActions send(
      MockHttpServletRequestBuilder request,
      Object body,
      org.springframework.test.web.servlet.request.RequestPostProcessor auth,
      String t)
      throws Exception {
    MockHttpServletRequestBuilder builder = request;
    if (body != null) {
      builder =
          builder.contentType(MediaType.APPLICATION_JSON).content(MAPPER.writeValueAsString(body));
    }
    return mvc.perform(builder.with(auth).with(tenant(t)));
  }
}
