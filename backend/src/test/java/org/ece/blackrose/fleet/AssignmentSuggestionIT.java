package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.EntityManagerFactory;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.AbstractIntegrationTest;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** P6-B9: sefer kaydedilmeden sıralı takım önerisi (araç + dorse + sürücü). */
class AssignmentSuggestionIT extends AbstractIntegrationTest {

  private static final String URL = "/api/v1/fleet/assignment-suggestions";
  private static final LocalDate FROM = tenantToday().plusDays(1);
  private static final LocalDate TO = tenantToday().plusDays(3);
  private static final LocalDate FAR = tenantToday().plusDays(400);
  private static final Instant START =
      Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
  private static final Instant END = START.plus(2, ChronoUnit.DAYS);

  @Autowired private EntityManagerFactory emf;
  @Autowired private TenantRepository tenants;

  @Test
  void readyTeamsComeFirstAndIneligibleOnesCarryTheirReasons() throws Exception {
    String t = "asg-order";
    createTenant(t);
    String branch = anyBranch(t);
    String customer =
        created(
            post(
                t,
                "/api/v1/finance/accounts",
                Map.of("code", "M1", "name", "M1", "type", "CUSTOMER")));

    String ready = compliantVehicle(t, "34OK01", "ACTIVE");
    String readyDriver = compliantDriver(t, "S1", "ACTIVE", FAR);
    mapDriver(t, ready, readyDriver);

    String busy = compliantVehicle(t, "34BS01", "ACTIVE");
    String busyDriver = compliantDriver(t, "S2", "ACTIVE", FAR);
    mapDriver(t, busy, busyDriver);
    String leg = legOf(createShipment(t, branch, customer));
    post(t, "/api/v1/shipment/legs/" + leg + "/assign", Map.of("vehicleId", busy))
        .andExpect(status().isOk());

    String expired = compliantVehicle(t, "34EX01", "ACTIVE");
    String expiredDriver = compliantDriver(t, "S3", "ACTIVE", tenantToday().minusDays(1));
    mapDriver(t, expired, expiredDriver);

    String leave = compliantVehicle(t, "34LV01", "ACTIVE");
    String leaveDriver = compliantDriver(t, "S4", "ON_LEAVE", FAR);
    mapDriver(t, leave, leaveDriver);

    String approvedLeave = compliantVehicle(t, "34AL01", "ACTIVE");
    String approvedDriver = compliantDriver(t, "S5", "ACTIVE", FAR);
    mapDriver(t, approvedLeave, approvedDriver);
    String requestId =
        created(
            post(
                t,
                "/api/v1/fleet/drivers/" + approvedDriver + "/leave-requests",
                Map.of(
                    "leaveType",
                    "PAID",
                    "startDate",
                    FROM.toString(),
                    "endDate",
                    TO.toString(),
                    "channel",
                    "PHONE")));
    post(t, "/api/v1/fleet/leave-requests/" + requestId + "/approve", null)
        .andExpect(status().isOk());

    String maintenance = compliantVehicle(t, "34MT01", "MAINTENANCE");
    String maintenanceDriver = compliantDriver(t, "S6", "ACTIVE", FAR);
    mapDriver(t, maintenance, maintenanceDriver);

    String loose = compliantVehicle(t, "34LS01", "ACTIVE");
    compliantDriver(t, "S7", "ACTIVE", FAR);

    JsonNode rows = suggest(t, null, request(null, false)).andReturnBody();
    List<String> plates = new ArrayList<>();
    rows.forEach(row -> plates.add(row.get("vehicle").get("plate").asText()));

    // Hazır takım en üstte, sabit sürücüsüz (boşta sürücüyle) ondan sonra, uygun olmayanlar altta.
    assertThat(plates.get(0)).isEqualTo("34OK01");
    assertThat(plates.get(1)).isEqualTo("34LS01");
    assertThat(plates.subList(2, plates.size()))
        .containsExactlyInAnyOrder("34BS01", "34EX01", "34LV01", "34AL01", "34MT01");

    JsonNode first = row(rows, "34OK01");
    assertThat(first.get("eligible").asBoolean()).isTrue();
    assertThat(first.get("readyTeam").asBoolean()).isTrue();
    assertThat(first.get("driver").get("id").asText()).isEqualTo(readyDriver);
    assertThat(first.get("score").isNull()).isTrue();
    assertThat(first.get("reasons")).isEmpty();

    JsonNode looseRow = row(rows, "34LS01");
    assertThat(looseRow.get("eligible").asBoolean()).isTrue();
    assertThat(looseRow.get("readyTeam").asBoolean()).isFalse();
    assertThat(looseRow.get("driver").get("fullName").asText()).isEqualTo("Sürücü S7");
    assertThat(looseRow.get("note").asText()).isNotBlank();

    JsonNode busyRow = row(rows, "34BS01");
    assertThat(busyRow.get("eligible").asBoolean()).isFalse();
    assertThat(codes(busyRow)).contains("VEHICLE:BUSY_ON_TRIP");
    assertThat(
            busyRow.get("reasons").findValuesAsText("message").stream()
                .anyMatch(m -> m.contains("uygun değil: seferde")))
        .isTrue();

    assertThat(codes(row(rows, "34EX01"))).contains("DRIVER:DOCUMENT_EXPIRED");
    assertThat(row(rows, "34EX01").get("eligible").asBoolean()).isFalse();
    assertThat(codes(row(rows, "34LV01"))).contains("DRIVER:ON_LEAVE");
    assertThat(codes(row(rows, "34AL01"))).contains("DRIVER:ON_LEAVE");
    assertThat(codes(row(rows, "34MT01"))).contains("VEHICLE:MAINTENANCE");
    assertThat(leave).isNotBlank();
  }

