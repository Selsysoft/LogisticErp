package org.ece.blackrose.crm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * P9-B4 · Müşteri fiyat çarpanı (1.29): müşteri kartındaki işaretli yüzde (iskonto eksi, zam artı)
 * tarife fiyatına otomatik uygulanır; elle fiyat ve sözleşme fiyatı çarpandan etkilenmez.
 */
class CustomerPriceMultiplierIT extends AbstractIntegrationTest {

  private static final LocalDate TODAY = tenantToday();
  private static final Instant START =
      Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

  @Test
  void discountAppliesToTariffSuggestionInPricingQuoteAndShipment() throws Exception {
    String t = newTenant("cpm-dsc");
    String customer = customer(t, "M1");
    String tariff = tariff(t, "GENEL", null, "10");
    routeLine(t, tariff, "A", "B", "1000");

    // Çarpan yokken öneri = tarife.
    JsonNode plain = calculate(t, customer);
    assertThat(plain.get("tariffPrice").decimalValue()).isEqualByComparingTo("1100");
    assertThat(plain.get("priceMultiplier").decimalValue()).isEqualByComparingTo("1");
    assertThat(plain.get("suggestedPrice").decimalValue()).isEqualByComparingTo("1100");

    JsonNode saved = body(adjust(t, customer, "-5").andExpect(status().isOk()));
    assertThat(saved.get("priceAdjustmentPercent").decimalValue()).isEqualByComparingTo("-5");
    assertThat(
            body(send(t, get("/api/v1/crm/customers/" + customer)))
                .get("priceAdjustmentPercent")
                .decimalValue())
        .isEqualByComparingTo("-5");

    JsonNode price = calculate(t, customer);
    assertThat(price.get("tariffPrice").decimalValue()).isEqualByComparingTo("1100");
    assertThat(price.get("priceMultiplier").decimalValue()).isEqualByComparingTo("0.95");
    assertThat(price.get("suggestedPrice").decimalValue()).isEqualByComparingTo("1045");
    assertThat(price.get("net").decimalValue()).isEqualByComparingTo("1045");
    assertThat(component(price, "CUSTOMER_ADJUSTMENT").get("amount").decimalValue())
        .isEqualByComparingTo("-55");
    assertThat(component(price, "CUSTOMER_ADJUSTMENT").get("basis").asText()).isEqualTo("%-5");

    // Teklif: tarifeli satır çarpanlı, elle satır korunur.
    String quote = quote(t, customer, tariff);
    JsonNode lines =
        body(post(
                    t,
                    "/api/v1/crm/quotes/" + quote + "/lines",
                    Map.of("origin", "A", "destination", "B"))
                .andExpect(status().isCreated()))
            .get("lines");
    JsonNode quoted = lines.get(0).get("breakdown");
    assertThat(quoted.get("tariffPrice").decimalValue()).isEqualByComparingTo("1100");
    assertThat(quoted.get("priceMultiplier").decimalValue()).isEqualByComparingTo("0.95");
    assertThat(quoted.get("suggestedPrice").decimalValue()).isEqualByComparingTo("1045");
    assertThat(lines.get(0).get("net").decimalValue()).isEqualByComparingTo("1045");
    Map<String, Object> manualLine = new HashMap<>(Map.of("origin", "X", "destination", "Y"));
    manualLine.put("manualNet", "2000");
    JsonNode manual =
        body(post(t, "/api/v1/crm/quotes/" + quote + "/lines", manualLine)
                .andExpect(status().isCreated()))
            .get("lines")
            .get(1);
    assertThat(manual.get("net").decimalValue()).isEqualByComparingTo("2000");
    assertThat(manual.get("breakdown").get("priceMultiplier").isNull()).isTrue();
    assertThat(manual.get("breakdown").get("suggestedPrice").isNull()).isTrue();

    // Sefer: tarifeden öneri çarpanlı, elle fiyat korunur.
    String branch = anyBranch(t);
    JsonNode trip = shipment(t, customer, branch, null);
    assertThat(trip.get("breakdown").get("suggestedPrice").decimalValue())
        .isEqualByComparingTo("1045");
    assertThat(trip.get("breakdown").get("tariffPrice").decimalValue())
        .isEqualByComparingTo("1100");
    JsonNode manualTrip = shipment(t, customer, branch, "3000");
    assertThat(manualTrip.get("breakdown").get("net").decimalValue()).isEqualByComparingTo("3000");
    assertThat(manualTrip.get("breakdown").get("priceMultiplier").isNull()).isTrue();

    // Değişiklik günlüğü: alan, eski ve yeni değer.
    adjust(t, customer, null).andExpect(status().isOk());
    JsonNode log =
        body(
            send(t, get("/api/v1/crm/customers/" + customer + "/change-log"))
                .andExpect(status().isOk()));
    assertThat(log.size()).isEqualTo(2);
    assertThat(log.get(0).get("field").asText()).isEqualTo("priceAdjustmentPercent");
    assertThat(log.get(0).get("oldValue").isNull()).isTrue();
    assertThat(log.get(0).get("newValue").asText()).isEqualTo("-5");
    assertThat(log.get(1).get("oldValue").asText()).isEqualTo("-5");
    assertThat(log.get(1).get("newValue").isNull()).isTrue();
    // Aynı değer yeniden kaydedilince günlük satırı yazılmaz.
    adjust(t, customer, null).andExpect(status().isOk());
    assertThat(body(send(t, get("/api/v1/crm/customers/" + customer + "/change-log"))).size())
        .isEqualTo(2);
    assertThat(calculate(t, customer).get("net").decimalValue()).isEqualByComparingTo("1100");
  }

