package org.ece.blackrose.shipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.SettlementTestSupport;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * P6-B8 (11.19): taşeron yakıt/nakit avansı etaba bağlanır. Nakit avans taşeron carisine borç ve
 * fona tek çıkış yazar; yakıt avansı istasyon carisine alacak yazar (fon hareketi yok). Hakediş
 * (taşeron gideri onayı) açık avansı mahsup eder; sefer iptalinde avans açıkta kalır ve uyarır.
 */
class SubcontractAdvanceIT extends SettlementTestSupport {

  private static final String SHIPMENT = "/api/v1/shipment";
  private static final String REPORT = "/api/v1/reports/completeness";

  private record Trip(String id, String leg, UUID carrier, String subcontractCost) {}

  @Test
  void nakitAvansTaseronBorcuVeTekFonHareketiYakitAvansiIstasyonAlacagi() throws Exception {
    World w = world("sca1");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    Trip trip = trip(w, customer);

    JsonNode cash =
        body(create(w, null, trip.leg(), cash(w.fundA1(), "150"), "sca-k1").andExpect(created()));
    assertThat(cash.get("status").asText()).isEqualTo("OPEN");
    assertThat(cash.get("kind").asText()).isEqualTo("CASH");
    assertThat(cash.get("settlementId").isNull()).isFalse();
    assertThat(new BigDecimal(cash.get("money").get("amount").asText()))
        .isEqualByComparingTo("150");
    // Çift gönderim: aynı anahtar aynı kaydı döner, ikinci hareket yok.
    JsonNode again =
        body(create(w, null, trip.leg(), cash(w.fundA1(), "150"), "sca-k1").andExpect(created()));
    assertThat(again.get("id").asText()).isEqualTo(cash.get("id").asText());
    assertThat(accountNet(w, trip.carrier())).isEqualByComparingTo("150");
    assertThat(fundNet(w, w.fundA1())).isEqualByComparingTo("-150");
    assertThat(
            count(
                w,
                "select count(*) from %s.fund_transaction where fund_account_id = ?::uuid",
                w.fundA1()))
        .isEqualTo(1);
    assertThat(count(w, "select count(*) from %s.subcontract_advance")).isEqualTo(1);
    // R-BE ORTA-1: avans ödemesi finans ekranından düzeltilemez (avans eski kayda bağlı kalırdı).
    expect(
        correct(
            w,
            null,
            cash.get("settlementId").asText(),
            null,
            body("CASH", trip.carrier(), w.a1(), w.fundA1(), "90"),
            null),
        409,
        "SETTLEMENT_SOURCE_MANAGED");
    assertThat(fundNet(w, w.fundA1())).isEqualByComparingTo("-150");
    // Anahtar başka etapta kullanılamaz.
    Trip other = trip(w, customer);
    expect(
        create(w, null, other.leg(), cash(w.fundA1(), "150"), "sca-k1"),
        422,
        "IDEMPOTENCY_KEY_REUSED");

    // Yakıt: istasyon alacak, taşeron borç, fon hareketi yok.
    UUID station = account(w, AccountType.SUPPLIER, null);
    JsonNode fuel =
        body(create(w, null, trip.leg(), fuel(station, "100"), null).andExpect(created()));
    assertThat(fuel.get("stationName").asText()).startsWith("Cari ");
    assertThat(accountNet(w, trip.carrier())).isEqualByComparingTo("250");
    assertThat(accountNet(w, station)).isEqualByComparingTo("-100");
    assertThat(fundNet(w, w.fundA1())).isEqualByComparingTo("-150");

    JsonNode list = list(w, null, trip.leg());
    assertThat(list.get("advances")).hasSize(2);
    assertThat(list.get("warnings")).isEmpty();

    // Doğrulama: nakitte fon zorunlu, yakıtta istasyon taşeron olamaz, tür zorunlu.
    expect(create(w, null, trip.leg(), cash(null, "10"), null), 400, "ADVANCE_SOURCE_INVALID");
    expect(
        create(w, null, trip.leg(), fuel(trip.carrier(), "10"), null), 422, "STATION_IS_CARRIER");
    // R-SEC ORTA-2: istasyon carisi kullanıcı girişli yol kurallarıyla okunur. Pasif kart 422;
    // personel carisi FINANCE_EMPLOYEE_VIEW izni olmayana 404.
    UUID passive = account(w, AccountType.SUPPLIER, null);
    jdbc.update(
        "update \"%s\".account set active = false where id = ?".formatted(w.schema()), passive);
    expect(create(w, null, trip.leg(), fuel(passive, "10"), null), 422, "ACCOUNT_INACTIVE");
    UUID employee = account(w, AccountType.EMPLOYEE, null);
    jdbc.update(
        ("delete from \"%s\".role_permission where permission = 'FINANCE_EMPLOYEE_VIEW' and"
                + " role_id = (select id from \"%s\".role where code = 'FINANCE')")
            .formatted(w.schema(), w.schema()));
    String noEmployee = userWithRole(w, "fin-ne", "FINANCE");
    expect(create(w, noEmployee, trip.leg(), fuel(employee, "10"), null), 404, "ACCOUNT_NOT_FOUND");
    Map<String, Object> noKind = cash(w.fundA1(), "10");
    noKind.remove("kind");
    create(w, null, trip.leg(), noKind, null).andExpect(status().isBadRequest());
    expect(create(w, null, trip.leg(), cash(w.fundA1(), "0"), null), 400, "AMOUNT_INVALID");
    expect(
        create(w, null, UUID.randomUUID().toString(), cash(w.fundA1(), "10"), null),
        404,
        "LEG_NOT_FOUND");
  }

