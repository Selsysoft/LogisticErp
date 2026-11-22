package org.ece.blackrose.fleet;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.ece.blackrose.AbstractIntegrationTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** P4b-B2a testlerinin ortak kurulumu: kiracı, sürücü kullanıcısı, kasa, sefer, kısıtlı roller. */
abstract class DriverAdvanceSupport extends AbstractIntegrationTest {

  static final LocalDate FAR = tenantToday().plusDays(400);
  static final LocalDate TODAY = tenantToday();

  /** Kiracı + varsayılan iş yeri + kasa + müşteri. */
  record World(String t, String branch, String cash, String customer) {}

  /** Bağlı kullanıcısı olan sürücü. */
  record Drv(String id, String accountId, String token) {}

  World world(String t) throws Exception {
    createTenant(t);
    String branch = anyBranch(t);
    String cash = fund(t, "KASA-" + t, branch);
    String customer =
        id(
            owner(
                t,
                post("/api/v1/finance/accounts"),
                Map.of("code", "M1", "name", "Müşteri", "type", "CUSTOMER")));
    return new World(t, branch, cash, customer);
  }

  /** Aynı şirkette yeni iş yeri. */
  String newBranch(String t, String code) throws Exception {
    createBranch(t, code);
    for (JsonNode b :
        body(owner(t, get("/api/v1/organization/branches").param("size", "100"), null))
            .get("content")) {
      if (code.equals(b.get("code").asText())) {
        return b.get("id").asText();
      }
    }
    throw new IllegalStateException("iş yeri yok: " + code);
  }

  String fund(String t, String code, String branch) throws Exception {
    return id(
        owner(
            t,
            post("/api/v1/finance/funds"),
            Map.of(
                "code",
                code,
                "name",
                code,
                "kind",
                "CASH",
                "currency",
                "TRY",
                "branchId",
                branch,
                "allowNegative",
                true)));
  }

  String driverRecord(String t, String code, String branch) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("code", code);
    body.put("fullName", "Sürücü " + code);
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    String id = id(owner(t, post("/api/v1/fleet/drivers"), body));
    for (String type : List.of("LICENSE", "SRC", "PSYCHOTECHNIC")) {
      owner(
              t,
              post("/api/v1/fleet/DRIVER/" + id + "/documents"),
              Map.of("docType", type, "expiresOn", FAR.toString()))
          .andExpect(status().isCreated());
    }
    return id;
  }

  /** Sürücü kaydı + DRIVER rolüyle kullanıcı + bağlama. */
  Drv linkedDriver(World w, String code) throws Exception {
    return linkedDriver(w, code, w.branch());
  }

  Drv linkedDriver(World w, String code, String branch) throws Exception {
    String id = driverRecord(w.t(), code, branch);
    String accountId =
        body(mvc.perform(get("/api/v1/fleet/drivers/" + id).with(asOwner(w.t()))))
            .get("accountId")
            .asText();
    String email = code.toLowerCase(java.util.Locale.ROOT) + "@" + w.t() + ".test";
    invite(w.t(), email, "Sürücü " + code, roleId(w.t(), "DRIVER"));
    String token = acceptInviteAndLogin(w.t(), email);
    owner(w.t(), put("/api/v1/fleet/drivers/" + id + "/user"), Map.of("email", email))
        .andExpect(status().isOk());
    return new Drv(id, accountId, token);
  }

  String roleId(String t, String code) throws Exception {
    for (JsonNode role : body(mvc.perform(get("/api/v1/identity/roles").with(asOwner(t))))) {
      if (code.equals(role.get("code").asText())) {
        return role.get("id").asText();
      }
    }
    throw new IllegalStateException("rol yok: " + code);
  }

  /** Yalnız verilen izinlerle (tüm iş yerleri) kullanıcı; dönen değer erişim belirteci. */
  String userWith(String t, String name, Set<String> permissions) throws Exception {
    String role =
        id(
            owner(
                t,
                post("/api/v1/identity/roles"),
                Map.of(
                    "code",
                    "R_" + name.toUpperCase(java.util.Locale.ROOT),
                    "name",
                    "Rol " + name,
                    "priority",
                    5,
                    "landingPath",
                    "/operations",
                    "permissions",
                    permissions)));
    String email = name + "@" + t + ".test";
    invite(t, email, "Kullanıcı " + name, role);
    return acceptInviteAndLogin(t, email);
  }

  void invite(String t, String email, String fullName, String roleId) throws Exception {
    owner(
            t,
            post("/api/v1/identity/users"),
            Map.of("email", email, "fullName", fullName, "roleIds", List.of(roleId)))
        .andExpect(status().isCreated());
  }

  /** Sürücüye atanmış, PLANNED seferin kimliği. */
  String trip(World w, String driverId, String plate, Instant pickup, Instant delivery)
      throws Exception {
    String vehicle = vehicle(w, plate);
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", w.customer());
    body.put("branchId", w.branch());
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", pickup.toString());
    body.put("plannedDelivery", delivery.toString());
    body.put("currency", "TRY");
    body.put("manualNet", "1000");
    body.put("cargo", List.of(Map.of("description", "Yük", "weightKg", "1000")));
    JsonNode shipment =
        body(
            owner(w.t(), post("/api/v1/shipment/shipments"), body).andExpect(status().isCreated()));
    String id = shipment.get("id").asText();
    owner(
            w.t(),
            post(
                "/api/v1/shipment/legs/"
                    + shipment.get("legs").get(0).get("id").asText()
                    + "/assign"),
            Map.of("vehicleId", vehicle, "driverId", driverId))
        .andExpect(status().isOk());
    owner(w.t(), post("/api/v1/shipment/shipments/" + id + "/status"), Map.of("status", "PLANNED"))
        .andExpect(status().isOk());
    return id;
  }

  String vehicle(World w, String plate) throws Exception {
    String vehicle =
        id(
            owner(
                w.t(),
                post("/api/v1/fleet/vehicles"),
                Map.of("plate", plate, "kind", "TRUCK", "ownership", "OWNED", "status", "ACTIVE")));
    for (String type : List.of("INSPECTION", "TRAFFIC_INSURANCE")) {
      owner(
              w.t(),
              post("/api/v1/fleet/VEHICLE/" + vehicle + "/documents"),
              Map.of("docType", type, "expiresOn", FAR.toString()))
          .andExpect(status().isCreated());
    }
    return vehicle;
  }

  BigDecimal balance(World w, String account) throws Exception {
    JsonNode detail =
        body(mvc.perform(get("/api/v1/finance/accounts/" + account).with(asOwner(w.t()))));
    for (JsonNode row : detail.get("balances")) {
      if ("TRY".equals(row.get("currency").asText())) {
        return row.get("balance").decimalValue();
      }
    }
    return BigDecimal.ZERO;
  }

  static Map<String, Object> money(String amount) {
    return Map.of("amount", amount, "currency", "TRY");
  }

  ResultActions owner(String t, MockHttpServletRequestBuilder request, Object body)
      throws Exception {
    if (body != null) {
      request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }
    return mvc.perform(request.with(asOwner(t)));
  }

  ResultActions as(String t, String token, MockHttpServletRequestBuilder request, Object body)
      throws Exception {
    if (body != null) {
      request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }
    return mvc.perform(request.with(user(t, token)));
  }

  static RequestPostProcessor user(String t, String token) {
    return request -> {
      tenant(t).postProcessRequest(request);
      bearer(token).postProcessRequest(request);
      return request;
    };
  }

  String id(ResultActions actions) throws Exception {
    return body(actions.andExpect(status().isCreated())).get("id").asText();
  }
}
