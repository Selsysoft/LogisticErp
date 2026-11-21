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

/** DA-1 1.7: zorunlu belge kümesi ve BLOCK/WARN politikası firma ayarıdır. */
class FleetDocumentPolicyIT extends AbstractIntegrationTest {

  private static final Instant START =
      Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
  private static final Instant END = START.plus(2, ChronoUnit.DAYS);
  private static final LocalDate FAR = tenantToday().plusDays(400);
  private static final String SETTINGS = "/api/v1/fleet/settings";

  private record Ctx(String t, String branch, String customer) {}

  @Test
  void defaultsKeepPreviousRequiredSetAndBlockPolicy() throws Exception {
    Ctx c = ctx("pdf");
    JsonNode settings = body(send(c.t(), null, get(SETTINGS)).andExpect(status().isOk()));
    assertThat(settings.get("documentPolicy").asText()).isEqualTo("BLOCK");
    assertThat(settings.get("blockOnExpired").asBoolean()).isTrue();
    assertThat(texts(settings.get("requiredVehicleDocuments")))
        .containsExactly("INSPECTION", "TRAFFIC_INSURANCE");
    assertThat(texts(settings.get("requiredDriverDocuments")))
        .containsExactly("LICENSE", "SRC", "PSYCHOTECHNIC");
    assertThat(settings.get("personnelDocumentsRequired").asBoolean()).isFalse();

    // Eski istek biçimi (yalnız blockOnExpired) politikayı çevirir, küme korunur.
    JsonNode legacy =
        body(
            send(
                    c.t(),
                    null,
                    json(
                        MockMvcRequestBuilders.put(SETTINGS),
                        Map.of("blockOnExpired", false, "reminderDays", 30)))
                .andExpect(status().isOk()));
    assertThat(legacy.get("documentPolicy").asText()).isEqualTo("WARN");
    assertThat(texts(legacy.get("requiredVehicleDocuments")))
        .containsExactly("INSPECTION", "TRAFFIC_INSURANCE");
  }