  @Test
  void surchargeRaisesSuggestionAndContractPriceWins() throws Exception {
    String t = newTenant("cpm-ctr");
    String customer = customer(t, "M1");
    String general = tariff(t, "GENEL", null, null);
    routeLine(t, general, "A", "B", "1000");
    String own = tariff(t, "OZEL", customer, null);
    routeLine(t, own, "A", "B", "800");
    adjust(t, customer, "10").andExpect(status().isOk());

    JsonNode raised = calculate(t, customer);
    assertThat(raised.get("source").asText()).isEqualTo("CUSTOMER");
    assertThat(raised.get("priceMultiplier").decimalValue()).isEqualByComparingTo("1.10");
    assertThat(raised.get("net").decimalValue()).isEqualByComparingTo("880");

    // Geçiş ücreti tarifeye ait değildir: çarpandan etkilenmez.
    Map<String, Object> withToll = priceRequest(customer);
    withToll.put("tollAmount", "100");
    JsonNode tolled =
        body(post(t, "/api/v1/crm/pricing/calculate", withToll).andExpect(status().isOk()));
    assertThat(tolled.get("suggestedPrice").decimalValue()).isEqualByComparingTo("880");
    assertThat(tolled.get("net").decimalValue()).isEqualByComparingTo("980");

    post(
            t,
            "/api/v1/crm/contracts",
            Map.of(
                "accountId",
                customer,
                "tariffId",
                own,
                "startDate",
                TODAY.toString(),
                "endDate",
                TODAY.plusDays(30).toString()))
        .andExpect(status().isCreated());
    JsonNode contract = calculate(t, customer);
    assertThat(contract.get("source").asText()).isEqualTo("CONTRACT");
    assertThat(contract.get("priceMultiplier").decimalValue()).isEqualByComparingTo("1");
    assertThat(contract.get("suggestedPrice").decimalValue()).isEqualByComparingTo("800");
    assertThat(contract.get("net").decimalValue()).isEqualByComparingTo("800");
    assertThat(contract.get("components").findValuesAsText("code"))
        .doesNotContain("CUSTOMER_ADJUSTMENT");
  }

  @Test
  void adjustmentIsValidatedProtectedAndMasked() throws Exception {
    String t = newTenant("cpm-sec");
    String customer = customer(t, "M1");
    String tariff = tariff(t, "GENEL", null, null);
    routeLine(t, tariff, "A", "B", "1000");

    adjust(t, customer, "-100").andExpect(status().isBadRequest());
    adjust(t, customer, "1000").andExpect(status().isBadRequest());
    adjust(t, customer, "1.234").andExpect(status().isBadRequest());
    adjust(t, UUID.randomUUID().toString(), "-5")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
    adjust(t, customer, "-5").andExpect(status().isOk());

    // Mali izni olmayan CRM kullanıcısı: çarpanı değiştiremez, göremez; öneri alanları boş.
    String token = user(t, "SATIS2", List.of("CRM_VIEW", "CRM_EDIT"));
    mvc.perform(
            json(put("/api/v1/crm/customers/" + customer + "/price-adjustment"), Map.of())
                .with(tenant(t))
                .with(bearer(token)))
        .andExpect(status().isForbidden());
    JsonNode seen =
        body(
            mvc.perform(
                    get("/api/v1/crm/customers/" + customer).with(tenant(t)).with(bearer(token)))
                .andExpect(status().isOk()));
    assertThat(seen.get("priceAdjustmentPercent").isNull()).isTrue();
    JsonNode price =
        body(
            mvc.perform(
                    json(
                            MockMvcRequestBuilders.post("/api/v1/crm/pricing/calculate"),
                            priceRequest(customer))
                        .with(tenant(t))
                        .with(bearer(token)))
                .andExpect(status().isOk()));
    assertThat(price.get("tariffPrice").isNull()).isTrue();
    assertThat(price.get("priceMultiplier").isNull()).isTrue();
    assertThat(price.get("suggestedPrice").isNull()).isTrue();
    // Günlükte mali değer gizli.
    JsonNode log =
        body(
            mvc.perform(
                    get("/api/v1/crm/customers/" + customer + "/change-log")
                        .with(tenant(t))
                        .with(bearer(token)))
                .andExpect(status().isOk()));
    assertThat(log.get(0).get("valueHidden").asBoolean()).isTrue();
    assertThat(log.get(0).get("newValue").isNull()).isTrue();

    // CRM izni olmayan: günlük 403.
    String outsider = user(t, "DISARI", List.of("FINANCIAL_VIEW"));
    mvc.perform(
            get("/api/v1/crm/customers/" + customer + "/change-log")
                .with(tenant(t))
                .with(bearer(outsider)))
        .andExpect(status().isForbidden());
    send(t, get("/api/v1/crm/customers/" + UUID.randomUUID() + "/change-log"))
        .andExpect(status().isNotFound());
  }

