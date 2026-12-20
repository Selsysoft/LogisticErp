package org.ece.blackrose.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.junit.jupiter.api.Test;

/**
 * P11-B56 · Sefer ve müşteri yönetim raporları (R.11, R.18, R.19, R.20, R.22, R.23). Ortak veri
 * seti: A şirketinde s1 (faturalı, 10000, yakıt 2500, TR→DE, römorklu), s3 (faturasız, zararına), B
 * şirketinde s2 (faturalı, geç teslim).
 */
class TripManagementReportIT extends ManagementReportTestSupport {

  private record Seed(
      World w, UUID customer, String s1, String s2, String s3, String v1, String trailer) {}

  private static Seed seed;

  private synchronized Seed seed() throws Exception {
    if (seed != null) {
      return seed;
    }
    World w = world("tm");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    String v1 = docVehicle(w, "34TM01", w.a1(), "TRUCK");
    String v2 = docVehicle(w, "34TM02", w.b1(), "TRUCK");
    String trailer = docVehicle(w, "34TM90", w.a1(), "TRAILER");
    String d1 = driver(w, "TM1");
    String d2 = driver(w, "TM2");

    JsonNode first = shipment(w, w.a1(), customer, "10000", START);
    String s1 = first.get("id").asText();
    assign(w, first, Map.of("vehicleId", v1, "trailerId", trailer, "driverId", d1));
    sendJson(
            w.t(),
            null,
            post("/api/v1/shipment/shipments/" + s1 + "/costs"),
            Map.of(
                "kind", "FUEL",
                "accountId", supplier.toString(),
                "money", Map.of("amount", "2500", "currency", "TRY"),
                "date", TODAY.toString()))
        .andExpect(status().isCreated());
    deliverAndInvoice(w, s1, START.plus(2, ChronoUnit.DAYS));
    update(w, "update %s.shipment_leg set actual_km = 500 where shipment_id = ?", uuid(s1));
    update(
        w,
        "update %s.shipment set origin_country = 'TR', destination_country = 'DE' where id = ?",
        uuid(s1));
    insert(
        w,
        "border_crossing",
        Map.of(
            "shipment_id", uuid(s1), "gate", "Kapıkule", "direction", "EXIT", "crossed_on", TODAY));
    insert(
        w,
        "transit_document",
        Map.of(
            "shipment_id",
            uuid(s1),
            "kind",
            "T1",
            "document_no",
            "T1-" + w.t(),
            "guarantee_amount",
            new java.math.BigDecimal("5000"),
            "currency",
            "EUR",
            "issued_on",
            TODAY.minusDays(4),
            "deadline",
            TODAY.plusDays(16),
            "status",
            "OPEN"));

    // B şirketi: geç teslim (planlanan teslimden 3 saat sonra).
    JsonNode second = shipment(w, w.b1(), customer, "4000", START.plus(1, ChronoUnit.DAYS));
    String s2 = second.get("id").asText();
    assign(w, second, Map.of("vehicleId", v2, "driverId", d2));
    deliverAndInvoice(w, s2, START.plus(3, ChronoUnit.DAYS).plus(3, ChronoUnit.HOURS));

    // s3: faturasız, 6000 gider → zararına (tahmini gelir 3000).
    JsonNode third = shipment(w, w.a1(), customer, "3000", START);
    String s3 = third.get("id").asText();
    assign(w, third, Map.of("vehicleId", v1, "driverId", d1));
    sendJson(
            w.t(),
            null,
            post("/api/v1/shipment/shipments/" + s3 + "/costs"),
            Map.of(
                "kind", "FUEL",
                "accountId", supplier.toString(),
                "money", Map.of("amount", "6000", "currency", "TRY"),
                "date", TODAY.toString()))
        .andExpect(status().isCreated());
    update(w, "update %s.shipment set status = 'PLANNED' where id = ?", uuid(s3));

    // Hasar: s1 etap tarihlerinde v1'e kaza kaydı (800 TL).
    incident(w, v1, "DAMAGE", "800", TODAY.minusDays(4), null);

    // Fiyat uyumu: genel tarife İstanbul→Ankara 9000, müşteri çarpanı +%10 → beklenen 9900.
    update(
        w,
        "insert into %s.crm_profile (account_id, price_adjustment_percent, created_by, created_at,"
            + " updated_by, updated_at) values (?, 10, 't', now(), 't', now())"
            + " on conflict (account_id) do update set price_adjustment_percent = 10",
        customer);
    UUID tariff = UUID.randomUUID();
    Map<String, Object> tariffRow = new LinkedHashMap<>();
    tariffRow.put("id", tariff);
    tariffRow.put("code", "T-" + w.t());
    tariffRow.put("name", "Genel");
    tariffRow.put("currency", "TRY");
    tariffRow.put("valid_from", TODAY.minusDays(100));
    tariffRow.put("active", true);
    insert(w, "tariff", tariffRow);
    Map<String, Object> line = new LinkedHashMap<>();
    line.put("tariff_id", tariff);
    line.put("kind", "ROUTE");
    line.put("origin", "İstanbul");
    line.put("destination", "Ankara");
    line.put("unit", "TRIP");
    line.put("unit_price", new java.math.BigDecimal("9000"));
    insert(w, "tariff_line", line);

    seed = new Seed(w, customer, s1, s2, s3, v1, trailer);
    return seed;
  }