  @Test
  void spareDriversGoToEligibleVehiclesBeforeBlockedOnes() throws Exception {
    String t = "asg-spare";
    createTenant(t);
    // Plakada önde gelen araç bakımda (engelli); boştaki en iyi sürücü yine uygun araca gider.
    compliantVehicle(t, "34AA01", "MAINTENANCE");
    compliantVehicle(t, "34ZZ01", "ACTIVE");
    String best = compliantDriver(t, "S1", "ACTIVE", FAR);

    JsonNode rows = suggest(t, null, request(null, false)).andReturnBody();
    JsonNode eligible = row(rows, "34ZZ01");
    assertThat(eligible.get("eligible").asBoolean()).isTrue();
    assertThat(eligible.get("driver").get("id").asText()).isEqualTo(best);
    assertThat(row(rows, "34AA01").hasNonNull("driver")).isFalse();
    assertThat(rows.get(0).get("vehicle").get("plate").asText()).isEqualTo("34ZZ01");

    // Uygun araçlar doyunca artan sürücü engelli araca yazılır.
    String rest = compliantDriver(t, "S2", "ACTIVE", FAR);
    JsonNode again = suggest(t, null, request(null, false)).andReturnBody();
    assertThat(row(again, "34ZZ01").get("driver").get("id").asText()).isEqualTo(best);
    assertThat(row(again, "34AA01").get("driver").get("id").asText()).isEqualTo(rest);
  }

  @Test
  void capacityAndAdrAreChecked() throws Exception {
    String t = "asg-cargo";
    createTenant(t);
    String small = compliantVehicle(t, "34SM01", "ACTIVE", "5");
    mapDriver(t, small, compliantDriver(t, "S1", "ACTIVE", FAR));
    String big = compliantVehicle(t, "34BG01", "ACTIVE", "25");
    mapDriver(t, big, compliantDriver(t, "S2", "ACTIVE", FAR));

    JsonNode rows = suggest(t, null, request("10000", false)).andReturnBody();
    assertThat(row(rows, "34BG01").get("eligible").asBoolean()).isTrue();
    assertThat(codes(row(rows, "34SM01"))).contains("VEHICLE:CAPACITY_EXCEEDED");
    assertThat(rows.get(0).get("vehicle").get("plate").asText()).isEqualTo("34BG01");

    // ADR'li yükte ADR belgesi olmayan araç ve sürücü uygun değil.
    JsonNode adr = suggest(t, null, request(null, true)).andReturnBody();
    assertThat(codes(row(adr, "34BG01"))).contains("VEHICLE:ADR_MISSING", "DRIVER:ADR_MISSING");
    assertThat(row(adr, "34BG01").get("eligible").asBoolean()).isFalse();
  }

