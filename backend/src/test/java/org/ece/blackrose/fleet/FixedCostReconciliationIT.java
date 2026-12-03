package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.SettlementTestSupport;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;

/**
 * K12b (14 §7) araç-ay sabit gider mutabakatı: F (ayın sabit gideri), Y (turlara yazılan, ay
 * sınırında gün oranıyla), fark, boş gün, kullanım %; kapalı turda anlık görüntü; DAILY_PRORATA
 * ayarı ve dinlenme kuralı; filo ayarı ucu (km oranlı yakıt, dağıtım yöntemi, dinlenme eşiği);
 * yetki ve iş yeri kapsamı, dışa aktarım.
 *
 * <p>Ay 2026-01 (31 gün). Tanımlar: A çekicisinin kaskosu 300 USD/ay, kiracı geneli 1.200 USD/yıl
 * (araç başına 100/ay). A'nın turları 1–10 Ocak ve 25 Ocak–23 Şubat (7 + 23 gün).
 */
class FixedCostReconciliationIT extends SettlementTestSupport {

  private static final String TOURS = "/api/v1/fleet/tours";
  private static final String FIXED = "/api/v1/fleet/fixed-costs";
  private static final String REPORT = TOURS + "/fixed-cost-reconciliation";
  private static final String SETTINGS = "/api/v1/fleet/settings";
  private static final String MONTH = "2026-01";