  // ------------------------------------------------------------------------------- R.11

  @Test
  void tripProfitabilitySplitsCostKindsAndMarksEstimatedRevenue() throws Exception {
    Seed s = seed();
    JsonNode grid = report(s.w(), null, "/trip-profitability", Map.of());
    String number = numberOf(s, s.s1());
    assertThat(cell(grid, "number", number, "revenue").decimalValue())
        .isEqualByComparingTo("10000");
    assertThat(cell(grid, "number", number, "revenueKind").asText()).isEqualTo("Faturalı");
    assertThat(cell(grid, "number", number, "costFUEL").decimalValue())
        .isEqualByComparingTo("2500");
    assertThat(cell(grid, "number", number, "cost").decimalValue()).isEqualByComparingTo("2500");
    assertThat(cell(grid, "number", number, "profit").decimalValue()).isEqualByComparingTo("7500");
    assertThat(cell(grid, "number", number, "margin").decimalValue()).isEqualByComparingTo("75");
    assertThat(cell(grid, "number", number, "km").decimalValue()).isEqualByComparingTo("500");
    assertThat(cell(grid, "number", number, "profitPerKm").decimalValue())
        .isEqualByComparingTo("15");
    String third = numberOf(s, s.s3());
    assertThat(cell(grid, "number", third, "revenueKind").asText()).isEqualTo("Tahmini");
    assertThat(cell(grid, "number", third, "profit").decimalValue().signum()).isNegative();
    assertThat(grid.get("rows")).hasSize(3);
    // Zararına süzgeci yalnız s3.
    JsonNode loss = report(s.w(), null, "/trip-profitability", Map.of("lossOnly", true));
    assertThat(loss.get("rows")).hasSize(1);
    assertThat(loss.get("rows").get(0).get(col(loss, "number")).asText()).isEqualTo(third);
    // Süzgeç: şirket B yalnız s2.
    JsonNode b = report(s.w(), null, "/trip-profitability", Map.of("companyId", s.w().companyB()));
    assertThat(b.get("rows")).hasSize(1);
    assertThat(total(grid, "profit")).isNotNull();
  }

  // ------------------------------------------------------------------------------- R.18

  @Test
  void trailerUsageCountsTripsKmAndDays() throws Exception {
    Seed s = seed();
    JsonNode grid = report(s.w(), null, "/trailer-usage", Map.of());
    assertThat(grid.get("rows")).hasSize(1);
    assertThat(cell(grid, "plate", "34TM90", "tractors").asText()).isEqualTo("34TM01");
    assertThat(cell(grid, "plate", "34TM90", "trips").asInt()).isEqualTo(1);
    assertThat(cell(grid, "plate", "34TM90", "km").decimalValue()).isEqualByComparingTo("500");
    long loaded = cell(grid, "plate", "34TM90", "loadedDays").asLong();
    long idle = cell(grid, "plate", "34TM90", "idleDays").asLong();
    assertThat(loaded).isGreaterThanOrEqualTo(1);
    assertThat(loaded + idle).isEqualTo(32);
    assertThat(cell(grid, "plate", "34TM90", "documentExpiry").asText()).isEqualTo(FAR.toString());
    assertThat(cell(grid, "plate", "34TM90", "lastArrival").isNull()).isFalse();
  }

