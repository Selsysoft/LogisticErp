package org.ece.blackrose.reporting;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.SettlementTestSupport;

/**
 * P11-B56 rapor testlerinin ortak kurulumu: araç/sürücü/sefer kurma, rapor çağırma, dışa aktarım ve
 * özel izinli kullanıcı. Rapor yanıtı {@code columns} + {@code rows} (hücre listesi) biçimindedir.
 */
abstract class ManagementReportTestSupport extends SettlementTestSupport {

  protected static final String BASE = "/api/v1/reports/management";
  protected static final LocalDate FROM = tenantToday().minusDays(30);
  protected static final LocalDate TO = tenantToday().plusDays(1);
  protected static final LocalDate FAR = tenantToday().plusDays(400);
  protected static final Instant START =
      Instant.now().minus(5, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES);

  protected JsonNode report(World w, String token, String path, Map<String, Object> params)
      throws Exception {
    var request = get(BASE + path);
    if (!params.containsKey("from")) {
      request.param("from", FROM.toString());
    }
    if (!params.containsKey("to")) {
      request.param("to", TO.toString());
    }
    params.forEach((k, v) -> request.param(k, v.toString()));
    return body(send(w.t(), token, request).andExpect(status().isOk()));
  }

  protected byte[] export(
      World w, String token, String kind, String format, Map<String, Object> params)
      throws Exception {
    var request =
        get(BASE + "/export")
            .param("report", kind)
            .param("format", format)
            .param("from", FROM.toString())
            .param("to", TO.toString());
    params.forEach((k, v) -> request.param(k, v.toString()));
    return send(w.t(), token, request)
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsByteArray();
  }

  /** Sütun kimliğinin dizini; yoksa -1. */
  protected static int col(JsonNode grid, String id) {
    JsonNode columns = grid.get("columns");
    for (int i = 0; i < columns.size(); i++) {
      if (id.equals(columns.get(i).get("id").asText())) {
        return i;
      }
    }
    return -1;
  }

  /** {@code keyColumn} değeri {@code key} olan satırın {@code column} hücresi. */
  protected static JsonNode cell(JsonNode grid, String keyColumn, String key, String column) {
    int k = col(grid, keyColumn);
    int c = col(grid, column);
    if (k < 0 || c < 0) {
      throw new AssertionError(keyColumn + "/" + column + " sütunu yok: " + grid.get("columns"));
    }
    for (JsonNode row : grid.get("rows")) {
      if (key.equals(row.get(k).asText())) {
        return row.get(c);
      }
    }
    throw new AssertionError(keyColumn + "=" + key + " satırı yok: " + grid.get("rows"));
  }

  protected static JsonNode total(JsonNode grid, String column) {
    return grid.get("totals").get(col(grid, column));
  }

  /** Verilen izinlerle özel rol + kullanıcı; {@code branch} doluysa LIMITED kapsam. */
  protected String roleUser(World w, List<String> permissions, String branch) throws Exception {
    String code = "R" + System.nanoTime();
    String role =
        id(
            sendJson(
                w.t(),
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
    String email = code.toLowerCase() + "@" + w.t() + ".test";
    sendJson(
            w.t(),
            null,
            post("/api/v1/identity/users"),
            Map.of("email", email, "fullName", "Rapor", "roleIds", List.of(role)))
        .andExpect(status().isCreated());
    String token = acceptInviteAndLogin(w.t(), email);
    if (branch != null) {
      String userId = null;
      for (JsonNode user :
          body(send(w.t(), null, get("/api/v1/identity/users").param("size", "100")))
              .get("content")) {
        if (email.equals(user.get("email").asText())) {
          userId = user.get("id").asText();
        }
      }
      Map<String, Object> scope = new HashMap<>();
      scope.put("scope", "LIMITED");
      scope.put("branchIds", List.of(branch));
      scope.put("defaultBranchId", branch);
      sendJson(w.t(), null, put("/api/v1/identity/users/" + userId + "/branch-scope"), scope)
          .andExpect(status().isOk());
    }
    return token;
  }

  protected String plainVehicle(World w, String plate, String branch, String kind)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", kind);
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    return id(sendJson(w.t(), null, post("/api/v1/fleet/vehicles"), body));
  }

  protected String docVehicle(World w, String plate, String branch, String kind) throws Exception {
    String id = plainVehicle(w, plate, branch, kind);
    documents(
        w,
        "VEHICLE",
        id,
        "TRAILER".equals(kind)
            ? List.of("INSPECTION", "KASKO", "CMR_INSURANCE")
            : List.of("INSPECTION", "TRAFFIC_INSURANCE"));
    return id;
  }

  protected String driver(World w, String code) throws Exception {
    String id =
        id(
            sendJson(
                w.t(),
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
                    w.a1())));
    documents(w, "DRIVER", id, List.of("LICENSE", "SRC", "PSYCHOTECHNIC"));
    return id;
  }