  @Test
  void aracAyMutabakatiTurlaraYazilanAySonuFarkVeBosGun() throws Exception {
    World w = world("fcr-a");
    usdRate(w);
    String a = truck(w, "34FCR01");
    String b = truck(w, "34FCR02");
    String kasko = fixedCost(w, "VEHICLE", a, "INSURANCE_KASKO", "300", "MONTH", "USD");
    fixedCost(w, "TENANT", null, "TOLL_TAX_INSPECTION", "1200", "YEAR", "USD");
    String first = tour(w, a, "2026-01-01", "2026-01-10");
    tour(w, a, "2026-01-25", "2026-02-23");

    // TOUR_MONTHLY (varsayılan): her tura 400; ikinci turun 7/30'u Ocak'a düşer.
    JsonNode report = report(w, null, Map.of());
    assertThat(report.get("allocation").asText()).isEqualTo("TOUR_MONTHLY");
    assertThat(report.get("monthDays").asInt()).isEqualTo(31);
    assertThat(report.get("currency").asText()).isEqualTo("USD");
    JsonNode rowA = row(report, "34FCR01");
    assertThat(dec(rowA, "fixedCost")).isEqualByComparingTo("400");
    assertThat(dec(rowA, "allocated")).isEqualByComparingTo("493.33");
    assertThat(dec(rowA, "difference")).isEqualByComparingTo("-93.33");
    assertThat(rowA.get("tourCount").asInt()).isEqualTo(2);
    assertThat(rowA.get("tourDays").asInt()).isEqualTo(17);
    assertThat(rowA.get("idleDays").asInt()).isEqualTo(14);
    assertThat(dec(rowA, "utilizationPct")).isEqualByComparingTo("54.84");
    // Turu olmayan araç: kiracı geneli pay tamamen boşta.
    JsonNode rowB = row(report, "34FCR02");
    assertThat(dec(rowB, "fixedCost")).isEqualByComparingTo("100");
    assertThat(dec(rowB, "allocated")).isEqualByComparingTo("0");
    assertThat(dec(rowB, "difference")).isEqualByComparingTo("100");
    assertThat(rowB.get("idleDays").asInt()).isEqualTo(31);
    assertThat(dec(rowB, "utilizationPct")).isEqualByComparingTo("0");

    // Araç süzgeci: tek satır, toplamlar.
    JsonNode onlyA = report(w, null, Map.of("vehicleId", a));
    assertThat(onlyA.get("rows")).hasSize(1);
    assertThat(dec(onlyA, "fixedTotal")).isEqualByComparingTo("400");
    assertThat(dec(onlyA, "allocatedTotal")).isEqualByComparingTo("493.33");
    assertThat(dec(onlyA, "differenceTotal")).isEqualByComparingTo("-93.33");
    assertThat(onlyA.get("warnings")).isEmpty();

    // Kapalı tur anlık görüntüden: kasko 600'e çıkınca yalnız açık tur ve F değişir.
    send(w.t(), null, post(TOURS + "/" + first + "/close")).andExpect(status().isOk());
    sendJson(
            w.t(),
            null,
            put(FIXED + "/" + kasko),
            fixedBody("VEHICLE", a, "INSURANCE_KASKO", "600", "MONTH", "USD"))
        .andExpect(status().isOk());
    JsonNode afterClose = row(report(w, null, Map.of("vehicleId", a)), "34FCR01");
    assertThat(dec(afterClose, "fixedCost")).isEqualByComparingTo("700");
    assertThat(dec(afterClose, "allocated")).isEqualByComparingTo("563.33");

    // Filo ayarı: km oranlı yakıt ve sabit gider dağıtımı (boş alan mevcut değeri korur).
    JsonNode settings = body(send(w.t(), null, get(SETTINGS)).andExpect(status().isOk()));
    assertThat(settings.get("fuelAllocationToTrips").asBoolean()).isTrue();
    assertThat(settings.get("fixedCostAllocation").asText()).isEqualTo("TOUR_MONTHLY");
    assertThat(settings.get("restGapDays").asInt()).isEqualTo(5);
    Map<String, Object> change = new HashMap<>();
    change.put("reminderDays", settings.get("reminderDays").asInt());
    change.put("fuelAllocationToTrips", false);
    change.put("fixedCostAllocation", "DAILY_PRORATA");
    change.put("restGapDays", 61);
    sendJson(w.t(), null, put(SETTINGS), change).andExpect(status().isBadRequest());
    change.put("restGapDays", 5);
    JsonNode saved = body(sendJson(w.t(), null, put(SETTINGS), change).andExpect(status().isOk()));
    assertThat(saved.get("fuelAllocationToTrips").asBoolean()).isFalse();
    assertThat(saved.get("fixedCostAllocation").asText()).isEqualTo("DAILY_PRORATA");
    JsonNode kept =
        body(
            sendJson(w.t(), null, put(SETTINGS), Map.of("reminderDays", 30))
                .andExpect(status().isOk()));
    assertThat(kept.get("fixedCostAllocation").asText()).isEqualTo("DAILY_PRORATA");
    assertThat(kept.get("fuelAllocationToTrips").asBoolean()).isFalse();

    // DAILY_PRORATA: açık tur 30 gün × (7.200 + 1.200) ÷ 365; Ocak'a 7/30. Kapalı tur aynen 400.
    JsonNode daily = report(w, null, Map.of("vehicleId", a));
    assertThat(daily.get("allocation").asText()).isEqualTo("DAILY_PRORATA");
    JsonNode dailyA = row(daily, "34FCR01");
    assertThat(dec(dailyA, "allocated")).isEqualByComparingTo("561.09");
    assertThat(dec(dailyA, "difference")).isEqualByComparingTo("138.91");

    // Dinlenme kuralı: 11–12 Ocak boşluğu (2 gün < 5) ikinci tura eklenir: 12 gün.
    tour(w, b, "2026-01-01", "2026-01-10");
    String rested = tour(w, b, "2026-01-13", "2026-01-22");
    JsonNode sheet =
        body(send(w.t(), null, get(TOURS + "/" + rested + "/sheet")).andExpect(status().isOk()));
    assertThat(sheet.get("fixedAllocation").asText()).isEqualTo("DAILY_PRORATA");
    assertThat(sheet.get("allocationDays").asInt()).isEqualTo(12);
    assertThat(dec(sheet, "fixedTotal")).isEqualByComparingTo("39.45");
    assertThat(sheet.get("fixedShares").get(0).get("days").asInt()).isEqualTo(12);
    JsonNode restedB = row(report(w, null, Map.of("vehicleId", b)), "34FCR02");
    assertThat(dec(restedB, "allocated")).isEqualByComparingTo("72.33");
    assertThat(restedB.get("tourDays").asInt()).isEqualTo(20);
    assertThat(restedB.get("idleDays").asInt()).isEqualTo(11);
    assertThat(dec(restedB, "utilizationPct")).isEqualByComparingTo("64.52");

    // Kuru olmayan para birimi: tutar toplama girmez, uyarı yazılır.
    fixedCost(w, "VEHICLE", b, "OTHER", "1", "MONTH", "XAU");
    JsonNode missing = report(w, null, Map.of("vehicleId", b));
    assertThat(missing.get("warnings").toString()).contains("XAU");
    assertThat(dec(row(missing, "34FCR02"), "fixedCost")).isEqualByComparingTo("100");

    // Dışa aktarım ve hatalı girdiler.
    send(w.t(), null, get(REPORT + "/export").param("month", MONTH).param("format", "xlsx"))
        .andExpect(status().isOk())
        .andExpect(
            header()
                .string(
                    "Content-Disposition",
                    Matchers.containsString("sabit-gider-mutabakati-2026-01")));
    expect(
        send(w.t(), null, get(REPORT + "/export").param("month", MONTH).param("format", "doc")),
        400,
        "EXPORT_FORMAT_INVALID");
    expect(
        send(w.t(), null, get(REPORT).param("month", MONTH).param("currency", "usd")),
        400,
        "CURRENCY_INVALID");
    send(w.t(), null, get(REPORT)).andExpect(status().isBadRequest());
    expect(
        send(
            w.t(),
            null,
            get(REPORT).param("month", MONTH).param("vehicleId", UUID.randomUUID().toString())),
        404,
        "VEHICLE_NOT_FOUND");
  }

