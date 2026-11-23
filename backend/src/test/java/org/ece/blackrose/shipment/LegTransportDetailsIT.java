package org.ece.blackrose.shipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * P6-B4 (DA-1 1.38): etap taşıma bilgileri (konteyner, konşimento, takip, kantar, palet/koli,
 * ikinci nakliye) isteğe bağlıdır; taşıma şekli sefer listesinde süzgeçtir; ikinci nakliye bedeli
 * mali maskededir ve cariye yazılmaz.
 */
class LegTransportDetailsIT extends AbstractIntegrationTest {

  private static final String LIST = "/api/v1/shipment/shipments";
  private static final String FACETS = LIST + "/facets";
  private static final Instant DAY1 =
      Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);

  private static Map<String, Object> details() {
    Map<String, Object> d = new HashMap<>();
    d.put("transportMode", "SEA");
    d.put("containerNo", "MSKU1234567");
    d.put("containerType", "40HC");
    d.put("billOfLadingType", "ORIGINAL");
    d.put("insuranceType", "ALL_RISK");
    d.put("trackingNo", "TRK-9");
    d.put("trackingCompany", "Maersk");
    d.put("trackingUrl", "https://track.example.com/TRK-9");
    d.put("batchNo", "B-77");
    d.put("deliveryNo", "D-5");
    d.put("emptyWeightKg", "14000.5");
    d.put("emptyWeighedAt", DAY1.toString());
    d.put("fullWeightKg", "38000");
    d.put("fullWeighedAt", DAY1.plus(1, ChronoUnit.HOURS).toString());
    d.put("palletCount", 24);
    d.put("boxCount", 480);
    d.put("netKg", "23000");
    d.put("grossKg", "23500");
    d.put("secondCarrierName", "Ege Denizcilik");
    d.put("secondCarrierAmount", Map.of("amount", "1250.50", "currency", "USD"));
    d.put("vesselDepartureDate", DAY1.atZone(TENANT_ZONE).toLocalDate().toString());
    return d;
  }

  @Test
  void emptyLegSavesAndDetailsRoundTripWithMaskedSecondCarrierAmount() throws Exception {
    String t = "ltd-roundtrip";
    createTenant(t);
    String shipment = shipment(t);
    String leg = legOf(t, shipment);

    JsonNode before = leg(t, shipment);
    assertThat(before.get("transportMode").asText()).isEqualTo("ROAD");
    assertThat(before.get("containerNo").isNull()).isTrue();

    // Boş gövde de geçer (tümü isteğe bağlı) ve taşıma şeklini korur.
    sendJson(t, null, put("/api/v1/shipment/legs/" + leg + "/transport"), Map.of())
        .andExpect(status().isOk());

    JsonNode saved =
        body(
            sendJson(t, null, put("/api/v1/shipment/legs/" + leg + "/transport"), details())
                .andExpect(status().isOk()));
    assertThat(saved.get("transportMode").asText()).isEqualTo("SEA");
    assertThat(saved.get("containerNo").asText()).isEqualTo("MSKU1234567");
    assertThat(saved.get("trackingUrl").asText()).isEqualTo("https://track.example.com/TRK-9");
    assertThat(saved.get("palletCount").asInt()).isEqualTo(24);
    assertThat(saved.get("secondCarrierAmount").get("currency").asText()).isEqualTo("USD");
    JsonNode detail = leg(t, shipment);
    assertThat(detail.get("fullWeightKg").decimalValue()).isEqualByComparingTo("38000");
    assertThat(detail.get("vesselDepartureDate").asText()).isNotBlank();

    // Mali izni olmayan kullanıcı tutarı görmez, diğer alanları görür.
    String viewer = userWith(t, List.of("SHIPMENT_VIEW"));
    JsonNode masked =
        body(send(t, viewer, get(LIST + "/" + shipment)).andExpect(status().isOk()))
            .get("legs")
            .get(0);
    assertThat(masked.get("secondCarrierAmount").isNull()).isTrue();
    assertThat(masked.get("secondCarrierName").asText()).isEqualTo("Ege Denizcilik");

    // Mali izni olmayan sevkçi takip numarasını düzeltince maskeli bedel silinmez.
    String dispatcher = userWith(t, List.of("SHIPMENT_VIEW", "SHIPMENT_DISPATCH"));
    Map<String, Object> edit = details();
    edit.remove("secondCarrierAmount");
    edit.put("trackingNo", "TRK-10");
    JsonNode edited =
        body(
            sendJson(t, dispatcher, put("/api/v1/shipment/legs/" + leg + "/transport"), edit)
                .andExpect(status().isOk()));
    assertThat(edited.get("secondCarrierAmount").isNull()).isTrue();
    JsonNode kept = leg(t, shipment);
    assertThat(kept.get("trackingNo").asText()).isEqualTo("TRK-10");
    assertThat(new java.math.BigDecimal(kept.get("secondCarrierAmount").get("amount").asText()))
        .isEqualByComparingTo("1250.50");
    assertThat(kept.get("secondCarrierAmount").get("currency").asText()).isEqualTo("USD");

    // Yalnız bilgi: ikinci nakliye bedeli için gider/cari satırı oluşmaz.
    JsonNode costs = body(send(t, null, get(LIST + "/" + shipment + "/costs")));
    assertThat(costs.toString()).doesNotContain("Ege Denizcilik");
  }

  @Test
  void addLegAcceptsOptionalTransportAndValidationRejectsBadValues() throws Exception {
    String t = "ltd-valid";
    createTenant(t);
    String shipment = shipment(t);
    String leg = legOf(t, shipment);
    String url = "/api/v1/shipment/legs/" + leg + "/transport";

    Map<String, Object> negative = new HashMap<>();
    negative.put("netKg", "-1");
    sendJson(t, null, put(url), negative).andExpect(status().isBadRequest());
    sendJson(t, null, put(url), Map.of("palletCount", -3)).andExpect(status().isBadRequest());
    sendJson(t, null, put(url), Map.of("trackingUrl", "ftp://x.example.com"))
        .andExpect(status().isBadRequest());
    sendJson(t, null, put(url), Map.of("trackingUrl", "javascript:alert(1)"))
        .andExpect(status().isBadRequest());
    sendJson(t, null, put(url), Map.of("containerNo", "x".repeat(31)))
        .andExpect(status().isBadRequest());
    sendJson(t, null, put(url), Map.of("transportMode", "TELEPORT"))
        .andExpect(status().isBadRequest());
    sendJson(
            t,
            null,
            put(url),
            Map.of("secondCarrierAmount", Map.of("amount", "-5", "currency", "TRY")))
        .andExpect(status().isBadRequest());
    // Dolu kantar boştan hafif olamaz.
    sendJson(t, null, put(url), Map.of("emptyWeightKg", "500", "fullWeightKg", "400"))
        .andExpect(status().is4xxClientError());

    // Etap eklerken taşıma bilgisi de verilebilir; verilmezse varsayılan karayolu.
    Map<String, Object> add = new HashMap<>();
    add.put("origin", "Mersin");
    add.put("destination", "Hamburg");
    add.put("plannedStart", DAY1.plus(2, ChronoUnit.DAYS).toString());
    add.put("plannedEnd", DAY1.plus(5, ChronoUnit.DAYS).toString());
    add.put("transport", Map.of("transportMode", "AIR", "batchNo", "B-1"));
    JsonNode added =
        body(
            sendJson(t, null, post(LIST + "/" + shipment + "/legs"), add)
                .andExpect(status().isCreated()));
    assertThat(added.get("transportMode").asText()).isEqualTo("AIR");
    assertThat(added.get("batchNo").asText()).isEqualTo("B-1");
    add.remove("transport");
    JsonNode plain =
        body(
            sendJson(t, null, post(LIST + "/" + shipment + "/legs"), add)
                .andExpect(status().isCreated()));
    assertThat(plain.get("transportMode").asText()).isEqualTo("ROAD");
  }

  @Test
  void transportUpdateNeedsDispatchPermissionAndBranchScope() throws Exception {
    String t = "ltd-perm";
    createTenant(t);
    String shipment = shipment(t);
    String leg = legOf(t, shipment);
    String viewer = userWith(t, List.of("SHIPMENT_VIEW"));
    sendJson(t, viewer, put("/api/v1/shipment/legs/" + leg + "/transport"), details())
        .andExpect(status().isForbidden());
    sendJson(
            t,
            null,
            put("/api/v1/shipment/legs/00000000-0000-0000-0000-000000000000/transport"),
            details())
        .andExpect(status().isNotFound());
  }

  @Test
  void transportModeFilterAndFacetCountOnShipmentList() throws Exception {
    String t = "ltd-filter";
    createTenant(t);
    String road = shipment(t);
    String sea = shipment(t);
    String air = shipment(t);
    putMode(t, legOf(t, sea), "SEA");
    putMode(t, legOf(t, air), "AIR");

    assertThat(ids(t, "transportMode=SEA")).containsExactly(sea);
    assertThat(ids(t, "transportMode=SEA&transportMode=AIR")).containsExactlyInAnyOrder(sea, air);
    assertThat(ids(t, "transportMode=ROAD")).containsExactly(road);
    assertThat(ids(t, "")).containsExactlyInAnyOrder(road, sea, air);
    sendJson(t, null, put("/api/v1/shipment/legs/" + legOf(t, sea) + "/transport"), Map.of())
        .andExpect(status().isOk());
    send(t, null, get(LIST + "?transportMode=TELEPORT")).andExpect(status().isBadRequest());

    JsonNode facets =
        body(send(t, null, get(FACETS + "?transportMode=SEA")).andExpect(status().isOk()));
    JsonNode modes = null;
    for (JsonNode f : facets) {
      if ("transportMode".equals(f.get("field").asText())) {
        modes = f.get("values");
      }
    }
    assertThat(modes).isNotNull();
    // Kaskad: kendi süzgeci hariç sayılır; üç tür de listelenir.
    assertThat(modes.findValuesAsText("value")).containsExactlyInAnyOrder("ROAD", "SEA", "AIR");
    for (JsonNode m : modes) {
      assertThat(m.get("count").asLong()).isEqualTo(1);
    }
  }

  // --- yardımcılar

  private List<String> ids(String t, String query) throws Exception {
    return body(send(t, null, get(LIST + "?size=50&" + query)).andExpect(status().isOk()))
        .get("content")
        .findValuesAsText("id");
  }

  private void putMode(String t, String leg, String mode) throws Exception {
    sendJson(
            t,
            null,
            put("/api/v1/shipment/legs/" + leg + "/transport"),
            Map.of("transportMode", mode))
        .andExpect(status().isOk());
  }

  private String legOf(String t, String shipment) throws Exception {
    return leg(t, shipment).get("id").asText();
  }

  private JsonNode leg(String t, String shipment) throws Exception {
    return body(send(t, null, get(LIST + "/" + shipment)).andExpect(status().isOk()))
        .get("legs")
        .get(0);
  }

  private String shipment(String t) throws Exception {
    String customer = accountOf(t);
    String branch = branchOf(t);
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer);
    body.put("branchId", branch);
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", DAY1.toString());
    body.put("plannedDelivery", DAY1.plus(1, ChronoUnit.DAYS).toString());
    body.put("currency", "TRY");
    body.put("manualNet", "1000");
    return created(sendJson(t, null, post(LIST), body));
  }

  private final Map<String, String> accounts = new HashMap<>();
  private final Map<String, String> branches = new HashMap<>();

  private String accountOf(String t) throws Exception {
    String existing = accounts.get(t);
    if (existing != null) {
      return existing;
    }
    String id =
        created(
            sendJson(
                t,
                null,
                post("/api/v1/finance/accounts"),
                Map.of("code", "M1", "name", "Müşteri", "type", "CUSTOMER")));
    accounts.put(t, id);
    return id;
  }

  private String branchOf(String t) throws Exception {
    String existing = branches.get(t);
    if (existing != null) {
      return existing;
    }
    String id =
        created(
            sendJson(
                t,
                null,
                post("/api/v1/organization/branches"),
                Map.of("code", "S" + System.nanoTime(), "name", "Şube")));
    branches.put(t, id);
    return id;
  }

  private String userWith(String t, List<String> permissions) throws Exception {
    String code = "R" + System.nanoTime();
    String role =
        created(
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
            Map.of("email", email, "fullName", "Kullanıcı", "roleIds", List.of(role)))
        .andExpect(status().isCreated());
    return acceptInviteAndLogin(t, email);
  }

  private String created(ResultActions actions) throws Exception {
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