  @Test
  void vehicleKindBodyTypeAndRefrigerationFilterWithReasons() throws Exception {
    String t = "asg-body";
    createTenant(t);
    String tarp = compliantVehicle(t, "34TA01", "ACTIVE");
    setBody(t, tarp, "TARPAULIN", false);
    mapDriver(t, tarp, compliantDriver(t, "S1", "ACTIVE", FAR));
    String cold = compliantVehicle(t, "34SG01", "ACTIVE");
    setBody(t, cold, "REFRIGERATED", true);
    mapDriver(t, cold, compliantDriver(t, "S2", "ACTIVE", FAR));

    Map<String, Object> reefer = request(null, false);
    reefer.put("bodyType", "REFRIGERATED");
    reefer.put("refrigerated", true);
    JsonNode rows = suggest(t, null, reefer).andReturnBody();
    assertThat(rows.get(0).get("vehicle").get("plate").asText()).isEqualTo("34SG01");
    assertThat(row(rows, "34SG01").get("eligible").asBoolean()).isTrue();
    JsonNode tarpRow = row(rows, "34TA01");
    assertThat(tarpRow.get("eligible").asBoolean()).isFalse();
    assertThat(codes(tarpRow)).contains("VEHICLE:BODY_TYPE_MISMATCH", "VEHICLE:NOT_REFRIGERATED");
    assertThat(tarpRow.get("reasons").findValuesAsText("message"))
        .anyMatch(m -> m.contains("kasa tipi uymuyor (TARPAULIN)"));

    Map<String, Object> van = request(null, false);
    van.put("vehicleKind", "VAN");
    JsonNode vans = suggest(t, null, van).andReturnBody();
    assertThat(codes(row(vans, "34TA01"))).contains("VEHICLE:VEHICLE_KIND_MISMATCH");
    assertThat(row(vans, "34SG01").get("eligible").asBoolean()).isFalse();

    // Dorseli çekicide kasa dorsenindir; dorsesiz çekicide kasa denetlenmez.
    Map<String, Object> tractorBody = new HashMap<>();
    tractorBody.put("plate", "34CK01");
    tractorBody.put("kind", "TRACTOR");
    tractorBody.put("ownership", "OWNED");
    tractorBody.put("status", "ACTIVE");
    String tractor = created(post(t, "/api/v1/fleet/vehicles", tractorBody));
    document(t, "VEHICLE", tractor, "INSPECTION", FAR);
    document(t, "VEHICLE", tractor, "TRAFFIC_INSURANCE", FAR);
    mapDriver(t, tractor, compliantDriver(t, "S3", "ACTIVE", FAR));
    JsonNode loose = suggest(t, null, reefer).andReturnBody();
    assertThat(codes(row(loose, "34CK01")))
        .doesNotContain("VEHICLE:BODY_TYPE_MISMATCH", "VEHICLE:NOT_REFRIGERATED");
    Map<String, Object> trailerBody = new HashMap<>();
    trailerBody.put("plate", "34DR02");
    trailerBody.put("kind", "TRAILER");
    trailerBody.put("ownership", "OWNED");
    trailerBody.put("status", "ACTIVE");
    trailerBody.put("bodyType", "BOX");
    String trailer = created(post(t, "/api/v1/fleet/vehicles", trailerBody));
    document(t, "VEHICLE", trailer, "INSPECTION", FAR);
    document(t, "VEHICLE", trailer, "KASKO", FAR);
    document(t, "VEHICLE", trailer, "CMR_INSURANCE", FAR);
    post(
            t,
            "/api/v1/fleet/vehicles/" + tractor + "/trailers",
            Map.of("trailerId", trailer, "validFrom", tenantToday().toString()))
        .andExpect(status().isCreated());
    JsonNode paired = suggest(t, null, reefer).andReturnBody();
    assertThat(codes(row(paired, "34CK01")))
        .contains("TRAILER:BODY_TYPE_MISMATCH", "TRAILER:NOT_REFRIGERATED");
  }