  @Test
  void mutabakatMaliIzinVeIsYeriKapsami() throws Exception {
    World w = world("fcr-b");
    usdRate(w);
    String a = truck(w, "34FCR11");
    for (Map.Entry<String, List<String>> role :
        Map.of(
                "FCRVIEW", List.of("FLEET_VIEW"),
                "FCRFULL", List.of("FLEET_VIEW", "FINANCIAL_VIEW"))
            .entrySet()) {
      sendJson(
              w.t(),
              null,
              post("/api/v1/identity/roles"),
              Map.of(
                  "code", role.getKey(),
                  "name", role.getKey(),
                  "priority", 5,
                  "landingPath", "/dashboard",
                  "permissions", role.getValue()))
          .andExpect(status().isCreated());
    }
    String viewer = userWithRole(w, "fcrizleyici", "FCRVIEW");
    send(w.t(), viewer, get(REPORT).param("month", MONTH)).andExpect(status().isForbidden());
    send(w.t(), viewer, get(REPORT + "/export").param("month", MONTH).param("format", "xlsx"))
        .andExpect(status().isForbidden());
    String limited = limitedUser(w, "fcrsinirli", "FCRFULL", List.of(w.a2()));
    JsonNode scoped =
        body(send(w.t(), limited, get(REPORT).param("month", MONTH)).andExpect(status().isOk()));
    assertThat(scoped.get("rows").toString()).doesNotContain("34FCR11");
    send(w.t(), limited, get(REPORT).param("month", MONTH).param("vehicleId", a))
        .andExpect(status().isForbidden());
    // Şirket süzgeci: aracın iş yeri A şirketinde; B şirketinde görünmez.
    JsonNode companyA =
        body(
            send(
                    w.t(),
                    null,
                    get(REPORT).param("month", MONTH).param("companyId", w.companyAId().toString()))
                .andExpect(status().isOk()));
    assertThat(companyA.get("rows").toString()).contains("34FCR11");
    JsonNode companyB =
        body(
            send(
                    w.t(),
                    null,
                    get(REPORT).param("month", MONTH).param("companyId", w.companyBId().toString()))
                .andExpect(status().isOk()));
    assertThat(companyB.get("rows").toString()).doesNotContain("34FCR11");
    // LIMITED kullanıcı başka şirketi süzemez.
    send(
            w.t(),
            limited,
            get(REPORT).param("month", MONTH).param("companyId", w.companyBId().toString()))
        .andExpect(status().isForbidden());
  }

  // ------------------------------------------------------------------ yardımcılar

  private JsonNode report(World w, String token, Map<String, String> params) throws Exception {
    var request = get(REPORT).param("month", MONTH);
    params.forEach(request::param);
    return body(send(w.t(), token, request).andExpect(status().isOk()));
  }

  private static JsonNode row(JsonNode report, String plate) {
    for (JsonNode r : report.get("rows")) {
      if (plate.equals(r.get("plate").asText())) {
        return r;
      }
    }
    throw new AssertionError(plate + " satırı yok: " + report);
  }

  private static BigDecimal dec(JsonNode node, String field) {
    return node.get(field).decimalValue();
  }

  /** 2025-12 – 2026-03 ve bugüne dek USD = 40 TL günlük elle kur. */
  private void usdRate(World w) {
    update(
        w,
        "insert into %s.daily_rate_override (id, rate_date, currency, rate, set_by, set_at,"
            + " created_by, created_at, updated_by, updated_at, deleted)"
            + " select gen_random_uuid(), d::date, 'USD', 40, 'test', now(), 'test', now(), 'test',"
            + " now(), false from generate_series(?::date, ?::date, interval '1 day') d",
        "2025-12-01",
        TODAY.plusDays(2).toString());
  }

  private String truck(World w, String plate) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", "TRUCK");
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    body.put("branchId", w.a1());
    return id(sendJson(w.t(), null, post("/api/v1/fleet/vehicles"), body));
  }

  private String tour(World w, String truck, String start, String end) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("branchId", w.a1());
    body.put("tractorId", truck);
    body.put("startDate", start);
    body.put("endDate", end);
    return body(sendJson(w.t(), null, post(TOURS), body).andExpect(status().isCreated()))
        .get("id")
        .asText();
  }

  private static Map<String, Object> fixedBody(
      String scope, String vehicle, String kind, String amount, String period, String currency) {
    Map<String, Object> body = new HashMap<>();
    body.put("scope", scope);
    if (vehicle != null) {
      body.put("vehicleId", vehicle);
    }
    body.put("kind", kind);
    body.put("label", kind + " payı");
    body.put("money", Map.of("amount", amount, "currency", currency));
    body.put("period", period);
    body.put("validFrom", "2025-01-01");
    return body;
  }

  private String fixedCost(
      World w,
      String scope,
      String vehicle,
      String kind,
      String amount,
      String period,
      String currency)
      throws Exception {
    return id(
        sendJson(
            w.t(), null, post(FIXED), fixedBody(scope, vehicle, kind, amount, period, currency)));
  }
}
