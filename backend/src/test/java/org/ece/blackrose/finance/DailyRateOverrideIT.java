package org.ece.blackrose.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.service.RateSource;
import org.ece.blackrose.finance.service.RateSource.FetchedRate;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

/**
 * P5-B2 (DA 1.21, 1.32): günlük elle kur tek çözümleyicide önceliklidir, yoksa TCMB (sahte kaynak);
 * gider giriş anındaki kuru ve kaynağını saklar; sonradan değişen günlük kur eski kaydı
 * değiştirmez; sefer kârı ile cari hareketi aynı saklı kuru kullanır; elle kur denetime yazılır.
 */
class DailyRateOverrideIT extends SettlementTestSupport {

  private static final String DAILY = FINANCE + "/exchange-rates/daily";
  private static final String SHIPMENT = "/api/v1/shipment";
  // Başka testlerin kullanmadığı para birimi (kur tablosu kiracılar arası ortaktır).
  private static final String CUR = "SAR";
  private static final Instant START =
      Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
  private static final Instant END = START.plus(2, ChronoUnit.DAYS);

  @MockitoBean RateSource rateSource;

  @Test
  void elleKurOncelikliYoksaTcmbGiderSakliKuruKorurDenetimVeYetki() throws Exception {
    World w = world("dro");
    // (2) Elle kur yokken TCMB (sahte kaynak).
    // DA 11.21: TCMB satış kuru saklanır ve yalnız bilgi olarak görünür; etkin kur alıştır.
    when(rateSource.fetchLatest())
        .thenReturn(List.of(new FetchedRate(CUR, TODAY, bd("10"), bd("10.5"))));
    send(w.t(), null, post(FINANCE + "/exchange-rates/refresh")).andExpect(status().isAccepted());
    JsonNode before = body(daily(w, null).andExpect(status().isOk()));
    assertThat(before.get("tcmbRate").decimalValue()).isEqualByComparingTo("10");
    assertThat(before.get("tcmbSellingRate").decimalValue()).isEqualByComparingTo("10.5");
    JsonNode listed = null;
    for (JsonNode rate :
        body(
            send(w.t(), null, get(FINANCE + "/exchange-rates").param("date", TODAY.toString()))
                .andExpect(status().isOk()))) {
      if (CUR.equals(rate.get("currency").asText())) {
        listed = rate;
      }
    }
    assertThat(listed).isNotNull();
    assertThat(listed.get("rate").decimalValue()).isEqualByComparingTo("10");
    assertThat(listed.get("sellingRate").decimalValue()).isEqualByComparingTo("10.5");
    assertThat(before.get("overrideRate").isNull()).isTrue();
    assertThat(before.get("effectiveRate").decimalValue()).isEqualByComparingTo("10");
    assertThat(before.get("effectiveSource").asText()).isEqualTo("TCMB");

    UUID supplier = account(w, AccountType.SUPPLIER, null);
    String vehicle = vehicle(w, "34DRO01");
    String tcmb = vehicleExpense(w, vehicle, supplier, "100", null);
    assertStored(w, "vehicle_expense", tcmb, "1000", "10", "TCMB");

    // (1) Elle günlük kur girilince o tarihli yeni gider onu kullanır.
    JsonNode set = body(setDaily(w, null, "12").andExpect(status().isOk()));
    assertThat(set.get("overrideRate").decimalValue()).isEqualByComparingTo("12");
    assertThat(set.get("effectiveSource").asText()).isEqualTo("DAILY_OVERRIDE");
    assertThat(set.get("setBy").asText()).isEqualTo(ownerEmail(w.t()));
    assertThat(set.get("setAt").isNull()).isFalse();
    String override = vehicleExpense(w, vehicle, supplier, "100", null);
    assertStored(w, "vehicle_expense", override, "1200", "12", "DAILY_OVERRIDE");
    assertThat(ledgerTl(w, "VEHICLE_EXPENSE", override)).isEqualByComparingTo("1200");

    // Satırda verilen kur (MANUAL_LINE) her şeyden önceliklidir.
    String manual = vehicleExpense(w, vehicle, supplier, "100", "11");
    assertStored(w, "vehicle_expense", manual, "1100", "11", "MANUAL_LINE");

    // (3) Kur değişti: önceki giderlerin TL karşılığı aynı kalır.
    setDaily(w, null, "13").andExpect(status().isOk());
    assertThat(body(daily(w, null)).get("overrideRate").decimalValue()).isEqualByComparingTo("13");
    assertStored(w, "vehicle_expense", tcmb, "1000", "10", "TCMB");
    assertStored(w, "vehicle_expense", override, "1200", "12", "DAILY_OVERRIDE");
    assertThat(ledgerTl(w, "VEHICLE_EXPENSE", override)).isEqualByComparingTo("1200");
    // Elle kur yalnız o günü etkiler; ertesi gün TCMB'nin son kuru.
    JsonNode tomorrow =
        body(
            send(
                    w.t(),
                    null,
                    get(DAILY).param("date", TODAY.plusDays(1).toString()).param("currency", CUR))
                .andExpect(status().isOk()));
    assertThat(tomorrow.get("overrideRate").isNull()).isTrue();
    assertThat(tomorrow.get("effectiveSource").asText()).isEqualTo("TCMB");

    // (5) Denetim, yetki, doğrulama.
    assertThat(audits(w, "DAILY_RATE_SET", CUR + ":" + TODAY)).isEqualTo(2);
    assertThat(count(w, "select count(*) from %s.daily_rate_override where currency = ?", CUR))
        .isEqualTo(1);
    String limited = limitedUser(w, "filo", "FLEET_MANAGER", List.of(w.a1()));
    setDaily(w, limited, "14").andExpect(status().isForbidden());
    expect(setDaily(w, null, "0"), 400, "VALIDATION_ERROR");
    expect(setDaily(w, null, "-1"), 400, "VALIDATION_ERROR");
    Map<String, Object> tl = new HashMap<>();
    tl.put("date", TODAY.toString());
    tl.put("currency", "TRY");
    tl.put("rate", "1");
    expect(sendJson(w.t(), null, put(DAILY), tl), 422, "RATE_CURRENCY_INVALID");
    assertThat(audits(w, "DAILY_RATE_SET", CUR + ":" + TODAY)).isEqualTo(2);
  }

