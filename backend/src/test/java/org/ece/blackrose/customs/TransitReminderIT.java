package org.ece.blackrose.customs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.AbstractIntegrationTest;
import org.ece.blackrose.notification.DailyDigestMailer;
import org.ece.blackrose.tenant.TenantContext;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * P10-B5: süresi yaklaşan açık transit günlük özette hatırlatılır (aynı gün tekrar etmez); açık
 * transitli sefer teslim edilince eksik listesinde uyarı çıkar, kapanışı engellemez.
 */
class TransitReminderIT extends AbstractIntegrationTest {

  private static final LocalDate TODAY = tenantToday();
  private static final Instant START =
      Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

  @Autowired DailyDigestMailer digest;
  @Autowired TenantRepository tenants;

  @Test
  void yaklasanTransitBildirimUretirIkinciKosudaTekrarEtmez() throws Exception {
    String t = "trr-dig";
    createTenant(t);
    String branch = branch(t);
    transit(t, shipment(t, branch), "T1-NEAR", TODAY.plusDays(2));
    transit(t, shipment(t, branch), "T1-FAR", TODAY.plusDays(30));
    String done = transit(t, shipment(t, branch), "T1-DONE", TODAY.plusDays(1));
    post(t, "/api/v1/customs/transits/" + done + "/discharge", Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());

    assertThat(run(t, TODAY)).isEqualTo(1);
    Notice mail = last(ownerEmail(t));
    assertThat(mail.subject()).contains("Süresi yaklaşan transit: 1");
    assertThat(mail.text()).contains("T1-NEAR").doesNotContain("T1-FAR", "T1-DONE");

    // Aynı gün ikinci çalıştırma yeni bildirim üretmez.
    int before = SENT_NOTICES.size();
    assertThat(run(t, TODAY)).isZero();
    assertThat(SENT_NOTICES).hasSize(before);

    // Süresi geçmiş ama hâlâ açık transit "gecikmiş" diye hatırlatılır.
    assertThat(run(t, TODAY.plusDays(4))).isEqualTo(1);
    assertThat(last(ownerEmail(t)).text()).contains("T1-NEAR", "GECİKMİŞ");
  }

