package org.ece.blackrose.shipment;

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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * P6-B2 (1.22, 1.26): sefer dosyası türü, güvenli önizleme ve kayıt izi. Beş hazır tür göçle gelir;
 * yalnız teslim evrakı POD_MISSING'i düşürür; önizleme kiracı ve iş yeri sınırını aşmaz; kayıt izi
 * sefer, araç, sürücü ve cari detayında kullanıcı adıyla dolu gelir.
 */
class ShipmentFileTypeIT extends AbstractIntegrationTest {

  private static final String API = "/api/v1/shipment";
  private static final LocalDate FAR = tenantToday().plusDays(400);
  private static final Instant DAY1 =
      Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);

  @Autowired JdbcTemplate jdbc;

  @Test
  void fiveBuiltInTypesComeWithMigrationAndCompaniesAddTheirOwn() throws Exception {
    String t = "sft-types";
    createTenant(t);
    JsonNode types = body(send(t, null, get(API + "/file-types")).andExpect(status().isOk()));
    List<String> codes = new ArrayList<>();
    types.forEach(type -> codes.add(type.get("code").asText()));
    assertThat(codes)
        .containsExactlyInAnyOrder(
            "WEIGHBRIDGE",
            "DELIVERY_DOCUMENT",
            "BREAKDOWN",
            "INVOICE_RECEIPT",
            "OTHER",
            // P3 K6 (V92): hasar fotoğrafı; F09 (V120): irsaliye (WAYBILL).
            "DAMAGE_PHOTO",
            "WAYBILL");
    types.forEach(type -> assertThat(type.get("builtin").asBoolean()).isTrue());

    JsonNode added =
        body(
            sendJson(
                    t, null, post(API + "/file-types"), Map.of("code", "CUSTOMS", "name", "Gümrük"))
                .andExpect(status().isCreated()));
    assertThat(added.get("builtin").asBoolean()).isFalse();
    assertThat(auditCount(t, "SHIPMENT_FILE_TYPE_SAVED")).isEqualTo(1);
    sendJson(t, null, post(API + "/file-types"), Map.of("code", "CUSTOMS", "name", "Başka"))
        .andExpect(status().isConflict());
    sendJson(t, null, post(API + "/file-types"), Map.of("code", "YENI", "name", "gümrük"))
        .andExpect(status().isConflict());
    sendJson(t, null, post(API + "/file-types"), Map.of("code", "kücük", "name", "Ad"))
        .andExpect(status().isBadRequest());
    assertThat(body(send(t, null, get(API + "/file-types"))).size()).isEqualTo(8);
  }

  @Test
  void onlyDeliveryDocumentClearsPodMissing() throws Exception {
    World w = world("sft-pod");
    String weighbridge = type(w.t, "WEIGHBRIDGE");
    String delivery = type(w.t, "DELIVERY_DOCUMENT");

    assertThat(codes(w.t, w.shipment)).contains("POD_MISSING");
    upload(w.t, null, w.shipment, weighbridge, "KF-1", "Kantar", "kantar.pdf", "application/pdf")
        .andExpect(status().isCreated());
    assertThat(codes(w.t, w.shipment)).contains("POD_MISSING");

    JsonNode saved =
        body(
            upload(
                    w.t,
                    null,
                    w.shipment,
                    delivery,
                    "TE-77",
                    "İmzalı teslim",
                    "teslim.pdf",
                    "application/pdf")
                .andExpect(status().isCreated()));
    assertThat(saved.get("documentTypeCode").asText()).isEqualTo("DELIVERY_DOCUMENT");
    assertThat(saved.get("documentNo").asText()).isEqualTo("TE-77");
    assertThat(saved.get("description").asText()).isEqualTo("İmzalı teslim");
    assertThat(saved.get("previewable").asBoolean()).isTrue();
    assertThat(saved.get("createdByName").asText()).isNotBlank().isNotEqualTo(ownerEmail(w.t));
    assertThat(codes(w.t, w.shipment)).doesNotContain("POD_MISSING");

    JsonNode list =
        body(
            send(w.t, null, get(API + "/shipments/" + w.shipment + "/files"))
                .andExpect(status().isOk()));
    assertThat(list).hasSize(2);
    List<String> listed = new ArrayList<>();
    list.forEach(file -> listed.add(file.get("documentTypeCode").asText()));
    assertThat(listed).containsExactlyInAnyOrder("WEIGHBRIDGE", "DELIVERY_DOCUMENT");

    // Geçersiz tür ve boş dosya: dosya yüklenmez.
    upload(
            w.t,
            null,
            w.shipment,
            "00000000-0000-0000-0000-000000000000",
            null,
            null,
            "x.pdf",
            "application/pdf")
        .andExpect(status().isUnprocessableEntity());
    assertThat(body(send(w.t, null, get(API + "/shipments/" + w.shipment + "/files")))).hasSize(2);
  }

  @Test
  void previewIsInlineForPdfAndImageDownloadForOthersAndBoundByTenantAndBranch() throws Exception {
    World w = world("sft-prev");
    String other = type(w.t, "OTHER");

    JsonNode pdf =
        body(
            upload(w.t, null, w.shipment, other, null, null, "a.pdf", "application/pdf")
                .andExpect(status().isCreated()));
    JsonNode png =
        body(
            upload(w.t, null, w.shipment, other, null, null, "b.png", "image/png")
                .andExpect(status().isCreated()));
    JsonNode txt =
        body(
            upload(w.t, null, w.shipment, other, null, null, "c.txt", "text/plain")
                .andExpect(status().isCreated()));
    assertThat(txt.get("previewable").asBoolean()).isFalse();

    var pdfResponse =
        send(w.t, null, get("/api/v1/files/" + pdf.get("id").asText() + "/preview"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse();
    assertThat(pdfResponse.getHeader("Content-Disposition")).startsWith("inline");
    assertThat(pdfResponse.getContentType()).isEqualTo("application/pdf");
    assertThat(pdfResponse.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
    assertThat(pdfResponse.getHeader("Content-Security-Policy")).contains("sandbox");
    var pngResponse =
        send(w.t, null, get("/api/v1/files/" + png.get("id").asText() + "/preview"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse();
    assertThat(pngResponse.getHeader("Content-Disposition")).startsWith("inline");
    assertThat(pngResponse.getContentType()).isEqualTo("image/png");
    var txtResponse =
        send(w.t, null, get("/api/v1/files/" + txt.get("id").asText() + "/preview"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse();
    assertThat(txtResponse.getHeader("Content-Disposition")).startsWith("attachment");
    assertThat(txtResponse.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");

    // Başka kiracı: dosya orada yok → 404.
    String foreign = "sft-prev-b";
    createTenant(foreign);
    send(foreign, null, get("/api/v1/files/" + pdf.get("id").asText() + "/preview"))
        .andExpect(status().isNotFound());

    // Başka iş yerine kısıtlı kullanıcı: 404 (varlık sızdırılmaz); izni olmayan 403.
    String otherBranch = branch(w.t);
    String limited = limitedUser(w.t, otherBranch, List.of("SHIPMENT_VIEW"));
    send(w.t, limited, get("/api/v1/files/" + pdf.get("id").asText() + "/preview"))
        .andExpect(status().isNotFound());
    String inScope = limitedUser(w.t, w.branch, List.of("SHIPMENT_VIEW"));
    send(w.t, inScope, get("/api/v1/files/" + pdf.get("id").asText() + "/preview"))
        .andExpect(status().isOk());
    String noPermission = limitedUser(w.t, w.branch, List.of("FLEET_VIEW"));
    send(w.t, noPermission, get("/api/v1/files/" + pdf.get("id").asText() + "/preview"))
        .andExpect(status().isForbidden());
    send(w.t, null, get("/api/v1/files/00000000-0000-0000-0000-000000000000/preview"))
        .andExpect(status().isNotFound());
  }

  @Test
  void typeCreationAndUploadNeedDispatchPermission() throws Exception {
    World w = world("sft-perm");
    String viewer = limitedUser(w.t, w.branch, List.of("SHIPMENT_VIEW"));
    sendJson(w.t, viewer, post(API + "/file-types"), Map.of("code", "YETKISIZ", "name", "Yetkisiz"))
        .andExpect(status().isForbidden());
    upload(w.t, viewer, w.shipment, type(w.t, "OTHER"), null, null, "a.pdf", "application/pdf")
        .andExpect(status().isForbidden());
    send(w.t, viewer, get(API + "/file-types")).andExpect(status().isOk());
    send(w.t, viewer, get(API + "/shipments/" + w.shipment + "/files")).andExpect(status().isOk());

    // Kapsamı kısıtlı (LIMITED) kullanıcı kiracı geneli ayarı değiştiremez.
    String limitedDispatcher =
        limitedUser(w.t, w.branch, List.of("SHIPMENT_VIEW", "SHIPMENT_DISPATCH"));
    sendJson(
            w.t,
            limitedDispatcher,
            post(API + "/file-types"),
            Map.of("code", "KAPSAM", "name", "Kapsam"))
        .andExpect(status().isForbidden());
  }

  @Test
  void recordTrailIsFilledWithUserNamesOnShipmentVehicleDriverAndAccountDetail() throws Exception {
    World w = world("sft-trail");
    String owner = ownerEmail(w.t);
    String ownerName = fullNameOf(w.t, owner);
    assertThat(ownerName).isNotBlank();

    for (String path :
        List.of(
            API + "/shipments/" + w.shipment,
            "/api/v1/fleet/vehicles/" + w.vehicle,
            "/api/v1/fleet/drivers/" + w.driver,
            "/api/v1/finance/accounts/" + w.customer)) {
      JsonNode detail = body(send(w.t, null, get(path)).andExpect(status().isOk()));
      assertThat(detail.get("createdBy").asText()).as(path).isEqualTo(owner);
      assertThat(detail.get("createdByName").asText()).as(path).isEqualTo(ownerName);
      assertThat(detail.get("updatedBy").asText()).as(path).isEqualTo(owner);
      assertThat(detail.get("updatedByName").asText()).as(path).isEqualTo(ownerName);
      assertThat(detail.get("createdAt").asText()).as(path).isNotBlank();
      assertThat(detail.get("updatedAt").asText()).as(path).isNotBlank();
    }

    // Liste satırlarında ad çözülmez (N+1 olmasın).
    JsonNode vehicles = body(send(w.t, null, get("/api/v1/fleet/vehicles")));
    assertThat(vehicles.get("content").get(0).get("createdByName").isNull()).isTrue();
    JsonNode drivers = body(send(w.t, null, get("/api/v1/fleet/drivers")));
    assertThat(drivers.get("content").get(0).get("createdByName").isNull()).isTrue();
  }

  // --- yardımcılar

  private record World(
      String t, String branch, String customer, String vehicle, String driver, String shipment) {}

  private World world(String t) throws Exception {
    createTenant(t);
    String branch = anyBranch(t);
    String customer = account(t, "M1", "Müşteri 1");
    String vehicle = vehicle(t, "34 SFT 01");
    String driver = driver(t, "D1");
    String shipment = shipment(t, customer, branch);
    JsonNode detail = body(send(t, null, get(API + "/shipments/" + shipment)));
    String leg = detail.get("legs").get(0).get("id").asText();
    sendJson(
            t,
            null,
            post(API + "/legs/" + leg + "/assign"),
            Map.of("vehicleId", vehicle, "driverId", driver))
        .andExpect(status().isOk());
    for (String target : List.of("PLANNED", "LOADED", "IN_TRANSIT")) {
      moveTo(t, shipment, target);
    }
    sendJson(
            t,
            null,
            post(API + "/shipments/" + shipment + "/pod"),
            Map.of("recipientName", "Teslim Alan", "deliveredAt", DAY1.toString()))
        .andExpect(status().isOk());
    moveTo(t, shipment, "DELIVERED");
    return new World(t, branch, customer, vehicle, driver, shipment);
  }

  private String type(String t, String code) throws Exception {
    for (JsonNode type : body(send(t, null, get(API + "/file-types")))) {
      if (code.equals(type.get("code").asText())) {
        return type.get("id").asText();
      }
    }
    throw new AssertionError("tür yok: " + code);
  }

  private ResultActions upload(
      String t,
      String token,
      String shipment,
      String typeId,
      String no,
      String description,
      String name,
      String contentType)
      throws Exception {
    var request =
        multipart(API + "/shipments/" + shipment + "/files")
            .file(
                new MockMultipartFile(
                    "file",
                    name,
                    contentType,
                    ("%PDF-1.4 " + name).getBytes(StandardCharsets.UTF_8)))
            .param("documentTypeId", typeId);
    if (no != null) {
      request.param("documentNo", no);
    }
    if (description != null) {
      request.param("description", description);
    }
    return send(t, token, request);
  }

  private List<String> codes(String t, String shipment) throws Exception {
    JsonNode page = body(send(t, null, get(API + "/shipments?size=50")).andExpect(status().isOk()));
    for (JsonNode row : page.get("content")) {
      if (shipment.equals(row.get("id").asText())) {
        List<String> result = new ArrayList<>();
        row.get("missing").forEach(item -> result.add(item.get("code").asText()));
        return result;
      }
    }
    throw new AssertionError("sefer listede yok");
  }

  private String fullNameOf(String t, String email) throws Exception {
    for (JsonNode user :
        body(send(t, null, get("/api/v1/identity/users").param("size", "100"))).get("content")) {
      if (email.equals(user.get("email").asText())) {
        return user.get("fullName").asText();
      }
    }
    throw new AssertionError("kullanıcı yok: " + email);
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
    return id(sendJson(t, null, post(API + "/shipments"), body));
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

  private String account(String t, String code, String name) throws Exception {
    return id(
        sendJson(
            t,
            null,
            post("/api/v1/finance/accounts"),
            Map.of("code", code, "name", name, "type", "CUSTOMER")));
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