  @Test
  void seferKariIleCariHareketiAyniSakliKuruKullanir() throws Exception {
    World w = world("drt");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    UUID carrier = account(w, AccountType.CARRIER, null);
    String trip = trip(w, customer);
    String leg =
        body(send(w.t(), null, get(SHIPMENT + "/shipments/" + trip)).andExpect(status().isOk()))
            .get("legs")
            .get(0)
            .get("id")
            .asText();
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/legs/" + leg + "/assign"),
            Map.of(
                "carrierAccountId",
                carrier.toString(),
                "carrierCost",
                Map.of("amount", "300", "currency", "TRY")))
        .andExpect(status().isOk());

    setDaily(w, null, "20").andExpect(status().isOk());
    Map<String, Object> cost = new HashMap<>();
    cost.put("kind", "TOLL");
    cost.put("accountId", supplier.toString());
    cost.put("money", Map.of("amount", "10", "currency", CUR));
    cost.put("date", TODAY.toString());
    String costId =
        id(sendJson(w.t(), null, post(SHIPMENT + "/shipments/" + trip + "/costs"), cost));
    assertStored(w, "trip_cost", costId, "200", "20", "DAILY_OVERRIDE");

    // Kapanıştan önce günlük kur değişir; cariye yazılan TL yine saklı kurla.
    setDaily(w, null, "25").andExpect(status().isOk());
    closeTrip(w, trip);
    BigDecimal profitCost =
        body(send(w.t(), null, get(SHIPMENT + "/shipments/" + trip + "/profit"))
                .andExpect(status().isOk()))
            .get("costTl")
            .decimalValue();
    BigDecimal ledger = ledgerTl(w, "TRIP_COST", costId);
    assertThat(ledger).isEqualByComparingTo("200");
    assertThat(profitCost.subtract(new BigDecimal("300"))).isEqualByComparingTo(ledger);
    assertStored(w, "trip_cost", costId, "200", "20", "DAILY_OVERRIDE");
  }

  // --- yardımcılar

  private ResultActions daily(World w, String token) throws Exception {
    return send(w.t(), token, get(DAILY).param("date", TODAY.toString()).param("currency", CUR));
  }

  private ResultActions setDaily(World w, String token, String rate) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("date", TODAY.toString());
    body.put("currency", CUR);
    body.put("rate", rate);
    return sendJson(w.t(), token, put(DAILY), body);
  }

  private String vehicleExpense(
      World w, String vehicle, UUID supplier, String amount, String exchangeRate) throws Exception {
    Map<String, Object> expense = new HashMap<>();
    expense.put("kind", "REPAIR");
    expense.put("date", TODAY.toString());
    expense.put("branchId", w.a1());
    expense.put("supplierAccountId", supplier.toString());
    expense.put("money", Map.of("amount", amount, "currency", CUR));
    if (exchangeRate != null) {
      expense.put("exchangeRate", exchangeRate);
    }
    return id(
        sendJson(w.t(), null, post("/api/v1/fleet/vehicles/" + vehicle + "/expenses"), expense));
  }

  private void assertStored(
      World w, String table, String id, String tl, String rate, String source) {
    Map<String, Object> row =
        row(
            w,
            "select tl_amount, exchange_rate, rate_source from %s." + table + " where id = ?::uuid",
            id);
    assertThat((BigDecimal) row.get("tl_amount")).isEqualByComparingTo(tl);
    assertThat((BigDecimal) row.get("exchange_rate")).isEqualByComparingTo(rate);
    assertThat(row.get("rate_source")).isEqualTo(source);
  }

  private BigDecimal ledgerTl(World w, String sourceType, String sourceId) {
    return jdbc.queryForObject(
        "select sum(tl_amount) from \"%s\".account_transaction where source_type = ? and source_id = ?::uuid"
            .formatted(w.schema()),
        BigDecimal.class,
        sourceType,
        sourceId);
  }

  private String trip(World w, UUID customer) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer.toString());
    body.put("branchId", w.a1());
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", START.toString());
    body.put("plannedDelivery", END.toString());
    body.put("manualNet", "1000");
    body.put("currency", "TRY");
    body.put("cargo", List.of(Map.of("description", "Kumaş", "weightKg", "500")));
    return body(sendJson(w.t(), null, post(SHIPMENT + "/shipments"), body)
            .andExpect(status().isCreated()))
        .get("id")
        .asText();
  }

  private void closeTrip(World w, String trip) throws Exception {
    String base = SHIPMENT + "/shipments/" + trip;
    for (String target : List.of("PLANNED", "LOADED", "IN_TRANSIT")) {
      sendJson(w.t(), null, post(base + "/status"), Map.of("status", target))
          .andExpect(status().isOk());
    }
    sendJson(
            w.t(),
            null,
            post(base + "/pod"),
            Map.of("recipientName", "Teslim Alan", "deliveredAt", END.toString()))
        .andExpect(status().isOk());
    sendJson(w.t(), null, post(base + "/status"), Map.of("status", "DELIVERED"))
        .andExpect(status().isOk());
    Map<String, Object> dates =
        Map.of("invoiceDate", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString());
    sendJson(w.t(), null, post(base + "/invoice"), dates).andExpect(status().isCreated());
    sendJson(
            w.t(),
            null,
            post(base + "/close"),
            Map.of("date", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()))
        .andExpect(status().isOk());
  }

  private static BigDecimal bd(String value) {
    return new BigDecimal(value);
  }
}