  @Test
  void acikTransitliSeferTeslimdeUyarirAmaKapanisiEngellemez() throws Exception {
    String t = "trr-cpl";
    createTenant(t);
    String branch = branch(t);
    String truck =
        created(
            post(
                t,
                "/api/v1/fleet/vehicles",
                Map.of(
                    "plate", "34TR01", "kind", "TRUCK", "ownership", "OWNED", "status", "ACTIVE")));
    String driver =
        created(
            post(
                t,
                "/api/v1/fleet/drivers",
                Map.of(
                    "code", "S1", "fullName", "Sürücü", "status", "ACTIVE", "branchId", branch)));
    LocalDate far = TODAY.plusDays(400);
    document(t, "VEHICLE", truck, "INSPECTION", far);
    document(t, "VEHICLE", truck, "TRAFFIC_INSURANCE", far);
    for (String type : List.of("LICENSE", "SRC", "PSYCHOTECHNIC")) {
      document(t, "DRIVER", driver, type, far);
    }
    JsonNode shipment = shipmentNode(t, branch);
    String id = shipment.get("id").asText();
    post(
            t,
            "/api/v1/shipment/legs/" + shipment.get("legs").get(0).get("id").asText() + "/assign",
            Map.of("vehicleId", truck, "driverId", driver))
        .andExpect(status().isOk());
    String transit = transit(t, id, "T1-OPEN", TODAY.plusDays(20));
    assertThat(missing(t, id)).doesNotContain("TRANSIT_OPEN");

    for (String step : List.of("PLANNED", "LOADED", "IN_TRANSIT")) {
      post(t, "/api/v1/shipment/shipments/" + id + "/status", Map.of("status", step))
          .andExpect(status().isOk());
    }
    assertThat(missing(t, id)).doesNotContain("TRANSIT_OPEN");
    post(
            t,
            "/api/v1/shipment/shipments/" + id + "/pod",
            Map.of("recipientName", "Alıcı", "deliveredAt", START.toString()))
        .andExpect(status().isOk());
    // Teslim: uyarı çıkar, durum geçişi engellenmez.
    post(t, "/api/v1/shipment/shipments/" + id + "/status", Map.of("status", "DELIVERED"))
        .andExpect(status().isOk());
    assertThat(missing(t, id)).contains("TRANSIT_OPEN");

    post(t, "/api/v1/customs/transits/" + transit + "/discharge", Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    assertThat(missing(t, id)).doesNotContain("TRANSIT_OPEN");
  }

  private void document(String t, String subject, String id, String type, LocalDate expires)
      throws Exception {
    post(
            t,
            "/api/v1/fleet/" + subject + "/" + id + "/documents",
            Map.of("docType", type, "expiresOn", expires.toString()))
        .andExpect(status().isCreated());
  }

  private String missing(String t, String shipmentId) throws Exception {
    JsonNode report =
        body(
            send(t, get("/api/v1/reports/completeness?subject=SHIPMENT&size=200"))
                .andExpect(status().isOk()));
    for (JsonNode group : report) {
      for (JsonNode row : group.path("rows")) {
        if (shipmentId.equals(row.get("id").asText())) {
          return row.toString();
        }
      }
    }
    return "";
  }

  private int run(String t, LocalDate day) {
    TenantContext.set(t, tenants.findByCode(t).orElseThrow().getSchemaName());
    try {
      return digest.sendForCurrentTenant(day);
    } finally {
      TenantContext.clear();
    }
  }

  private static Notice last(String email) {
    List<Notice> mine = SENT_NOTICES.stream().filter(n -> n.email().equals(email)).toList();
    assertThat(mine).isNotEmpty();
    return mine.get(mine.size() - 1);
  }

  private String transit(String t, String shipment, String number, LocalDate deadline)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("shipmentId", shipment);
    body.put("kind", "T1");
    body.put("documentNo", number);
    body.put("departureOffice", "İstanbul");
    body.put("destinationOffice", "Münih");
    body.put("guarantee", Map.of("amount", "10000", "currency", "EUR"));
    body.put("issuedOn", TODAY.minusDays(3).toString());
    body.put("deadline", deadline.toString());
    return created(post(t, "/api/v1/customs/transits", body));
  }

  private String branch(String t) throws Exception {
    return created(
        post(
            t,
            "/api/v1/organization/branches",
            Map.of("code", "S" + System.nanoTime(), "name", "Şube")));
  }

  private String shipment(String t, String branch) throws Exception {
    return shipmentNode(t, branch).get("id").asText();
  }

  private JsonNode shipmentNode(String t, String branch) throws Exception {
    String customer =
        created(
            post(
                t,
                "/api/v1/finance/accounts",
                Map.of("code", "M" + System.nanoTime(), "name", "Müşteri", "type", "CUSTOMER")));
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer);
    body.put("branchId", branch);
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", "Münih");
    body.put("plannedPickup", START.toString());
    body.put("plannedDelivery", START.plus(2, ChronoUnit.DAYS).toString());
    body.put("currency", "TRY");
    body.put("manualNet", "1000");
    body.put("cargo", List.of(Map.of("description", "Yük", "weightKg", "100")));
    return body(post(t, "/api/v1/shipment/shipments", body).andExpect(status().isCreated()));
  }

  private ResultActions send(String t, MockHttpServletRequestBuilder request) throws Exception {
    return mvc.perform(request.with(asOwner(t)));
  }

  private ResultActions post(String t, String path, Object body) throws Exception {
    MockHttpServletRequestBuilder request = MockMvcRequestBuilders.post(path);
    if (body != null) {
      request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }
    return send(t, request);
  }

  private String created(ResultActions actions) throws Exception {
    return body(actions.andExpect(status().isCreated())).get("id").asText();
  }
}