  @Test
  void hakedisOnaylanincaAvansMahsupEdilirBakiyeDogru() throws Exception {
    World w = world("sca2");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    Trip trip = trip(w, customer);
    String advance =
        body(create(w, null, trip.leg(), cash(w.fundA1(), "150"), null).andExpect(created()))
            .get("id")
            .asText();

    // Hakediş: 400 TL taşeron gideri onaylanır; plan 400 − 150 = 250, bakiye −250.
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/costs/" + trip.subcontractCost() + "/approve"),
            Map.of("date", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()))
        .andExpect(status().isOk());
    assertThat(planAmounts(w, trip.carrier())).containsExactly(new BigDecimal("250.0000"));
    assertThat(accountNet(w, trip.carrier())).isEqualByComparingTo("-250");
    JsonNode row = list(w, null, trip.leg()).get("advances").get(0);
    assertThat(row.get("status").asText()).isEqualTo("OFFSET");
    assertThat(row.get("offsetCostId").asText()).isEqualTo(trip.subcontractCost());
    // Mahsup edilmiş avans ters çevrilmez.
    expect(reverseAdvance(w, null, advance), 409, "ADVANCE_OFFSET");
    // Finans ekranından da ters çevrilmez: hakediş planı avans kadar eksik kalırdı.
    expect(
        sendJson(
            w.t(),
            null,
            post("/api/v1/finance/settlements/" + row.get("settlementId").asText() + "/reverse"),
            Map.of("date", TODAY.toString(), "description", "Hatalı")),
        409,
        "SETTLEMENT_SOURCE_MANAGED");
  }

  @Test
  void farkliParaBirimindekiAvansMahsupEdilmezVeUyarir() throws Exception {
    World w = world("sca5");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    Trip trip = trip(w, customer);
    UUID station = account(w, AccountType.SUPPLIER, null);
    Map<String, Object> usd = fuel(station, "10");
    usd.put("money", Map.of("amount", "10", "currency", "USD"));
    usd.put("exchangeRate", "35");
    create(w, null, trip.leg(), usd, null).andExpect(created());
    assertThat(missingCodes(w, trip.id())).doesNotContain("SUBCONTRACT_ADVANCE_OPEN");

    // TL hakediş yazılır; USD avans mahsup edilemez, açıkta kalır ve uyarır.
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/costs/" + trip.subcontractCost() + "/approve"),
            Map.of("date", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()))
        .andExpect(status().isOk());
    assertThat(list(w, null, trip.leg()).get("advances").get(0).get("status").asText())
        .isEqualTo("OPEN");
    assertThat(missingCodes(w, trip.id())).contains("SUBCONTRACT_ADVANCE_OPEN");
  }

  @Test
  void seferIptalindeAvansAciktaKalirVeUyarir() throws Exception {
    World w = world("sca3");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    Trip trip = trip(w, customer);
    UUID station = account(w, AccountType.SUPPLIER, null);
    create(w, null, trip.leg(), fuel(station, "80"), null).andExpect(created());
    assertThat(missingCodes(w, trip.id())).doesNotContain("SUBCONTRACT_ADVANCE_OPEN");

    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/shipments/" + trip.id() + "/status"),
            Map.of("status", "CANCELLED"))
        .andExpect(status().isOk());

    JsonNode list = list(w, null, trip.leg());
    assertThat(list.get("advances").get(0).get("status").asText()).isEqualTo("OPEN");
    assertThat(list.get("warnings")).hasSize(1);
    assertThat(list.get("warnings").get(0).asText()).contains("sefer iptal edildi");
    assertThat(accountNet(w, trip.carrier())).isEqualByComparingTo("80");
    assertThat(missingCodes(w, trip.id())).contains("SUBCONTRACT_ADVANCE_OPEN");
    // İptal edilmiş sefere yeni avans verilmez.
    expect(create(w, null, trip.leg(), fuel(station, "10"), null), 409, "SHIPMENT_CANCELLED");
  }

  @Test
  void tersKayitYetkiVeKapsam() throws Exception {
    World w = world("sca4");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    Trip trip = trip(w, customer);
    UUID station = account(w, AccountType.SUPPLIER, null);
    String cash =
        body(create(w, null, trip.leg(), cash(w.fundA1(), "150"), null).andExpect(created()))
            .get("id")
            .asText();
    String fuel =
        body(create(w, null, trip.leg(), fuel(station, "100"), null).andExpect(created()))
            .get("id")
            .asText();

    expect(
        sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/subcontract-advances/" + cash + "/reverse"),
            Map.of("date", TODAY.minusDays(1).toString(), "reason", "Hatalı")),
        422,
        "REVERSE_DATE_INVALID");
    JsonNode reversed = body(reverseAdvance(w, null, cash).andExpect(status().isOk()));
    assertThat(reversed.get("status").asText()).isEqualTo("REVERSED");
    body(reverseAdvance(w, null, fuel).andExpect(status().isOk()));
    // Tekrar çağrı olduğu gibi döner.
    reverseAdvance(w, null, cash).andExpect(status().isOk());
    assertThat(accountNet(w, trip.carrier())).isEqualByComparingTo("0");
    assertThat(accountNet(w, station)).isEqualByComparingTo("0");
    assertThat(fundNet(w, w.fundA1())).isEqualByComparingTo("0");
    expect(
        reverseAdvance(w, null, UUID.randomUUID().toString()),
        404,
        "SUBCONTRACT_ADVANCE_NOT_FOUND");

    // Ödeme izni olmayan rol 403.
    String warehouse = userWithRole(w, "depo", "WAREHOUSE");
    create(w, warehouse, trip.leg(), cash(w.fundA1(), "10"), null)
        .andExpect(status().isForbidden());
    reverseAdvance(w, warehouse, cash).andExpect(status().isForbidden());

    // LIMITED: A2 kullanıcısı A1 seferinin etabına avans veremez.
    String limited = limitedUser(w, "fin2", "FINANCE", List.of(w.a2()));
    expect(
        create(w, limited, trip.leg(), cash(w.fundA2(), "10"), null), 403, "BRANCH_OUT_OF_SCOPE");

    // FINANCIAL_VIEW yoksa tutar maskelenir.
    jdbc.update(
        ("delete from \"%s\".role_permission where permission = 'FINANCIAL_VIEW' and role_id ="
                + " (select id from \"%s\".role where code = 'FINANCE')")
            .formatted(w.schema(), w.schema()));
    String finance = userWithRole(w, "fin3", "FINANCE");
    JsonNode masked = list(w, finance, trip.leg());
    assertThat(masked.get("advances").get(0).get("money").isNull()).isTrue();
  }

  // --- yardımcılar

  private static Map<String, Object> cash(String fund, String amount) {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", "CASH");
    if (fund != null) {
      body.put("fundAccountId", fund);
    }
    body.put("money", Map.of("amount", amount, "currency", "TRY"));
    body.put("date", TODAY.toString());
    body.put("description", "Yol avansı");
    return body;
  }

  private static Map<String, Object> fuel(UUID station, String amount) {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", "FUEL");
    body.put("stationAccountId", station.toString());
    body.put("money", Map.of("amount", amount, "currency", "TRY"));
    body.put("date", TODAY.toString());
    return body;
  }

  private static org.springframework.test.web.servlet.ResultMatcher created() {
    return status().isCreated();
  }

  private ResultActions create(
      World w, String token, String leg, Map<String, Object> body, String key) throws Exception {
    MockHttpServletRequestBuilder request =
        post(SHIPMENT + "/legs/" + leg + "/subcontract-advances");
    if (key != null) {
      request.header("Idempotency-Key", key);
    }
    return sendJson(w.t(), token, request, body);
  }

  private ResultActions reverseAdvance(World w, String token, String id) throws Exception {
    return sendJson(
        w.t(),
        token,
        post(SHIPMENT + "/subcontract-advances/" + id + "/reverse"),
        Map.of("date", TODAY.toString(), "reason", "Hatalı giriş"));
  }

  private JsonNode list(World w, String token, String leg) throws Exception {
    return body(
        send(w.t(), token, get(SHIPMENT + "/legs/" + leg + "/subcontract-advances"))
            .andExpect(status().isOk()));
  }

  private String missingCodes(World w, String shipmentId) throws Exception {
    JsonNode report =
        body(
            send(w.t(), null, get(REPORT + "?subject=SHIPMENT&size=200"))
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

  private List<BigDecimal> planAmounts(World w, UUID account) {
    return jdbc.queryForList(
        "select amount from \"%s\".payment_plan where account_id = ? and deleted = false"
            .formatted(w.schema()),
        BigDecimal.class,
        account);
  }

  /** Taşerona verilmiş (400 TL) etaplı sefer; taşeron gideri OPEN. */
  private Trip trip(World w, UUID customer) throws Exception {
    Instant start = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer.toString());
    body.put("branchId", w.a1());
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", start.toString());
    body.put("plannedDelivery", start.plus(2, ChronoUnit.DAYS).toString());
    body.put("manualNet", "1000");
    body.put("currency", "TRY");
    body.put("cargo", List.of(Map.of("description", "Kumaş", "weightKg", "500")));
    JsonNode shipment =
        body(
            sendJson(w.t(), null, post(SHIPMENT + "/shipments"), body)
                .andExpect(status().isCreated()));
    String id = shipment.get("id").asText();
    String leg = shipment.get("legs").get(0).get("id").asText();
    UUID carrier = account(w, AccountType.CARRIER, null);
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/legs/" + leg + "/assign"),
            Map.of(
                "carrierAccountId",
                carrier.toString(),
                "carrierCost",
                Map.of("amount", "400", "currency", "TRY")))
        .andExpect(status().isOk());
    String subcontract = null;
    for (JsonNode cost : body(send(w.t(), null, get(SHIPMENT + "/shipments/" + id + "/costs")))) {
      if ("SUBCONTRACTOR".equals(cost.get("kind").asText())) {
        subcontract = cost.get("id").asText();
      }
    }
    return new Trip(id, leg, carrier, subcontract);
  }
}
