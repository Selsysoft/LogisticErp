package org.ece.blackrose.common.completeness;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * P5-B5 eksik durum çatısı: sefer listesinde {@code missing} alanı ve "Durum"/"Eksik türü" süzgeci,
 * kural ayarı (aç/kapat, denetim), eksikler raporu, iş yeri kapsamı ve sabit sorgu sayısı.
 */
@TestPropertySource(
    properties =
        "spring.jpa.properties.hibernate.session_factory.statement_inspector="
            + "org.ece.blackrose.common.completeness.CountingStatementInspector")
class CompletenessIT extends AbstractIntegrationTest {

  private static final String LIST = "/api/v1/shipment/shipments";
  private static final String FACETS = LIST + "/facets";
  private static final String SETTINGS = "/api/v1/settings/completeness-rules";
  private static final String REPORT = "/api/v1/reports/completeness";
  private static final LocalDate FAR = tenantToday().plusDays(400);
  private static final Instant DAY1 =
      Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);

  @Autowired JdbcTemplate jdbc;

  /** A: teslim edildi, belgesiz; B, D: atanmış planlı (tam); C: atanmamış (etapta araç yok). */
  private record World(String t, String branch, String a, String b, String c, String d) {}

  @Test
  void deliveredShipmentWithoutDocumentCarriesPodMissingUntilUploaded() throws Exception {
    World w = world("cpl-pod");

    JsonNode row = row(page(w.t, null, "size=50"), w.a);
    assertThat(codes(row)).contains("POD_MISSING", "INVOICE_MISSING");
    assertThat(severityOf(row, "POD_MISSING")).isEqualTo("WARNING");
    assertThat(codes(row(page(w.t, null, "size=50"), w.b))).isEmpty();
    assertThat(codes(row(page(w.t, null, "size=50"), w.c))).containsExactly("LEG_RESOURCE_MISSING");

    send(
            w.t,
            null,
            multipart("/api/v1/files")
                .file(
                    new MockMultipartFile(
                        "file",
                        "teslim.pdf",
                        "application/pdf",
                        "%PDF-1.4 teslim".getBytes(StandardCharsets.UTF_8)))
                .param("ownerType", "SHIPMENT")
                .param("ownerId", w.a))
        .andExpect(status().is2xxSuccessful());

    JsonNode after = row(page(w.t, null, "size=50"), w.a);
    assertThat(codes(after)).doesNotContain("POD_MISSING").contains("INVOICE_MISSING");
  }

  @Test
  void missingFilterCountsCorrectlyWithServerPaging() throws Exception {
    World w = world("cpl-page");

    JsonNode missing = page(w.t, null, "completeness=MISSING&size=1&sort=number,asc");
    assertThat(missing.get("totalElements").asLong()).isEqualTo(2);
    assertThat(missing.get("content")).hasSize(1);
    assertThat(ids(page(w.t, null, "completeness=MISSING&size=50")))
        .containsExactlyInAnyOrder(w.a, w.c);
    assertThat(ids(page(w.t, null, "completeness=COMPLETE&size=50")))
        .containsExactlyInAnyOrder(w.b, w.d);
    JsonNode byCode = page(w.t, null, "missingCode=POD_MISSING&size=1");
    assertThat(byCode.get("totalElements").asLong()).isEqualTo(1);
    assertThat(ids(byCode)).containsExactly(w.a);
    assertThat(
            ids(
                page(
                    w.t, null, "missingCode=POD_MISSING&missingCode=LEG_RESOURCE_MISSING&size=50")))
        .containsExactlyInAnyOrder(w.a, w.c);
    assertThat(ids(page(w.t, null, "completeness=COMPLETE&missingCode=POD_MISSING"))).isEmpty();

    // Süzgeç adetleri: kendi alanı hariç diğer süzgeçlerle.
    JsonNode facets = body(send(w.t, null, get(FACETS)).andExpect(status().isOk()));
    assertThat(count(facets, "completeness", "MISSING")).isEqualTo(2);
    assertThat(count(facets, "completeness", "COMPLETE")).isEqualTo(2);
    assertThat(label(facets, "completeness", "MISSING")).isEqualTo("Eksik var");
    assertThat(count(facets, "missingCode", "POD_MISSING")).isEqualTo(1);
    assertThat(count(facets, "missingCode", "LEG_RESOURCE_MISSING")).isEqualTo(1);
    assertThat(label(facets, "missingCode", "POD_MISSING")).isEqualTo("Teslim belgesi yok");
    assertThat(values(facets, "missingCode")).doesNotContain("EXPENSE_APPROVAL_PENDING");
    JsonNode narrowed =
        body(
            send(w.t, null, get(FACETS + "?missingCode=POD_MISSING&facet=completeness"))
                .andExpect(status().isOk()));
    assertThat(count(narrowed, "completeness", "MISSING")).isEqualTo(1);
    assertThat(count(narrowed, "completeness", "COMPLETE")).isZero();

    send(w.t, null, get(LIST + "?missingCode=TAX_OFFICE_MISSING"))
        .andExpect(status().isBadRequest());
    send(w.t, null, get(LIST + "?missingCode=NOPE")).andExpect(status().isBadRequest());
    send(w.t, null, get(LIST + "?completeness=HALF")).andExpect(status().isBadRequest());
  }

  @Test
  void disabledRuleDisappearsFromListFacetsAndReport() throws Exception {
    World w = world("cpl-rule");

    JsonNode rules = body(send(w.t, null, get(SETTINGS)).andExpect(status().isOk()));
    JsonNode pod = rule(rules, "POD_MISSING");
    assertThat(pod.get("enabled").asBoolean()).isTrue();
    assertThat(pod.get("defaultEnabled").asBoolean()).isTrue();
    assertThat(pod.get("subject").asText()).isEqualTo("SHIPMENT");
    assertThat(rule(rules, "VEHICLE_DOCUMENT_MISSING").get("severity").asText())
        .isEqualTo("CRITICAL");

    JsonNode report = report(w.t, null, "subject=SHIPMENT");
    assertThat(reportCodes(report, "SHIPMENT", w.a)).contains("POD_MISSING");
    assertThat(group(report, "SHIPMENT").get("total").asLong()).isEqualTo(2);

    JsonNode updated =
        body(
            sendJson(
                    w.t,
                    null,
                    put(SETTINGS),
                    Map.of(
                        "rules",
                        List.of(
                            Map.of("code", "POD_MISSING", "enabled", false),
                            Map.of("code", "KM_MISSING", "enabled", true))))
                .andExpect(status().isOk()));
    assertThat(rule(updated, "POD_MISSING").get("enabled").asBoolean()).isFalse();
    assertThat(auditCount(w.t, "COMPLETENESS_RULES_UPDATED")).isEqualTo(1);
    // Değişmeyen istek denetim olayı yazmaz.
    sendJson(
            w.t,
            null,
            put(SETTINGS),
            Map.of("rules", List.of(Map.of("code", "POD_MISSING", "enabled", false))))
        .andExpect(status().isOk());
    assertThat(auditCount(w.t, "COMPLETENESS_RULES_UPDATED")).isEqualTo(1);

    assertThat(codes(row(page(w.t, null, "size=50"), w.a)))
        .doesNotContain("POD_MISSING")
        .contains("INVOICE_MISSING");
    assertThat(ids(page(w.t, null, "missingCode=POD_MISSING&size=50"))).isEmpty();
    JsonNode facets = body(send(w.t, null, get(FACETS)).andExpect(status().isOk()));
    assertThat(values(facets, "missingCode")).doesNotContain("POD_MISSING");
    JsonNode after = report(w.t, null, "subject=SHIPMENT");
    assertThat(reportCodes(after, "SHIPMENT", w.a)).doesNotContain("POD_MISSING");
    assertThat(report(w.t, null, "code=POD_MISSING")).isEmpty();

    // Yeniden açılır.
    sendJson(
            w.t,
            null,
            put(SETTINGS),
            Map.of("rules", List.of(Map.of("code", "POD_MISSING", "enabled", true))))
        .andExpect(status().isOk());
    assertThat(codes(row(page(w.t, null, "size=50"), w.a))).contains("POD_MISSING");
    assertThat(auditCount(w.t, "COMPLETENESS_RULES_UPDATED")).isEqualTo(2);

    // Doğrulama: bilinmeyen kod 422, boş liste ve bozuk kod 400.
    sendJson(
            w.t,
            null,
            put(SETTINGS),
            Map.of("rules", List.of(Map.of("code", "NOPE_RULE", "enabled", false))))
        .andExpect(status().isUnprocessableEntity());
    sendJson(w.t, null, put(SETTINGS), Map.of("rules", List.of()))
        .andExpect(status().isBadRequest());
    sendJson(
            w.t,
            null,
            put(SETTINGS),
            Map.of("rules", List.of(Map.of("code", "bad code", "enabled", false))))
        .andExpect(status().isBadRequest());
  }

  @Test
  void reportGroupsBySubjectFiltersAndRespectsScopeAndPermissions() throws Exception {
    World w = world("cpl-report");
    String otherBranch = branch(w.t);
    String customer = account(w.t, "MX", "Diğer Müşteri", "CUSTOMER");
    String foreign = shipment(w.t, customer, otherBranch);

    JsonNode all = report(w.t, null, "");
    assertThat(subjects(all)).contains("SHIPMENT", "VEHICLE", "DRIVER", "ACCOUNT");
    JsonNode shipments = group(all, "SHIPMENT");
    assertThat(shipments.get("truncated").asBoolean()).isFalse();
    assertThat(rowIds(shipments)).containsExactlyInAnyOrder(w.a, w.c, foreign);
    assertThat(rowName(shipments, w.a)).isNotBlank();
    // Cari kuralları: vergi dairesi ve adres girilmemiş müşteri.
    assertThat(group(all, "ACCOUNT").get("rows").findValuesAsText("name"))
        .contains("Diğer Müşteri");

    JsonNode searched = report(w.t, null, "subject=ACCOUNT&search=diğer");
    assertThat(group(searched, "ACCOUNT").get("rows").findValuesAsText("name"))
        .containsExactly("Diğer Müşteri");
    JsonNode byCode = report(w.t, null, "code=LEG_RESOURCE_MISSING");
    assertThat(subjects(byCode)).containsExactly("SHIPMENT");
    assertThat(rowIds(group(byCode, "SHIPMENT"))).containsExactlyInAnyOrder(w.c, foreign);
    send(w.t, null, get(REPORT + "?code=NOPE")).andExpect(status().isBadRequest());
    send(w.t, null, get(REPORT + "?subject=PLANET")).andExpect(status().isBadRequest());

    // LIMITED: yalnız kendi iş yerinin seferi.
    String limited = limitedUser(w.t, otherBranch, List.of("REPORT_VIEW", "SHIPMENT_VIEW"));
    JsonNode scoped = report(w.t, limited, "subject=SHIPMENT");
    assertThat(rowIds(group(scoped, "SHIPMENT"))).containsExactly(foreign);
    assertThat(ids(page(w.t, limited, "completeness=MISSING&size=50"))).containsExactly(foreign);
    // Modül izni: yalnız SHIPMENT_VIEW taşıyan kullanıcı diğer türleri görmez; açıkça isterse 403.
    assertThat(subjects(report(w.t, limited, ""))).containsExactly("SHIPMENT");
    send(w.t, limited, get(REPORT + "?subject=DRIVER")).andExpect(status().isForbidden());
    send(w.t, limited, get(REPORT + "?subject=SHIPMENT&subject=ACCOUNT"))
        .andExpect(status().isForbidden());
    String reportOnly = limitedUser(w.t, otherBranch, List.of("REPORT_VIEW"));
    assertThat(report(w.t, reportOnly, "")).isEmpty();

    // İzin: rapor REPORT_VIEW, ayar COMPANY_MANAGE ister.
    String noReport = limitedUser(w.t, otherBranch, List.of("SHIPMENT_VIEW"));
    send(w.t, noReport, get(REPORT)).andExpect(status().isForbidden());
    send(w.t, limited, get(SETTINGS)).andExpect(status().isForbidden());
    sendJson(
            w.t,
            limited,
            put(SETTINGS),
            Map.of("rules", List.of(Map.of("code", "POD_MISSING", "enabled", false))))
        .andExpect(status().isForbidden());
  }

  @Test
  void vehicleDriverAndCustomerListsCarryMissingField() throws Exception {
    World w = world("cpl-lists");

    JsonNode vehicles =
        body(send(w.t, null, get("/api/v1/fleet/vehicles?size=50")).andExpect(status().isOk()));
    JsonNode vehicle = vehicles.get("content").get(0);
    assertThat(codes(vehicle))
        .contains("REGISTRATION_IMAGE_MISSING", "ODOMETER_MISSING", "FIXED_DRIVER_MISSING")
        .doesNotContain("VEHICLE_DOCUMENT_MISSING");
    JsonNode drivers =
        body(send(w.t, null, get("/api/v1/fleet/drivers?size=50")).andExpect(status().isOk()));
    assertThat(codes(drivers.get("content").get(0)))
        .contains("DRIVER_NATIONAL_ID_MISSING", "PERSONNEL_CARD_MISSING");
    JsonNode customers =
        body(send(w.t, null, get("/api/v1/crm/customers?size=50")).andExpect(status().isOk()));
    JsonNode customer = null;
    for (JsonNode row : customers.get("content")) {
      if ("Müşteri 1".equals(row.get("name").asText())) {
        customer = row;
      }
    }
    assertThat(customer).isNotNull();
    assertThat(codes(customer)).contains("TAX_OFFICE_MISSING", "ADDRESS_MISSING");
    String id = customer.get("id").asText();
    JsonNode detail =
        body(send(w.t, null, get("/api/v1/crm/customers/" + id)).andExpect(status().isOk()));
    assertThat(codes(detail)).contains("TAX_OFFICE_MISSING");
    // Tek araç yanıtında eksik hesaplanmaz (boş).
    String vehicleId = vehicle.get("id").asText();
    JsonNode one =
        body(
            send(w.t, null, get("/api/v1/fleet/vehicles/" + vehicleId)).andExpect(status().isOk()));
    assertThat(one.get("missing")).isEmpty();
  }

  @Test
  void listQueryCountIsConstantForTwoHundredShipments() throws Exception {
    World w = world("cpl-n1");
    String schema = "tenant_" + w.t.replace('-', '_');
    // A'nın 196 kopyası (etaplarıyla): tüm sayfalar aynı biçimde veri taşır.
    jdbc.update(
        ("with src as (select gen_random_uuid() as nid, g from generate_series(1, 196) g),"
                + " ins as (insert into \"%1$s\".shipment select (jsonb_populate_record(s,"
                + " jsonb_build_object('id', src.nid, 'number', 'CPL-' || src.g))).* from"
                + " \"%1$s\".shipment s, src where s.id = ?::uuid)"
                + " insert into \"%1$s\".shipment_leg select (jsonb_populate_record(l,"
                + " jsonb_build_object('id', gen_random_uuid(), 'shipment_id', src.nid))).* from"
                + " \"%1$s\".shipment_leg l, src where l.shipment_id = ?::uuid")
            .formatted(schema),
        w.a,
        w.a);

    // Mali alt toplam (FINANCE_VIEW) bu ölçümün dışında: kur yuvarlaması satır başına kiracı okur
    // (ExchangeRateService, P4-B1b; ayrı açık nokta). Liste ve eksik hesabı sayfadan bağımsız.
    String viewer = limitedUser(w.t, w.branch, List.of("SHIPMENT_VIEW"));
    page(w.t, viewer, "size=5");
    long small = statements(w.t, viewer, "size=5");
    assertThat(small).isPositive().isLessThan(40);
    JsonNode big = page(w.t, viewer, "size=200");
    assertThat(big.get("content")).hasSize(200);
    long large = statements(w.t, viewer, "size=200");
    assertThat(large).isEqualTo(small);
    JsonNode copy = big.get("content").get(big.get("content").size() - 1);
    assertThat(codes(copy)).contains("POD_MISSING");
  }

  // --- veri

  private World world(String t) throws Exception {
    createTenant(t);
    String branch = anyBranch(t);
    String customer = account(t, "M1", "Müşteri 1", "CUSTOMER");
    String truck1 = vehicle(t, "34 CPL 01");
    String truck2 = vehicle(t, "34 CPL 02");
    String truck3 = vehicle(t, "34 CPL 03");
    String d1 = driver(t, "D1");
    String d2 = driver(t, "D2");
    String d3 = driver(t, "D3");

    String a = shipment(t, customer, branch);
    assign(t, a, Map.of("vehicleId", truck1, "driverId", d1));
    for (String target : List.of("PLANNED", "LOADED", "IN_TRANSIT")) {
      moveTo(t, a, target);
    }
    sendJson(
            t,
            null,
            post(LIST + "/" + a + "/pod"),
            Map.of("recipientName", "Teslim Alan", "deliveredAt", DAY1.toString()))
        .andExpect(status().isOk());
    moveTo(t, a, "DELIVERED");
    String b = shipment(t, customer, branch);
    assign(t, b, Map.of("vehicleId", truck2, "driverId", d2));
    moveTo(t, b, "PLANNED");
    String c = shipment(t, customer, branch);
    String d = shipment(t, customer, branch);
    assign(t, d, Map.of("vehicleId", truck3, "driverId", d3));
    moveTo(t, d, "PLANNED");
    return new World(t, branch, a, b, c, d);
  }

  private String shipment(String t, String customer, String branch) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer);
    body.put("branchId", branch);
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", DAY1.toString());
    body.put("plannedDelivery", DAY1.plus(1, ChronoUnit.DAYS).toString());
    body.put("currency", "TRY");
    body.put("manualNet", "1000");
    return id(sendJson(t, null, post(LIST), body));
  }

  private void assign(String t, String shipment, Map<String, Object> body) throws Exception {
    JsonNode detail = body(send(t, null, get(LIST + "/" + shipment)));
    String leg = detail.get("legs").get(0).get("id").asText();
    sendJson(t, null, post("/api/v1/shipment/legs/" + leg + "/assign"), body)
        .andExpect(status().isOk());
  }

  private void moveTo(String t, String shipment, String target) throws Exception {
    sendJson(t, null, post(LIST + "/" + shipment + "/status"), Map.of("status", target))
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

  private String account(String t, String code, String name, String type) throws Exception {
    return id(
        sendJson(
            t,
            null,
            post("/api/v1/finance/accounts"),
            Map.of("code", code, "name", name, "type", type)));
  }

  private String branch(String t) throws Exception {
    return id(
        sendJson(
            t,
            null,
            post("/api/v1/organization/branches"),
            Map.of("code", "S" + System.nanoTime(), "name", "Şube")));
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

  private long auditCount(String t, String event) {
    Long count =
        jdbc.queryForObject(
            "select count(*) from \"%s\".audit_log where event_type = ?"
                .formatted("tenant_" + t.replace('-', '_')),
            Long.class,
            event);
    return count == null ? 0 : count;
  }

  // --- okuma

  /** İsteğin (test iş parçacığında) hazırladığı SQL deyimi sayısı. */
  private long statements(String t, String token, String query) throws Exception {
    CountingStatementInspector.start();
    page(t, token, query);
    return CountingStatementInspector.stop();
  }

  private JsonNode page(String t, String token, String query) throws Exception {
    return body(send(t, token, get(LIST + "?" + query)).andExpect(status().isOk()));
  }

  private JsonNode report(String t, String token, String query) throws Exception {
    return body(send(t, token, get(REPORT + "?" + query)).andExpect(status().isOk()));
  }

  private static List<String> ids(JsonNode page) {
    return page.get("content").findValuesAsText("id");
  }

  private static JsonNode row(JsonNode page, String id) {
    for (JsonNode row : page.get("content")) {
      if (id.equals(row.get("id").asText())) {
        return row;
      }
    }
    throw new AssertionError("Satır yok: " + id);
  }

  private static List<String> codes(JsonNode row) {
    return row.get("missing").findValuesAsText("code");
  }

  private static String severityOf(JsonNode row, String code) {
    for (JsonNode item : row.get("missing")) {
      if (code.equals(item.get("code").asText())) {
        return item.get("severity").asText();
      }
    }
    return null;
  }

  private static JsonNode rule(JsonNode rules, String code) {
    for (JsonNode rule : rules) {
      if (code.equals(rule.get("code").asText())) {
        return rule;
      }
    }
    throw new AssertionError("Kural yok: " + code);
  }

  private static List<String> subjects(JsonNode report) {
    return report.findValuesAsText("subject");
  }

  private static JsonNode group(JsonNode report, String subject) {
    for (JsonNode group : report) {
      if (subject.equals(group.get("subject").asText())) {
        return group;
      }
    }
    throw new AssertionError("Grup yok: " + subject);
  }

  private static List<String> rowIds(JsonNode group) {
    List<String> ids = new ArrayList<>();
    group.get("rows").forEach(row -> ids.add(row.get("id").asText()));
    return ids;
  }

  private static String rowName(JsonNode group, String id) {
    for (JsonNode row : group.get("rows")) {
      if (id.equals(row.get("id").asText())) {
        return row.get("name").asText();
      }
    }
    return null;
  }

  private static List<String> reportCodes(JsonNode report, String subject, String id) {
    for (JsonNode row : group(report, subject).get("rows")) {
      if (id.equals(row.get("id").asText())) {
        return row.get("missing").findValuesAsText("code");
      }
    }
    return List.of();
  }

  private static JsonNode field(JsonNode facets, String field) {
    for (JsonNode facet : facets) {
      if (field.equals(facet.get("field").asText())) {
        return facet.get("values");
      }
    }
    throw new AssertionError("Süzgeç alanı yok: " + field);
  }

  private static long count(JsonNode facets, String field, String value) {
    for (JsonNode item : field(facets, field)) {
      if (value.equals(item.get("value").asText())) {
        return item.get("count").asLong();
      }
    }
    return 0;
  }

  private static String label(JsonNode facets, String field, String value) {
    for (JsonNode item : field(facets, field)) {
      if (value.equals(item.get("value").asText())) {
        return item.get("label").asText();
      }
    }
    return null;
  }

  private static List<String> values(JsonNode facets, String field) {
    List<String> result = new ArrayList<>();
    field(facets, field).forEach(item -> result.add(item.get("value").asText()));
    return result;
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