  // ------------------------------------------------------------------------------- R.19

  @Test
  void internationalTripsShowRouteGateTransitAndMargin() throws Exception {
    Seed s = seed();
    JsonNode grid = report(s.w(), null, "/international-trips", Map.of());
    assertThat(grid.get("rows")).hasSize(1);
    String number = numberOf(s, s.s1());
    assertThat(cell(grid, "number", number, "route").asText()).isEqualTo("TR → DE");
    assertThat(cell(grid, "number", number, "gates").asText()).isEqualTo("Kapıkule");
    assertThat(cell(grid, "number", number, "transit").asText()).startsWith("T1 T1-");
    assertThat(cell(grid, "number", number, "guarantee").asText()).isEqualTo("5000.00 EUR");
    assertThat(cell(grid, "number", number, "transitDays").asInt()).isEqualTo(20);
    assertThat(cell(grid, "number", number, "rate").decimalValue()).isEqualByComparingTo("1");
    assertThat(cell(grid, "number", number, "margin").decimalValue()).isEqualByComparingTo("7500");
  }

  // ------------------------------------------------------------------------------- R.20

  @Test
  void customerTrendComputesShareAbcAndInactivity() throws Exception {
    Seed s = seed();
    JsonNode grid = report(s.w(), null, "/customer-trend", Map.of());
    assertThat(grid.get("columns").size()).isEqualTo(1 + 12 + 9);
    String name = grid.get("rows").get(0).get(0).asText();
    assertThat(cell(grid, "customer", name, "total").decimalValue()).isEqualByComparingTo("14000");
    assertThat(cell(grid, "customer", name, "share").decimalValue()).isEqualByComparingTo("100");
    assertThat(cell(grid, "customer", name, "cumulative").decimalValue())
        .isEqualByComparingTo("100");
    assertThat(cell(grid, "customer", name, "abc").asText()).isEqualTo("A");
    assertThat(cell(grid, "customer", name, "previous").decimalValue()).isEqualByComparingTo("0");
    assertThat(cell(grid, "customer", name, "change").isNull()).isTrue();
    assertThat(cell(grid, "customer", name, "lastTrip").isNull()).isFalse();
    assertThat(cell(grid, "customer", name, "inactive").asText()).isEqualTo("Hayır");
    // Yalnız sefer vermeyenler: son sefer 5 gün önce, eşik 60 → boş; eşik 0 → müşteri listelenir.
    assertThat(report(s.w(), null, "/customer-trend", Map.of("onlyInactive", true)).get("rows"))
        .isEmpty();
    JsonNode zero =
        report(s.w(), null, "/customer-trend", Map.of("onlyInactive", true, "inactiveDays", 0));
    assertThat(zero.get("rows")).hasSize(1);
    // Şirket B yalnız 4000.
    JsonNode b = report(s.w(), null, "/customer-trend", Map.of("companyId", s.w().companyB()));
    assertThat(cell(b, "customer", name, "total").decimalValue()).isEqualByComparingTo("4000");
  }

  // ------------------------------------------------------------------------------- R.22

  @Test
  void priceComplianceComparesInvoicedFreightWithTariffTimesMultiplier() throws Exception {
    Seed s = seed();
    JsonNode grid = report(s.w(), null, "/price-compliance", Map.of());
    String number = numberOf(s, s.s1());
    assertThat(cell(grid, "shipment", number, "billed").decimalValue())
        .isEqualByComparingTo("10000");
    assertThat(cell(grid, "shipment", number, "tariff").decimalValue())
        .isEqualByComparingTo("9000");
    assertThat(cell(grid, "shipment", number, "multiplier").asText()).isEqualTo("1.1");
    assertThat(cell(grid, "shipment", number, "expected").decimalValue())
        .isEqualByComparingTo("9900");
    assertThat(cell(grid, "shipment", number, "diff").decimalValue()).isEqualByComparingTo("100");
    assertThat(cell(grid, "shipment", number, "state").asText()).isEqualTo("Yüksek faturalanmış");
    assertThat(grid.get("rows")).hasSize(2);
  }

  // ------------------------------------------------------------------------------- R.23