  // Yardımcılar

  private String newTenant(String code) throws Exception {
    createTenant(code);
    return code;
  }

  private ResultActions send(String t, MockHttpServletRequestBuilder request) throws Exception {
    return mvc.perform(request.with(asOwner(t)));
  }

  private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body)
      throws Exception {
    return request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
  }

  private ResultActions post(String t, String path, Object body) throws Exception {
    return send(t, json(MockMvcRequestBuilders.post(path), body));
  }

  private String created(ResultActions actions) throws Exception {
    return body(actions.andExpect(status().isCreated())).get("id").asText();
  }

  private ResultActions adjust(String t, String customer, String percent) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("percent", percent);
    return send(t, json(put("/api/v1/crm/customers/" + customer + "/price-adjustment"), body));
  }

  private String customer(String t, String code) throws Exception {
    return created(
        post(
            t,
            "/api/v1/crm/customers",
            Map.of("code", code, "name", code + " A.Ş.", "type", "CUSTOMER")));
  }

  private String tariff(String t, String code, String account, String fuel) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("code", code);
    body.put("name", code);
    body.put("currency", "TRY");
    body.put("validFrom", TODAY.minusDays(10).toString());
    body.put("active", true);
    body.put("accountId", account);
    body.put("fuelSurchargePercent", fuel);
    return created(post(t, "/api/v1/crm/tariffs", body));
  }

  private void routeLine(String t, String tariff, String origin, String destination, String price)
      throws Exception {
    post(
            t,
            "/api/v1/crm/tariffs/" + tariff + "/lines",
            Map.of(
                "kind",
                "ROUTE",
                "origin",
                origin,
                "destination",
                destination,
                "unit",
                "TRIP",
                "unitPrice",
                price))
        .andExpect(status().isCreated());
  }

  private static Map<String, Object> priceRequest(String account) {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", account);
    body.put("date", TODAY.toString());
    body.put("origin", "A");
    body.put("destination", "B");
    return body;
  }

  private JsonNode calculate(String t, String account) throws Exception {
    return body(
        post(t, "/api/v1/crm/pricing/calculate", priceRequest(account)).andExpect(status().isOk()));
  }

  private static JsonNode component(JsonNode price, String code) {
    for (JsonNode component : price.get("components")) {
      if (code.equals(component.get("code").asText())) {
        return component;
      }
    }
    throw new AssertionError("Bileşen yok: " + code);
  }

  private String quote(String t, String account, String tariff) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", account);
    body.put("tariffId", tariff);
    body.put("currency", "TRY");
    body.put("validUntil", TODAY.plusDays(30).toString());
    return created(post(t, "/api/v1/crm/quotes", body));
  }

  private JsonNode shipment(String t, String account, String branch, String manualNet)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", account);
    body.put("branchId", branch);
    body.put("origin", "A");
    body.put("destination", "B");
    body.put("plannedPickup", START.toString());
    body.put("plannedDelivery", START.plus(1, ChronoUnit.DAYS).toString());
    body.put("currency", "TRY");
    if (manualNet != null) {
      body.put("manualNet", manualNet);
    }
    return body(post(t, "/api/v1/shipment/shipments", body).andExpect(status().isCreated()));
  }

  private String user(String t, String roleCode, List<String> permissions) throws Exception {
    String role =
        created(
            post(
                t,
                "/api/v1/identity/roles",
                Map.of(
                    "code", roleCode,
                    "name", roleCode,
                    "priority", 5,
                    "landingPath", "/crm",
                    "permissions", permissions)));
    String email = roleCode.toLowerCase() + "@" + t + ".test";
    post(
            t,
            "/api/v1/identity/users",
            Map.of("email", email, "fullName", "Test", "roleIds", List.of(role)))
        .andExpect(status().isCreated());
    return acceptInviteAndLogin(t, email);
  }
}