  @Test
  void trailerOfTheTractorIsPartOfTheTeam() throws Exception {
    String t = "asg-trailer";
    createTenant(t);
    String tractor = compliantVehicle(t, "34TR01", "ACTIVE");
    mapDriver(t, tractor, compliantDriver(t, "S1", "ACTIVE", FAR));
    Map<String, Object> trailerBody = new HashMap<>();
    trailerBody.put("plate", "34DR01");
    trailerBody.put("kind", "TRAILER");
    trailerBody.put("ownership", "OWNED");
    trailerBody.put("status", "MAINTENANCE");
    String trailer = created(post(t, "/api/v1/fleet/vehicles", trailerBody));
    post(
            t,
            "/api/v1/fleet/vehicles/" + tractor + "/trailers",
            Map.of("trailerId", trailer, "validFrom", tenantToday().toString()))
        .andExpect(status().isCreated());

    JsonNode rows = suggest(t, null, request(null, false)).andReturnBody();
    // Dorse tek başına satır olmaz; çekicinin takımında görünür ve bakımdaysa takımı eler.
    assertThat(rows).hasSize(1);
    JsonNode row = rows.get(0);
    assertThat(row.get("trailer").get("plate").asText()).isEqualTo("34DR01");
    assertThat(row.get("eligible").asBoolean()).isFalse();
    assertThat(codes(row)).contains("TRAILER:MAINTENANCE");
  }

  @Test
  void permissionValidationAndScopeAreEnforced() throws Exception {
    String t = "asg-guard";
    createTenant(t);
    String branch = anyBranch(t);
    String other =
        created(
            post(
                t,
                "/api/v1/organization/branches",
                Map.of("code", "S" + System.nanoTime(), "name", "Diğer")));
    String mine = compliantVehicle(t, "34MN01", "ACTIVE");
    mapDriver(t, mine, compliantDriver(t, "S1", "ACTIVE", FAR));
    String theirs = compliantVehicle(t, "34TH01", "ACTIVE");
    patchBranch(t, theirs, other);
    assertThat(branch).isNotEqualTo(other);

    String viewer = user(t, branch, "ASGVIEW", List.of("FLEET_VIEW"), false);
    suggest(t, viewer, request(null, false)).andExpectStatus(403);

    String dispatcher = user(t, branch, "ASGDISP", List.of("SHIPMENT_DISPATCH"), true);
    JsonNode scoped = suggest(t, dispatcher, request(null, false)).andReturnBody();
    List<String> plates = new ArrayList<>();
    scoped.forEach(row -> plates.add(row.get("vehicle").get("plate").asText()));
    assertThat(plates).contains("34MN01").doesNotContain("34TH01");

    Map<String, Object> reversed = request(null, false);
    reversed.put("from", TO.toString());
    reversed.put("to", FROM.toString());
    suggest(t, null, reversed).andExpectStatus(400);
    Map<String, Object> missing = request(null, false);
    missing.remove("from");
    suggest(t, null, missing).andExpectStatus(400);
    Map<String, Object> negative = request("-5", false);
    suggest(t, null, negative).andExpectStatus(400);
  }

  @Test
  void eightyVehiclesAndDriversAnswerQuicklyWithConstantQueries() throws Exception {
    String t = "asg-perf";
    createTenant(t);
    String branch = anyBranch(t);
    assignPlan(t, vehiclePlan(200));
    for (int i = 0; i < 80; i++) {
      Map<String, Object> v = new HashMap<>();
      v.put("plate", String.format("34PF%03d", i));
      v.put("kind", "TRUCK");
      v.put("ownership", "OWNED");
      v.put("status", "ACTIVE");
      String vehicle = created(post(t, "/api/v1/fleet/vehicles", v));
      String driver =
          created(
              post(
                  t,
                  "/api/v1/fleet/drivers",
                  Map.of(
                      "code",
                      "P" + i,
                      "fullName",
                      "Sürücü " + i,
                      "status",
                      "ACTIVE",
                      "branchId",
                      branch)));
      mapDriver(t, vehicle, driver);
    }
    Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
    stats.setStatisticsEnabled(true);
    suggest(t, null, request(null, false)).andExpectStatus(200); // ısınma
    stats.clear();
    long begin = System.nanoTime();
    JsonNode rows = suggest(t, null, request(null, false)).andReturnBody();
    long millis = (System.nanoTime() - begin) / 1_000_000;
    long statements = stats.getPrepareStatementCount();
    assertThat(rows).hasSize(80);
    assertThat(millis).as("yanıt süresi ms").isLessThan(500);
    assertThat(statements).as("sorgu sayısı sabit").isLessThan(40);
  }