  @Test
  void customerScorecardShowsOnTimeDamageAndWaiting() throws Exception {
    Seed s = seed();
    JsonNode grid = report(s.w(), null, "/customer-scorecard", Map.of());
    assertThat(grid.get("rows")).hasSize(1);
    String name = grid.get("rows").get(0).get(0).asText();
    assertThat(cell(grid, "customer", name, "trips").asInt()).isEqualTo(3);
    assertThat(cell(grid, "customer", name, "measured").asInt()).isEqualTo(2);
    assertThat(cell(grid, "customer", name, "onTime").decimalValue()).isEqualByComparingTo("50");
    assertThat(cell(grid, "customer", name, "damageCount").asInt()).isEqualTo(1);
    assertThat(cell(grid, "customer", name, "damageAmount").decimalValue())
        .isEqualByComparingTo("800");
    assertThat(cell(grid, "customer", name, "pod").isNull()).isFalse();
  }

  // --------------------------------------------------------- maske, yetki, kapsam, dışa aktarım

  @Test
  void moneyColumnsDisappearWithoutFinancialView() throws Exception {
    Seed s = seed();
    String plain = roleUser(s.w(), List.of("REPORT_VIEW", "SHIPMENT_VIEW", "BRANCH_VIEW"), null);
    for (String path :
        List.of(
            "/trip-profitability",
            "/international-trips",
            "/customer-trend",
            "/price-compliance",
            "/customer-scorecard")) {
      JsonNode grid = report(s.w(), plain, path, Map.of());
      for (JsonNode c : grid.get("columns")) {
        assertThat(c.get("type").asText()).as(path).isNotEqualTo("money");
      }
    }
    JsonNode profit = report(s.w(), plain, "/trip-profitability", Map.of());
    assertThat(col(profit, "revenue")).isEqualTo(-1);
    assertThat(col(profit, "margin")).isEqualTo(-1);
    assertThat(col(profit, "km")).isNotEqualTo(-1);
    // Süzgeç mali yetki gerektirir; maskeli oturumda uygulanmaz.
    assertThat(report(s.w(), plain, "/trip-profitability", Map.of("lossOnly", true)).get("rows"))
        .hasSize(3);
    assertThat(report(s.w(), plain, "/customer-scorecard", Map.of()).get("rows")).hasSize(1);
    JsonNode scorecard = report(s.w(), plain, "/customer-scorecard", Map.of());
    assertThat(col(scorecard, "damageAmount")).isEqualTo(-1);
    assertThat(col(scorecard, "damageCount")).isNotEqualTo(-1);
    try (XSSFWorkbook book =
        new XSSFWorkbook(
            new ByteArrayInputStream(
                export(s.w(), plain, "TRIP_PROFITABILITY", "xlsx", Map.of())))) {
      Sheet sheet = book.getSheetAt(0);
      assertThat((int) sheet.getRow(3).getLastCellNum()).isEqualTo(profit.get("columns").size());
    }
  }

  @Test
  void permissionsAndScopeAreEnforced() throws Exception {
    Seed s = seed();
    String noShipment = roleUser(s.w(), List.of("REPORT_VIEW", "FLEET_VIEW"), null);
    String noReport = roleUser(s.w(), List.of("SHIPMENT_VIEW"), null);
    for (String path :
        List.of(
            "/trip-profitability",
            "/trailer-usage",
            "/international-trips",
            "/customer-trend",
            "/price-compliance",
            "/customer-scorecard")) {
      send(s.w().t(), noShipment, get(BASE + path)).andExpect(status().isForbidden());
      send(s.w().t(), noReport, get(BASE + path)).andExpect(status().isForbidden());
    }
    send(
            s.w().t(),
            noShipment,
            get(BASE + "/export").param("report", "TRIP_PROFITABILITY").param("format", "csv"))
        .andExpect(status().isForbidden());
    String driver = userWithRole(s.w(), "drv", "DRIVER");
    send(s.w().t(), driver, get(BASE + "/trip-profitability")).andExpect(status().isForbidden());

    // LIMITED: yalnız A1 iş yeri; B şirketi ve b1 iş yeri 403.
    String limited =
        roleUser(
            s.w(),
            List.of("REPORT_VIEW", "SHIPMENT_VIEW", "FINANCIAL_VIEW", "BRANCH_VIEW"),
            s.w().a1());
    assertThat(report(s.w(), limited, "/trip-profitability", Map.of()).get("rows")).hasSize(2);
    JsonNode trend = report(s.w(), limited, "/customer-trend", Map.of());
    String name = trend.get("rows").get(0).get(0).asText();
    assertThat(cell(trend, "customer", name, "total").decimalValue()).isEqualByComparingTo("10000");
    // Son sefer de kapsamla sınırlı: B şirketindeki (bir gün sonraki) sefer görünmez.
    JsonNode all = report(s.w(), null, "/customer-trend", Map.of());
    assertThat(
            java.time.LocalDate.parse(cell(trend, "customer", name, "lastTrip").asText())
                .isBefore(
                    java.time.LocalDate.parse(cell(all, "customer", name, "lastTrip").asText())))
        .isTrue();
    send(s.w().t(), limited, get(BASE + "/trip-profitability").param("branchId", s.w().b1()))
        .andExpect(status().isForbidden());
    send(s.w().t(), limited, get(BASE + "/customer-scorecard").param("companyId", s.w().companyB()))
        .andExpect(status().isForbidden());
  }