  @Test
  void expiredKCertificateBlocksWith422UnderBlockAndWarnsUnderWarn() throws Exception {
    Ctx c = ctx("pkb");
    String truck = compliantVehicle(c.t(), "34KB01");
    document(c.t(), "VEHICLE", truck, "K_CERTIFICATE", tenantToday().minusDays(1));
    String driver = compliantDriver(c.t(), "S1");
    JsonNode first = createShipment(c);
    String leg = legOf(first);

    // K belgesi zorunlu değilken atama yapılır.
    JsonNode free =
        body(
            assign(c.t(), leg, Map.of("vehicleId", truck, "driverId", driver))
                .andExpect(status().isOk()));
    assertThat(free.get("warnings")).isEmpty();
    // Kaynaklar ikinci sefer için boşalır.
    post(
            c.t(),
            "/api/v1/shipment/shipments/" + first.get("id").asText() + "/status",
            Map.of("status", "CANCELLED"))
        .andExpect(status().isOk());
    String nextLeg = legOf(createShipment(c));

    saveSettings(c.t(), "BLOCK", List.of("INSPECTION", "TRAFFIC_INSURANCE", "K_CERTIFICATE"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.requiredVehicleDocuments[2]").value("K_CERTIFICATE"));
    assign(c.t(), nextLeg, Map.of("vehicleId", truck, "driverId", driver))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("DOCUMENTS_INVALID"))
        .andExpect(jsonPath("$.details[0]").value("34KB01 · EXPIRED:K_CERTIFICATE"));

    saveSettings(c.t(), "WARN", List.of("INSPECTION", "TRAFFIC_INSURANCE", "K_CERTIFICATE"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.blockOnExpired").value(false));
    JsonNode warned =
        body(
            assign(c.t(), nextLeg, Map.of("vehicleId", truck, "driverId", driver))
                .andExpect(status().isOk()));
    assertThat(texts(warned.get("warnings"))).containsExactly("34KB01 · EXPIRED:K_CERTIFICATE");
  }

  /** P4-B1b (karar 43): ruhsat araç belgesidir, süresiz olabilir, zorunlu kümede seçilebilir. */
  @Test
  void expiredRegistrationBlocksWith422AndOpenEndedRegistrationIsValid() throws Exception {
    Ctx c = ctx("prg");
    String truck = compliantVehicle(c.t(), "34RG01");
    document(c.t(), "VEHICLE", truck, "REGISTRATION", tenantToday().minusDays(1));
    String driver = compliantDriver(c.t(), "S1");
    String leg = legOf(createShipment(c));

    saveSettings(c.t(), "BLOCK", List.of("INSPECTION", "TRAFFIC_INSURANCE", "REGISTRATION"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.requiredVehicleDocuments[2]").value("REGISTRATION"));
    assign(c.t(), leg, Map.of("vehicleId", truck, "driverId", driver))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("DOCUMENTS_INVALID"))
        .andExpect(jsonPath("$.details[0]").value("34RG01 · EXPIRED:REGISTRATION"));

    // Ruhsat sürücü belgesi değildir.
    Map<String, Object> wrongDriver = settingsBody("BLOCK", null);
    wrongDriver.put("requiredDriverDocuments", List.of("REGISTRATION"));
    send(c.t(), null, json(MockMvcRequestBuilders.put(SETTINGS), wrongDriver))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("DOCUMENT_TYPE_INVALID"));

    // Süresiz ruhsat (bitiş boş) geçerlidir; yanıtta bitiş boş döner.
    Map<String, Object> openEnded = new HashMap<>();
    openEnded.put("docType", "REGISTRATION");
    openEnded.put("number", "RS-1");
    JsonNode saved =
        body(
            post(c.t(), "/api/v1/fleet/VEHICLE/" + truck + "/documents", openEnded)
                .andExpect(status().isCreated()));
    assertThat(saved.get("expiresOn").isNull()).isTrue();
    JsonNode ok =
        body(
            assign(c.t(), leg, Map.of("vehicleId", truck, "driverId", driver))
                .andExpect(status().isOk()));
    assertThat(ok.get("warnings")).isEmpty();
    JsonNode listed =
        body(
            send(c.t(), null, get("/api/v1/fleet/VEHICLE/" + truck + "/documents"))
                .andExpect(status().isOk()));
    assertThat(listed.findValuesAsText("docType")).contains("REGISTRATION");

    // Süreli belge tipinde bitiş zorunlu kalır.
    Map<String, Object> noExpiry = new HashMap<>();
    noExpiry.put("docType", "INSPECTION");
    post(c.t(), "/api/v1/fleet/VEHICLE/" + truck + "/documents", noExpiry)
        .andExpect(status().isBadRequest());
  }

  @Test
  void requiredPersonnelDocumentTypesBlockDriverWhenEnabled() throws Exception {
    Ctx c = ctx("pps");
    String truck = compliantVehicle(c.t(), "34PS01");
    String driver = compliantDriver(c.t(), "S1");
    String leg = legOf(createShipment(c));

    Map<String, Object> request = settingsBody("BLOCK", null);
    request.put("personnelDocumentsRequired", true);
    send(c.t(), null, json(MockMvcRequestBuilders.put(SETTINGS), request))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.personnelDocumentsRequired").value(true));

    // V45 tohumu: takograf kartı, iş sözleşmesi, SGK girişi zorunlu.
    String error =
        body(assign(c.t(), leg, Map.of("vehicleId", truck, "driverId", driver))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("DOCUMENTS_INVALID")))
            .get("details")
            .toString();
    assertThat(error)
        .contains("MISSING:TACHOGRAPH_CARD")
        .contains("MISSING:EMPLOYMENT_CONTRACT")
        .contains("MISSING:SGK_ENTRY");

    // Aday listesi de aynı kuralla engelli gösterir.
    JsonNode candidates =
        body(send(c.t(), null, get("/api/v1/shipment/legs/" + leg + "/candidates")));
    assertThat(candidates.get("drivers").get(0).get("availability").asText()).isEqualTo("BLOCKED");
  }

  @Test
  void invalidDocumentTypesAndPolicyAreRejected() throws Exception {
    Ctx c = ctx("pvl");
    saveSettings(c.t(), "BLOCK", List.of("INSPECTION", "LICENSE"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("DOCUMENT_TYPE_INVALID"));
    Map<String, Object> wrongDriver = settingsBody("BLOCK", null);
    wrongDriver.put("requiredDriverDocuments", List.of("K_CERTIFICATE"));
    send(c.t(), null, json(MockMvcRequestBuilders.put(SETTINGS), wrongDriver))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("DOCUMENT_TYPE_INVALID"));
    send(
            c.t(),
            null,
            json(
                MockMvcRequestBuilders.put(SETTINGS),
                Map.of("documentPolicy", "MAYBE", "reminderDays", 30)))
        .andExpect(status().isBadRequest());
    // Değişmedi.
    JsonNode settings = body(send(c.t(), null, get(SETTINGS)));
    assertThat(texts(settings.get("requiredVehicleDocuments")))
        .containsExactly("INSPECTION", "TRAFFIC_INSURANCE");
  }

  @Test
  void settingsWriteNeedsFleetEditAndAllBranchScope() throws Exception {
    Ctx c = ctx("pau");
    String viewer = user(c, "FLTVIEW", List.of("FLEET_VIEW"), false);
    send(c.t(), viewer, get(SETTINGS)).andExpect(status().isOk());
    send(c.t(), viewer, json(MockMvcRequestBuilders.put(SETTINGS), settingsBody("WARN", null)))
        .andExpect(status().isForbidden());

    String limited = user(c, "FLTLIM", List.of("FLEET_VIEW", "FLEET_EDIT"), true);
    send(c.t(), limited, json(MockMvcRequestBuilders.put(SETTINGS), settingsBody("WARN", null)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("BRANCH_SCOPE_ALL_REQUIRED"));

    JsonNode settings = body(send(c.t(), null, get(SETTINGS)));
    assertThat(settings.get("documentPolicy").asText()).isEqualTo("BLOCK");

    // Ayar değişikliği denetime yazılır.
    saveSettings(c.t(), "WARN", null).andExpect(status().isOk());
    String audit =
        body(send(c.t(), null, get("/api/v1/identity/audit-logs").param("size", "50"))).toString();
    assertThat(audit).contains("FLEET_SETTINGS_UPDATED");
  }

  // --- yardımcılar ---

  private static List<String> texts(JsonNode array) {
    List<String> result = new ArrayList<>();
    array.forEach(node -> result.add(node.asText()));
    return result;
  }

  private Ctx ctx(String prefix) throws Exception {
    String t = "fdp-" + prefix;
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

  private static Map<String, Object> settingsBody(String policy, List<String> vehicleDocs) {
    Map<String, Object> body = new HashMap<>();
    body.put("documentPolicy", policy);
    body.put("reminderDays", 30);
    if (vehicleDocs != null) {
      body.put("requiredVehicleDocuments", vehicleDocs);
    }
    return body;
  }

  private ResultActions saveSettings(String t, String policy, List<String> vehicleDocs)
      throws Exception {
    return send(
        t, null, json(MockMvcRequestBuilders.put(SETTINGS), settingsBody(policy, vehicleDocs)));
  }

  private String compliantVehicle(String t, String plate) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", "TRUCK");
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    String id = created(post(t, "/api/v1/fleet/vehicles", body));
    document(t, "VEHICLE", id, "INSPECTION", FAR);
    document(t, "VEHICLE", id, "TRAFFIC_INSURANCE", FAR);
    return id;
  }

  private String compliantDriver(String t, String code) throws Exception {
    String id =
        created(
            post(
                t,
                "/api/v1/fleet/drivers",
                Map.of(
                    "code",
                    code,
                    "fullName",
                    "Sürücü " + code,
                    "status",
                    "ACTIVE",
                    "branchId",
                    anyBranch(t))));
    document(t, "DRIVER", id, "LICENSE", FAR);
    document(t, "DRIVER", id, "SRC", FAR);
    document(t, "DRIVER", id, "PSYCHOTECHNIC", FAR);
    return id;
  }

  private void document(String t, String subject, String id, String type, LocalDate expires)
      throws Exception {
    post(
            t,
            "/api/v1/fleet/" + subject + "/" + id + "/documents",
            Map.of("docType", type, "expiresOn", expires.toString()))
        .andExpect(status().isCreated());
  }

  private JsonNode createShipment(Ctx c) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", c.customer());
    body.put("branchId", c.branch());
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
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

  private ResultActions assign(String t, String leg, Map<String, Object> body) throws Exception {
    return post(t, "/api/v1/shipment/legs/" + leg + "/assign", body);
  }

  /** İzinlerle rol açar; {@code limited} ise kullanıcıyı ilk iş yerine daraltır. */
  private String user(Ctx c, String roleCode, List<String> permissions, boolean limited)
      throws Exception {
    List<String> all = new ArrayList<>(permissions);
    all.add("BRANCH_VIEW");
    String role =
        created(
            post(
                c.t(),
                "/api/v1/identity/roles",
                Map.of(
                    "code", roleCode,
                    "name", roleCode,
                    "priority", 5,
                    "landingPath", "/fleet",
                    "permissions", all)));
    String email = roleCode.toLowerCase() + "@" + c.t() + ".test";
    post(
            c.t(),
            "/api/v1/identity/users",
            Map.of("email", email, "fullName", "Kullanıcı", "roleIds", List.of(role)))
        .andExpect(status().isCreated());
    String token = acceptInviteAndLogin(c.t(), email);
    if (!limited) {
      return token;
    }
    String userId = null;
    for (JsonNode u :
        body(send(c.t(), null, get("/api/v1/identity/users").param("size", "100")))
            .get("content")) {
      if (email.equals(u.get("email").asText())) {
        userId = u.get("id").asText();
      }
    }
    Map<String, Object> scope = new HashMap<>();
    scope.put("scope", "LIMITED");
    scope.put("branchIds", List.of(c.branch()));
    scope.put("defaultBranchId", c.branch());
    send(
            c.t(),
            null,
            json(
                MockMvcRequestBuilders.put("/api/v1/identity/users/" + userId + "/branch-scope"),
                scope))
        .andExpect(status().isOk());
    return token;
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