  // --- yardımcılar ---

  private String vehiclePlan(int maxVehicles) throws Exception {
    Map<String, Object> plan = new HashMap<>();
    plan.put(
        "code", "ASG" + Long.toString(System.nanoTime(), 36).toUpperCase(java.util.Locale.ROOT));
    plan.put("name", "Araç sınırı");
    plan.put("monthlyPrice", "0");
    plan.put("currency", "TRY");
    plan.put("maxVehicles", maxVehicles);
    plan.put("active", true);
    return MAPPER
        .readTree(
            mvc.perform(
                    MockMvcRequestBuilders.post("/api/v1/admin/plans")
                        .with(bearer(saasToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsString(plan)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString())
        .get("id")
        .asText();
  }

  private void assignPlan(String t, String planId) throws Exception {
    mvc.perform(
            put("/api/v1/admin/tenants/" + tenants.findByCode(t).orElseThrow().getId() + "/plan")
                .with(bearer(saasToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(MAPPER.writeValueAsString(Map.of("planId", planId))))
        .andExpect(status().isNoContent());
  }

  private record Call(ResultActions actions) {
    JsonNode andReturnBody() throws Exception {
      return MAPPER.readTree(
          actions.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    void andExpectStatus(int code) throws Exception {
      actions.andExpect(status().is(code));
    }
  }

  private static final com.fasterxml.jackson.databind.ObjectMapper MAPPER =
      new com.fasterxml.jackson.databind.ObjectMapper();

  private Call suggest(String t, String token, Map<String, Object> body) throws Exception {
    return new Call(
        mvc.perform(
            MockMvcRequestBuilders.post(URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(MAPPER.writeValueAsString(body))
                .with(token == null ? asOwner(t) : bearer(token))
                .with(tenant(t))));
  }

  private static Map<String, Object> request(String weightKg, boolean dangerous) {
    Map<String, Object> body = new HashMap<>();
    body.put("from", FROM.toString());
    body.put("to", TO.toString());
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    if (weightKg != null) {
      body.put("weightKg", weightKg);
    }
    body.put("dangerousGoods", dangerous);
    return body;
  }

  private static JsonNode row(JsonNode rows, String plate) {
    for (JsonNode row : rows) {
      if (plate.equals(row.get("vehicle").get("plate").asText())) {
        return row;
      }
    }
    throw new AssertionError("Satır yok: " + plate);
  }

  private static List<String> codes(JsonNode row) {
    List<String> codes = new ArrayList<>();
    row.get("reasons")
        .forEach(r -> codes.add(r.get("subject").asText() + ":" + r.get("code").asText()));
    return codes;
  }

  private String compliantVehicle(String t, String plate, String status) throws Exception {
    return compliantVehicle(t, plate, status, null);
  }

  private String compliantVehicle(String t, String plate, String status, String capacityTon)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", "TRUCK");
    body.put("ownership", "OWNED");
    body.put("status", status);
    if (capacityTon != null) {
      body.put("capacityTon", capacityTon);
    }
    String id = created(post(t, "/api/v1/fleet/vehicles", body));
    document(t, "VEHICLE", id, "INSPECTION", FAR);
    document(t, "VEHICLE", id, "TRAFFIC_INSURANCE", FAR);
    return id;
  }

  private String compliantDriver(String t, String code, String status, LocalDate licenseExpires)
      throws Exception {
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
                    status,
                    "branchId",
                    anyBranch(t))));
    document(t, "DRIVER", id, "LICENSE", licenseExpires);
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

  private void mapDriver(String t, String vehicle, String driver) throws Exception {
    post(
            t,
            "/api/v1/fleet/vehicles/" + vehicle + "/drivers",
            Map.of("driverId", driver, "validFrom", tenantToday().toString()))
        .andExpect(status().isCreated());
  }

  private void setBody(String t, String vehicle, String bodyType, boolean refrigerated)
      throws Exception {
    JsonNode current =
        MAPPER.readTree(
            mvc.perform(get("/api/v1/fleet/vehicles/" + vehicle).with(asOwner(t)).with(tenant(t)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
    Map<String, Object> body = new HashMap<>();
    body.put("plate", current.get("plate").asText());
    body.put("kind", current.get("kind").asText());
    body.put("ownership", current.get("ownership").asText());
    body.put("status", current.get("status").asText());
    if (current.hasNonNull("branchId")) {
      body.put("branchId", current.get("branchId").asText());
    }
    body.put("bodyType", bodyType);
    body.put("refrigerated", refrigerated);
    send(t, null, MockMvcRequestBuilders.put("/api/v1/fleet/vehicles/" + vehicle), body)
        .andExpect(status().isOk());
  }

  private void patchBranch(String t, String vehicle, String branch) throws Exception {
    JsonNode current =
        MAPPER.readTree(
            mvc.perform(get("/api/v1/fleet/vehicles/" + vehicle).with(asOwner(t)).with(tenant(t)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
    Map<String, Object> body = new HashMap<>();
    body.put("plate", current.get("plate").asText());
    body.put("kind", current.get("kind").asText());
    body.put("ownership", current.get("ownership").asText());
    body.put("status", current.get("status").asText());
    body.put("branchId", branch);
    send(t, null, MockMvcRequestBuilders.put("/api/v1/fleet/vehicles/" + vehicle), body)
        .andExpect(status().isOk());
  }

  private String createShipment(String t, String branch, String customer) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer);
    body.put("branchId", branch);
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
    return MAPPER.writeValueAsString(
        MAPPER.readTree(
            post(t, "/api/v1/shipment/shipments", body)
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString()));
  }

  private static String legOf(String shipmentJson) throws Exception {
    return MAPPER.readTree(shipmentJson).get("legs").get(0).get("id").asText();
  }

  private String user(String t, String branch, String roleCode, List<String> perms, boolean limited)
      throws Exception {
    List<String> all = new ArrayList<>(perms);
    all.add("BRANCH_VIEW");
    String role =
        created(
            post(
                t,
                "/api/v1/identity/roles",
                Map.of(
                    "code", roleCode,
                    "name", roleCode,
                    "priority", 5,
                    "landingPath", "/fleet",
                    "permissions", all)));
    String email = roleCode.toLowerCase() + "@" + t + ".test";
    post(
            t,
            "/api/v1/identity/users",
            Map.of("email", email, "fullName", "Kullanıcı", "roleIds", List.of(role)))
        .andExpect(status().isCreated());
    String token = acceptInviteAndLogin(t, email);
    if (!limited) {
      return token;
    }
    String userId = null;
    for (JsonNode u :
        MAPPER
            .readTree(
                mvc.perform(
                        get("/api/v1/identity/users")
                            .param("size", "100")
                            .with(asOwner(t))
                            .with(tenant(t)))
                    .andReturn()
                    .getResponse()
                    .getContentAsString())
            .get("content")) {
      if (email.equals(u.get("email").asText())) {
        userId = u.get("id").asText();
      }
    }
    Map<String, Object> scope = new HashMap<>();
    scope.put("scope", "LIMITED");
    scope.put("branchIds", List.of(branch));
    scope.put("defaultBranchId", branch);
    send(
            t,
            null,
            MockMvcRequestBuilders.put("/api/v1/identity/users/" + userId + "/branch-scope"),
            scope)
        .andExpect(status().isOk());
    return token;
  }

  private ResultActions post(String t, String path, Object body) throws Exception {
    return send(t, null, MockMvcRequestBuilders.post(path), body);
  }

  private String created(ResultActions actions) throws Exception {
    var response = actions.andReturn().getResponse();
    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(201);
    return MAPPER.readTree(response.getContentAsString()).get("id").asText();
  }

  private ResultActions send(
      String t, String token, MockHttpServletRequestBuilder request, Object body) throws Exception {
    MockHttpServletRequestBuilder builder = request;
    if (body != null) {
      builder =
          builder.contentType(MediaType.APPLICATION_JSON).content(MAPPER.writeValueAsString(body));
    }
    return mvc.perform(builder.with(token == null ? asOwner(t) : bearer(token)).with(tenant(t)));
  }
}
