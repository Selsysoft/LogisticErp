package org.ece.blackrose.shipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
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
 * P6-B3 (DA 1.19): seferin para hareketleri tek kronolojik uçta; sefer çekmecesinden tahsilat
 * mevcut tahsilat yolundan (SettlementService), idempotent; düzeltme ters kayıtla, listede eşli
 * çift. Mali alanlar {@code FINANCIAL_VIEW} olmadan boş.
 */
class ShipmentMovementIT extends SettlementTestSupport {

  private static final String SHIPMENT = "/api/v1/shipment";
  private static final String ROLES = "/api/v1/identity/roles";

  private record Trip(String id, String leg) {}

  @Test
  void hareketlerKarKartiylaAyniTahsilatIdempotentTersKayitEsli() throws Exception {
    World w = world("smv1");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID carrier = account(w, AccountType.CARRIER, null);
    UUID fuel = account(w, AccountType.SUPPLIER, null);
    Trip trip = carrierTrip(w, customer, carrier);
    String fuelCost = addCost(w, trip, "FUEL", fuel, "500");
    addCost(w, trip, "TOLL", fuel, "200");
    // Onaylanan yakıt gideri ters kayıtla iptal: listede eşli çift, toplam etkisi sıfır.
    approve(w, fuelCost);
    String plan =
        (String)
            row(w, "select id::text as id from %s.payment_plan where account_id = ?", fuel)
                .get("id");
    sendJson(w.t(), null, post("/api/v1/finance/payment-plans/" + plan + "/cancel"), Map.of())
        .andExpect(status().isOk());
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/costs/" + fuelCost + "/reverse"),
            Map.of("date", TODAY.toString(), "reason", "Hatalı giriş"))
        .andExpect(status().isNoContent());
    deliver(w, trip);
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/shipments/" + trip.id() + "/invoice"),
            Map.of("invoiceDate", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()))
        .andExpect(status().isCreated());

    // (1) Liste toplamı sefer kâr kartıyla aynı.
    JsonNode list = movements(w, null, trip, "");
    JsonNode profit =
        body(
            send(w.t(), null, get(SHIPMENT + "/shipments/" + trip.id() + "/profit"))
                .andExpect(status().isOk()));
    assertThat(list.get("revenueTl").decimalValue())
        .isEqualByComparingTo(profit.get("revenueTl").decimalValue())
        .isEqualByComparingTo("1000");
    assertThat(list.get("costTl").decimalValue())
        .isEqualByComparingTo(profit.get("costTl").decimalValue())
        .isEqualByComparingTo("1200");
    assertThat(list.get("marginTl").decimalValue())
        .isEqualByComparingTo(profit.get("marginTl").decimalValue());
    assertThat(types(list))
        .contains("FREIGHT_INVOICE", "SUBCONTRACT", "TRIP_COST")
        .doesNotContain("COLLECTION");
    // (4) Ters çevrilen gider: özgün satır + ters satır, karşılıklı eş.
    assertPair(list, fuelCost, "-500");

    // (2) Tahsilat SettlementService üzerinden; aynı anahtar tek kayıt.
    BigDecimal before = accountNet(w, customer);
    Map<String, Object> collection = collectionBody(w.fundA1(), "400");
    JsonNode first = body(collect(w, null, trip, collection, "tahsil-1"));
    JsonNode second = body(collect(w, null, trip, collection, "tahsil-1"));
    assertThat(second.get("id").asText()).isEqualTo(first.get("id").asText());
    assertThat(first.get("type").asText()).isEqualTo("COLLECTION");
    assertThat(first.get("accountId").asText()).isEqualTo(customer.toString());
    assertThat(
            count(
                w,
                "select count(*) from %s.settlement where idempotency_key like ?",
                "shp:" + trip.id() + ":%"))
        .isEqualTo(1);
    assertThat(accountNet(w, customer))
        .isEqualByComparingTo(before.subtract(new BigDecimal("400")));
    // Anahtarsız istek de sefere bağlı yeni kayıt açar.
    collect(w, null, trip, collectionBody(w.fundA1(), "50"), null);
    JsonNode withCollection = movements(w, null, trip, "");
    assertThat(types(withCollection)).contains("COLLECTION");
    // Tahsilat kârı değiştirmez.
    assertThat(withCollection.get("revenueTl").decimalValue()).isEqualByComparingTo("1000");
    assertThat(withCollection.get("costTl").decimalValue()).isEqualByComparingTo("1200");

    // Düzeltme mevcut settlement ters kayıt yolundan: listede eşli çift.
    reverse(w, null, first.get("id").asText(), TODAY, "Yanlış tutar").andExpect(status().isOk());
    JsonNode reversed = movements(w, null, trip, "");
    assertPair(reversed, first.get("id").asText(), "-400");
    assertThat(accountNet(w, customer)).isEqualByComparingTo(before.subtract(new BigDecimal("50")));

    // Tür süzgeci ve arama: yalnız tahsilatlar; tür sayıları tüm satırlardan.
    JsonNode onlyCollections = movements(w, null, trip, "?types=COLLECTION");
    assertThat(types(onlyCollections)).containsOnly("COLLECTION");
    assertThat(onlyCollections.get("items")).hasSize(3);
    assertThat(onlyCollections.get("revenueTl").decimalValue()).isZero();
    assertThat(onlyCollections.get("typeCounts")).isNotEmpty();
    JsonNode search = movements(w, null, trip, "?q=TUTAR");
    assertThat(search.get("items")).hasSize(1);
    assertThat(search.get("items").get(0).get("reversal").asBoolean()).isTrue();
  }

  @Test
  void maskeYetkiKapsamVeDogrulama() throws Exception {
    World w = world("smv2");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    Trip trip = carrierTrip(w, customer, account(w, AccountType.CARRIER, null));
    collect(w, null, trip, collectionBody(w.fundA1(), "100"), "maske-1");

    // Bağlanabilir araç gideri: aracı etaba atanmış seferde bugünkü gider.
    String vehicle = vehicle(w, "34SMV2");
    update(
        w,
        "update %s.shipment_leg set vehicle_id = ?::uuid where id = ?::uuid",
        vehicle,
        trip.leg());
    vehicleExpense(w, vehicle, w.a1(), w.fundA1(), "300");
    String linkable = SHIPMENT + "/shipments/" + trip.id() + "/linkable-expenses";
    JsonNode visible = body(send(w.t(), null, get(linkable)).andExpect(status().isOk()));
    assertThat(new BigDecimal(visible.get(0).get("money").get("amount").asText()))
        .isEqualByComparingTo("300");

    // (3) FINANCIAL_VIEW olmayan kullanıcı: tutarlar ve toplamlar null, satırlar görünür.
    role(w, "SEFER_GOR", List.of("SHIPMENT_VIEW", "SHIPMENT_DISPATCH"));
    String viewer = userWithRole(w, "gor", "SEFER_GOR");
    JsonNode masked = movements(w, viewer, trip, "");
    assertThat(masked.get("items")).isNotEmpty();
    for (JsonNode item : masked.get("items")) {
      assertThat(item.get("amount").isNull()).isTrue();
      assertThat(item.get("tlAmount").isNull()).isTrue();
    }
    assertThat(masked.get("revenueTl").isNull()).isTrue();
    assertThat(masked.get("costTl").isNull()).isTrue();
    assertThat(masked.get("marginTl").isNull()).isTrue();
    // D-22: bağlanabilir giderlerin tutarı da maskeli.
    JsonNode maskedLinkable = body(send(w.t(), viewer, get(linkable)).andExpect(status().isOk()));
    assertThat(maskedLinkable.get(0).get("money").isNull()).isTrue();

    // Yetkisiz: sefer görme izni olmadan liste, tahsilat izni olmadan tahsilat 403.
    role(w, "KULLANICI", List.of("USER_VIEW"));
    String stranger = userWithRole(w, "yabanci", "KULLANICI");
    send(w.t(), stranger, get(SHIPMENT + "/shipments/" + trip.id() + "/movements"))
        .andExpect(status().isForbidden());
    collectRaw(w, viewer, trip, collectionBody(w.fundA1(), "10"), "yetkisiz")
        .andExpect(status().isForbidden());

    // LIMITED: başka iş yerinin seferi kapsam dışı.
    String limited = limitedUser(w, "sube", "FINANCE", List.of(w.a2()));
    expect(
        send(w.t(), limited, get(SHIPMENT + "/shipments/" + trip.id() + "/movements")),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        collectRaw(w, limited, trip, collectionBody(w.fundA1(), "10"), "kapsam"),
        403,
        "BRANCH_OUT_OF_SCOPE");

    // Doğrulama: tutar zorunlu; uzun anahtar; olmayan sefer.
    Map<String, Object> noMoney = collectionBody(w.fundA1(), "10");
    noMoney.remove("money");
    collectRaw(w, null, trip, noMoney, "eksik").andExpect(status().isBadRequest());
    expect(
        collectRaw(w, null, trip, collectionBody(w.fundA1(), "10"), "x".repeat(60)),
        400,
        "IDEMPOTENCY_KEY_INVALID");
    send(w.t(), null, get(SHIPMENT + "/shipments/" + UUID.randomUUID() + "/movements"))
        .andExpect(status().isNotFound());
    assertThat(
            count(
                w,
                "select count(*) from %s.settlement where idempotency_key like ?",
                "shp:" + trip.id() + ":%"))
        .isEqualTo(1);
  }

  // --- yardımcılar

  /** DA-20b: yurt dışı seferde USD görünümü — her satır kendi günündeki kurla, kayıt yazılmaz. */
  @Test
  void yurtDisiSeferHareketleriUsdGorunumuyle() throws Exception {
    World w = world("smv-usd");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    Trip trip = carrierTrip(w, customer, account(w, AccountType.CARRIER, null));
    JsonNode domestic = movements(w, null, trip, "");
    assertThat(domestic.get("international").asBoolean()).isFalse();

    update(
        w,
        "update %s.shipment set origin_country = 'TR', destination_country = 'DE'"
            + " where id = ?::uuid",
        trip.id());
    update(
        w,
        "insert into %s.daily_rate_override (id, rate_date, currency, rate, set_by, set_at,"
            + " created_by, created_at, updated_by, updated_at, deleted)"
            + " values (gen_random_uuid(), ?::date, 'USD', 40, 'test', now(), 'test', now(),"
            + " 'test', now(), false)",
        TODAY.toString());
    String tl = addCost(w, trip, "TOLL", supplier, "400");
    Map<String, Object> usdBody = new HashMap<>();
    usdBody.put("kind", "TOLL");
    usdBody.put("accountId", supplier.toString());
    usdBody.put("money", Map.of("amount", "5", "currency", "USD"));
    usdBody.put("exchangeRate", "41");
    usdBody.put("date", TODAY.toString());
    String usd =
        id(sendJson(w.t(), null, post(SHIPMENT + "/shipments/" + trip.id() + "/costs"), usdBody));

    JsonNode list = movements(w, null, trip, "?types=TRIP_COST");
    assertThat(list.get("international").asBoolean()).isTrue();
    JsonNode tlLine = line(list, tl);
    assertThat(tlLine.get("usdAmount").decimalValue()).isEqualByComparingTo("10");
    assertThat(tlLine.get("usdRate").decimalValue()).isEqualByComparingTo("40");
    // USD satır kendi tutarıyla; kuru satırın elle kuru.
    JsonNode usdLine = line(list, usd);
    assertThat(usdLine.get("usdAmount").decimalValue()).isEqualByComparingTo("5");
    assertThat(usdLine.get("usdRate").decimalValue()).isEqualByComparingTo("41");
    assertThat(list.get("costUsd").decimalValue()).isEqualByComparingTo("15");
    assertThat(list.get("usdMissing").asInt()).isZero();

    // 2026-12-04: kârlılık detayı — kalem TL + USD (USD kalem kendi tutarı, TL kalem günün kuru).
    JsonNode detail =
        body(
            send(w.t(), null, get(SHIPMENT + "/shipments/" + trip.id() + "/profit/detail"))
                .andExpect(status().isOk()));
    assertThat(detail.get("usdMissing").asInt()).isZero();
    JsonNode toll = null;
    for (JsonNode row : detail.get("costs")) {
      if ("TOLL".equals(row.get("kind").asText())) {
        toll = row.get("amount");
      }
    }
    assertThat(toll).isNotNull();
    assertThat(toll.get("tl").decimalValue()).isEqualByComparingTo("605");
    assertThat(toll.get("usd").decimalValue()).isEqualByComparingTo("15");
    JsonNode operation = detail.get("groups").get(detail.get("groups").size() - 1);
    assertThat(operation.get("key").asText()).isEqualTo("OPERATION");
    assertThat(operation.get("lines").findValuesAsText("kind")).contains("TOLL", "TOLL");
    // DA-22: sefer gideri satırı kaynağını taşır; bölümler (hak ediş + sabit pay + sefer giderleri)
    // toplamı gidere eşit.
    for (JsonNode l : operation.get("lines")) {
      if ("TOLL".equals(l.get("kind").asText())) {
        assertThat(l.get("source").asText()).isIn("TRIP_COST", "VEHICLE_EXPENSE");
        assertThat(l.get("sourceId").isNull()).isFalse();
      }
    }
    assertThat(detail.get("sections").findValuesAsText("kind"))
        .containsExactly("DRIVER", "FIXED", "OPERATION");
    java.math.BigDecimal sectionTl = java.math.BigDecimal.ZERO;
    for (JsonNode s : detail.get("sections")) {
      sectionTl = sectionTl.add(s.get("amount").get("tl").decimalValue());
    }
    assertThat(sectionTl).isEqualByComparingTo(detail.get("cost").get("tl").decimalValue());
    java.math.BigDecimal costTl = detail.get("cost").get("tl").decimalValue();
    java.math.BigDecimal costUsd = detail.get("cost").get("usd").decimalValue();
    assertThat(costUsd)
        .isEqualByComparingTo(
            costTl
                .subtract(new java.math.BigDecimal("205"))
                .divide(new java.math.BigDecimal("40"), 2, java.math.RoundingMode.HALF_UP)
                .add(new java.math.BigDecimal("5")));
    assertThat(detail.get("revenueUsdRate").decimalValue()).isEqualByComparingTo("40");
    assertThat(detail.get("margin").get("usd").decimalValue())
        .isEqualByComparingTo(detail.get("revenue").get("usd").decimalValue().subtract(costUsd));
  }

  private static JsonNode line(JsonNode list, String sourceId) {
    for (JsonNode item : list.get("items")) {
      if (item.get("sourceId").asText().equals(sourceId) && !item.get("reversal").asBoolean()) {
        return item;
      }
    }
    throw new AssertionError("Satır yok: " + sourceId);
  }

  private JsonNode movements(World w, String token, Trip trip, String query) throws Exception {
    return body(
        send(w.t(), token, get(SHIPMENT + "/shipments/" + trip.id() + "/movements" + query))
            .andExpect(status().isOk()));
  }

  private static List<String> types(JsonNode list) {
    List<String> result = new ArrayList<>();
    list.get("items").forEach(item -> result.add(item.get("type").asText()));
    return result;
  }

  /** Kaynağın özgün ve ters satırı listede; birbirinin eşi; ters satır eksi tutarlı. */
  private static void assertPair(JsonNode list, String sourceId, String reversalAmount) {
    JsonNode original = null;
    JsonNode reversal = null;
    for (JsonNode item : list.get("items")) {
      if (sourceId.equals(item.get("sourceId").asText())) {
        if (item.get("reversal").asBoolean()) {
          reversal = item;
        } else {
          original = item;
        }
      }
    }
    assertThat(original).as("özgün satır").isNotNull();
    assertThat(reversal).as("ters satır").isNotNull();
    assertThat(original.get("pairId").asText()).isEqualTo(reversal.get("id").asText());
    assertThat(reversal.get("pairId").asText()).isEqualTo(original.get("id").asText());
    assertThat(reversal.get("amount").decimalValue()).isEqualByComparingTo(reversalAmount);
  }

  private static Map<String, Object> collectionBody(String fund, String amount) {
    Map<String, Object> body = new HashMap<>();
    body.put("method", "CASH");
    body.put("fundAccountId", fund);
    body.put("money", Map.of("amount", amount, "currency", "TRY"));
    body.put("date", TODAY.toString());
    body.put("confirmWarnings", true);
    return body;
  }

  private ResultActions collectRaw(
      World w, String token, Trip trip, Map<String, Object> body, String key) throws Exception {
    MockHttpServletRequestBuilder request =
        post(SHIPMENT + "/shipments/" + trip.id() + "/collections");
    if (key != null) {
      request.header("Idempotency-Key", key);
    }
    return sendJson(w.t(), token, request, body);
  }

  private ResultActions collect(
      World w, String token, Trip trip, Map<String, Object> body, String key) throws Exception {
    return collectRaw(w, token, trip, body, key).andExpect(status().isCreated());
  }

  private void role(World w, String code, List<String> permissions) throws Exception {
    sendJson(
            w.t(),
            null,
            post(ROLES),
            Map.of(
                "code",
                code,
                "name",
                code,
                "priority",
                5,
                "landingPath",
                "/dashboard",
                "permissions",
                permissions))
        .andExpect(status().isCreated());
  }

  private void approve(World w, String cost) throws Exception {
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/costs/" + cost + "/approve"),
            Map.of("date", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()))
        .andExpect(status().isOk());
  }

  private void deliver(World w, Trip trip) throws Exception {
    String base = SHIPMENT + "/shipments/" + trip.id();
    for (String target : List.of("PLANNED", "LOADED", "IN_TRANSIT")) {
      sendJson(w.t(), null, post(base + "/status"), Map.of("status", target))
          .andExpect(status().isOk());
    }
    sendJson(
            w.t(),
            null,
            post(base + "/pod"),
            Map.of("recipientName", "Teslim Alan", "deliveredAt", Instant.now().toString()))
        .andExpect(status().isOk());
    sendJson(w.t(), null, post(base + "/status"), Map.of("status", "DELIVERED"))
        .andExpect(status().isOk());
  }

  private Trip carrierTrip(World w, UUID customer, UUID carrier) throws Exception {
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
    Trip trip =
        new Trip(shipment.get("id").asText(), shipment.get("legs").get(0).get("id").asText());
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/legs/" + trip.leg() + "/assign"),
            Map.of(
                "carrierAccountId",
                carrier.toString(),
                "carrierCost",
                Map.of("amount", "1000", "currency", "TRY")))
        .andExpect(status().isOk());
    return trip;
  }

  private String addCost(World w, Trip trip, String kind, UUID account, String amount)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", kind);
    body.put("accountId", account.toString());
    body.put("money", Map.of("amount", amount, "currency", "TRY"));
    body.put("date", TODAY.toString());
    return id(sendJson(w.t(), null, post(SHIPMENT + "/shipments/" + trip.id() + "/costs"), body));
  }
}