  @Test
  void invalidInputsAreRejectedAndEveryReportExports() throws Exception {
    Seed s = seed();
    send(
            s.w().t(),
            null,
            get(BASE + "/trip-profitability")
                .param("from", TODAY.toString())
                .param("to", TODAY.minusDays(1).toString()))
        .andExpect(status().isUnprocessableEntity());
    send(
            s.w().t(),
            null,
            get(BASE + "/trip-profitability")
                .param("from", TODAY.minusYears(6).toString())
                .param("to", TODAY.toString()))
        .andExpect(status().isUnprocessableEntity());
    send(
            s.w().t(),
            null,
            get(BASE + "/export").param("report", "TRIP_PROFITABILITY").param("format", "doc"))
        .andExpect(status().isBadRequest());
    send(s.w().t(), null, get(BASE + "/export").param("report", "NOPE").param("format", "csv"))
        .andExpect(status().isBadRequest());
    for (String kind :
        List.of(
            "TRIP_PROFITABILITY",
            "TRAILER_USAGE",
            "INTERNATIONAL_TRIPS",
            "CUSTOMER_TREND",
            "PRICE_COMPLIANCE",
            "CUSTOMER_SCORECARD")) {
      assertThat(export(s.w(), null, kind, "xlsx", Map.of())).isNotEmpty();
      assertThat(export(s.w(), null, kind, "pdf", Map.of())).isNotEmpty();
      assertThat(new String(export(s.w(), null, kind, "csv", Map.of()), StandardCharsets.UTF_8))
          .isNotBlank();
    }
  }

  @Test
  void priceComplianceMarksMissingTariffInsteadOfFailing() throws Exception {
    Seed s = seed();
    String v4 = docVehicle(s.w(), "34TM04", s.w().a1(), "TRUCK");
    String d4 = driver(s.w(), "TM4");
    JsonNode noTariff = shipment(s.w(), s.w().a1(), s.customer(), "7500", START);
    String s4 = noTariff.get("id").asText();
    assign(s.w(), noTariff, Map.of("vehicleId", v4, "driverId", d4));
    deliverAndInvoice(s.w(), s4, START.plus(1, ChronoUnit.DAYS));
    update(
        s.w(),
        "update %s.shipment set origin = 'İzmir', destination = 'Van' where id = ?",
        uuid(s4));
    try {
      JsonNode grid = report(s.w(), null, "/price-compliance", Map.of());
      assertThat(cell(grid, "shipment", numberOf(s, s4), "status").asText())
          .isEqualTo("Tarife yok");
      assertThat(cell(grid, "shipment", numberOf(s, s.s1()), "status").asText())
          .contains("Tarife üstü");
    } finally {
      update(s.w(), "update %s.freight_invoice set deleted = true where shipment_id = ?", uuid(s4));
      update(s.w(), "update %s.shipment set deleted = true where id = ?", uuid(s4));
    }
  }

  // ------------------------------------------------------------------------------ yardımcılar

  private String numberOf(Seed s, String shipmentId) {
    return (String)
        row(s.w(), "select number from %s.shipment where id = ?", uuid(shipmentId)).get("number");
  }
}