  protected void documents(World w, String subject, String id, List<String> types)
      throws Exception {
    for (String type : types) {
      sendJson(
              w.t(),
              null,
              post("/api/v1/fleet/" + subject + "/" + id + "/documents"),
              Map.of("docType", type, "expiresOn", FAR.toString()))
          .andExpect(status().isCreated());
    }
  }

  protected JsonNode shipment(World w, String branch, UUID customer, String net, Instant start)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer.toString());
    body.put("branchId", branch);
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", start.toString());
    body.put("plannedDelivery", start.plus(2, ChronoUnit.DAYS).toString());
    body.put("currency", "TRY");
    body.put("manualNet", net);
    body.put("cargo", List.of(Map.of("description", "Yük", "weightKg", "5000")));
    return body(
        sendJson(w.t(), null, post("/api/v1/shipment/shipments"), body)
            .andExpect(status().isCreated()));
  }

  protected void assign(World w, JsonNode shipment, Map<String, Object> body) throws Exception {
    sendJson(
            w.t(),
            null,
            post(
                "/api/v1/shipment/legs/"
                    + shipment.get("legs").get(0).get("id").asText()
                    + "/assign"),
            body)
        .andExpect(status().isOk());
  }

  protected void deliverAndInvoice(World w, String id, Instant deliveredAt) throws Exception {
    for (String next : List.of("PLANNED", "LOADED", "IN_TRANSIT")) {
      sendJson(
              w.t(),
              null,
              post("/api/v1/shipment/shipments/" + id + "/status"),
              Map.of("status", next))
          .andExpect(status().isOk());
    }
    sendJson(
            w.t(),
            null,
            post("/api/v1/shipment/shipments/" + id + "/pod"),
            Map.of("recipientName", "Alıcı", "deliveredAt", deliveredAt.toString()))
        .andExpect(status().isOk());
    sendJson(
            w.t(),
            null,
            post("/api/v1/shipment/shipments/" + id + "/status"),
            Map.of("status", "DELIVERED"))
        .andExpect(status().isOk());
    sendJson(
            w.t(),
            null,
            post("/api/v1/shipment/shipments/" + id + "/invoice"),
            Map.of(
                "invoiceDate", TODAY.toString(),
                "dueDate", tenantToday().plusDays(20).toString()))
        .andExpect(status().isCreated());
  }

  /** Kasadan ödenen kaza/hasar/ceza olayı; sürücü ve belge no isteğe bağlı. */
  protected JsonNode incident(
      World w, String vehicle, String type, String amount, LocalDate date, String driver)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("type", type);
    body.put("date", date.toString());
    body.put("vehicleId", vehicle);
    body.put("branchId", w.a1());
    body.put("money", Map.of("amount", amount, "currency", "TRY"));
    body.put("paidBy", "FUND");
    body.put("fundAccountId", w.fundA1());
    body.put("location", "Gebze");
    body.put("documentNo", "BEL-" + amount);
    if (driver != null) {
      body.put("driverId", driver);
    }
    return body(
        sendJson(w.t(), null, post("/api/v1/fleet/incidents"), body)
            .andExpect(status().isCreated()));
  }

  protected static UUID uuid(String value) {
    return UUID.fromString(value);
  }
}
