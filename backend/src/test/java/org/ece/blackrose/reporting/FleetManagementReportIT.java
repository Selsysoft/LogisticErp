package org.ece.blackrose.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.junit.jupiter.api.Test;

/**
 * P11-B56 · Araç, yakıt ve sürücü yönetim raporları (R.28, R.29, R.34, R.74, R.39, R.42, R.44).
 * Ortak veri seti: v1 (sefer + sürücü, ceza), v3 (yakıt, bakım, lastik, onarım, arıza, kaza), v2 (B
 * şirketi, istasyonlu kasa alımı), v4 (v3 ile aynı gün/litre kasa alımı), bir yakıt ekstresi, bir
 * harcırah ve avans.
 */
class FleetManagementReportIT extends ManagementReportTestSupport {

  private record Seed(
      World w,
      UUID station,
      String v1,
      String v2,
      String v3,
      String v4,
      String driver,
      String fine) {}

  private static Seed seed;

  private synchronized Seed seed() throws Exception {
    if (seed != null) {
      return seed;
    }
    World w = world("fm");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID stationAccount = account(w, AccountType.SUPPLIER, null);
    String v1 = docVehicle(w, "34FM01", w.a1(), "TRUCK");
    String v2 = plainVehicle(w, "34FM02", w.b1(), "TRUCK");
    String v3 = plainVehicle(w, "34FM03", w.a1(), "TRUCK");
    String v4 = plainVehicle(w, "34FM04", w.a1(), "TRUCK");
    String d1 = driver(w, "FM1");
    update(w, "update %s.vehicle set model_year = 2020 where id = ?", uuid(v3));

    JsonNode shipment = shipment(w, w.a1(), customer, "10000", START);
    String s1 = shipment.get("id").asText();
    assign(w, shipment, Map.of("vehicleId", v1, "driverId", d1));
    deliverAndInvoice(w, s1, START.plus(2, ChronoUnit.DAYS));
    update(w, "update %s.shipment_leg set actual_km = 400 where shipment_id = ?", uuid(s1));

    String station =
        id(
            sendJson(
                w.t(),
                null,
                post("/api/v1/fleet/fuel-stations"),
                Map.of("name", "Shell Gebze", "accountId", stationAccount.toString())));
    sendJson(
            w.t(),
            null,
            post("/api/v1/fleet/fuel-statements"),
            statement(
                w,
                station,
                List.of(
                    fuelLine("34FM01", TODAY.minusDays(8), "100", "3000", "10000", "R-1"),
                    fuelLine("34FM01", TODAY.minusDays(3), "120", "3600", "10500", "R-2"),
                    fuelLine("34FM03", TODAY.minusDays(5), "50", "1500", null, "R-3"))))
        .andExpect(status().isCreated());
    cashFuel(w, v2, w.b1(), w.fundB1(), TODAY.minusDays(2), "40", "2000", "100");
    cashFuel(w, v4, w.a1(), w.fundA1(), TODAY.minusDays(5), "50", "1500", "50");
    update(
        w,
        "update %s.vehicle_expense set fuel_station_id = ? where kind = 'FUEL'"
            + " and fuel_statement_id is null and vehicle_id in (?, ?)",
        uuid(station),
        uuid(v2),
        uuid(v4));

    service(w, v3, "PERIODIC_MAINTENANCE", 20, "1000", "600", "2000", TODAY.minusDays(5));
    service(w, v3, "PERIODIC_MAINTENANCE", 4, "2300", "700", "3300", TODAY.plusDays(30));
    service(w, v3, "PERIODIC_MAINTENANCE", 1, "3200", "800", "4200", TODAY.plusDays(60));
    service(w, v3, "TYRE_SERVICE", 0, "3250", "500", null, null);
    service(w, v3, "REPAIR", 3, "2400", "900", null, null);

    Instant occurred = Instant.now().minus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES);
    breakdown(
        w,
        v3,
        "ENGINE",
        occurred,
        occurred.plus(1, ChronoUnit.HOURS),
        occurred.plus(10, ChronoUnit.HOURS));
    breakdown(
        w,
        v4,
        "BRAKE",
        Instant.now().minus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES),
        null,
        null);

    // Ceza (sürücüye yansıtılır) ve kaza.
    JsonNode fine = incident(w, v1, "TRAFFIC_FINE", "500", TODAY.minusDays(2), d1);
    String fineId = fine.get("id").asText();
    sendJson(
            w.t(),
            null,
            post("/api/v1/fleet/incidents/" + fineId + "/driver-share"),
            Map.of("amount", "300", "date", TODAY.toString()))
        .andExpect(status().isOk());
    incident(w, v3, "ACCIDENT", "1000", TODAY.minusDays(1), null);

    // Harcırah (avans mahsuplu) ve ödenmiş avans.
    Map<String, Object> advance = new LinkedHashMap<>();
    advance.put("driver_id", uuid(d1));
    advance.put("company_id", w.companyAId());
    advance.put("branch_id", uuid(w.a1()));
    advance.put("kind", "TRIP");
    advance.put("amount", new BigDecimal("1000"));
    advance.put("currency", "TRY");
    advance.put("status", "PAID");
    advance.put("channel", "OFFICE");
    advance.put("shipment_id", uuid(s1));
    advance.put("paid_at", Timestamp.from(Instant.now().minus(1, ChronoUnit.DAYS)));
    advance.put("settlement_id", settlementOfAnyExpense(w));
    UUID advanceId = insert(w, "driver_advance_request", advance);
    Map<String, Object> perDiem = new LinkedHashMap<>();
    perDiem.put("shipment_id", uuid(s1));
    perDiem.put("driver_id", uuid(d1));
    perDiem.put("account_id", customer);
    perDiem.put("company_id", w.companyAId());
    perDiem.put("branch_id", uuid(w.a1()));
    perDiem.put("scope", "DOMESTIC");
    perDiem.put("days", 3);
    perDiem.put("amount", new BigDecimal("900"));
    perDiem.put("currency", "TRY");
    perDiem.put("approval_date", TODAY.minusDays(2));
    perDiem.put("status", "APPROVED");
    perDiem.put("advance_request_id", advanceId);
    perDiem.put("offset_amount", new BigDecimal("200"));
    insert(w, "per_diem", perDiem);

    seed = new Seed(w, uuid(station), v1, v2, v3, v4, d1, fineId);
    return seed;
  }

  // ------------------------------------------------------------------------------- R.28

  @Test
  void vehicleTcoSumsMaintenanceTyreAndCostPerKm() throws Exception {
    Seed s = seed();
    JsonNode grid = report(s.w(), null, "/vehicle-tco", Map.of("vehicleId", s.v3()));
    assertThat(grid.get("rows")).hasSize(1);
    assertThat(cell(grid, "plate", "34FM03", "age").asInt()).isEqualTo(TO.getYear() - 2020);
    assertThat(cell(grid, "plate", "34FM03", "maintenance").decimalValue())
        .isEqualByComparingTo("4000"); // 2100 bakım + 900 onarım + 1000 kaza (onarım türü)
    assertThat(cell(grid, "plate", "34FM03", "tyre").decimalValue()).isEqualByComparingTo("500");
    assertThat(cell(grid, "plate", "34FM03", "last12").decimalValue()).isEqualByComparingTo("4500");
    assertThat(cell(grid, "plate", "34FM03", "total").decimalValue()).isEqualByComparingTo("6000");
    assertThat(cell(grid, "plate", "34FM03", "purchase").asText()).isEqualTo("Veri yok");
    assertThat(cell(grid, "plate", "34FM03", "perKm").isNull()).isFalse();
    JsonNode all = report(s.w(), null, "/vehicle-tco", Map.of());
    assertThat(all.get("rows")).hasSize(4);
    // Seferli araçta son 12 ay km ve bakım/km hesaplanır.
    assertThat(cell(all, "plate", "34FM01", "km12").decimalValue()).isEqualByComparingTo("400");
    assertThat(
            report(s.w(), null, "/vehicle-tco", Map.of("companyId", s.w().companyB())).get("rows"))
        .hasSize(1);
  }

  // ------------------------------------------------------------------------------- R.29

  @Test
  void breakdownsComputeDowntimeMttrMtbfAndRepairCost() throws Exception {
    Seed s = seed();
    JsonNode grid = report(s.w(), null, "/breakdowns", Map.of());
    assertThat(grid.get("rows")).hasSize(2);
    assertThat(cell(grid, "plate", "34FM03", "count").asInt()).isEqualTo(1);
    assertThat(cell(grid, "plate", "34FM03", "downtime").decimalValue()).isEqualByComparingTo("10");
    assertThat(cell(grid, "plate", "34FM03", "mttr").decimalValue()).isEqualByComparingTo("10");
    assertThat(cell(grid, "plate", "34FM03", "mtbf").decimalValue().signum()).isPositive();
    assertThat(cell(grid, "plate", "34FM03", "repair").decimalValue()).isEqualByComparingTo("900");
    assertThat(cell(grid, "plate", "34FM03", "types").asText()).isEqualTo("ENGINE");
    // Açık arıza: MTTR yok, açık sayısı 1, duruş bugüne kadar.
    assertThat(cell(grid, "plate", "34FM04", "open").asInt()).isEqualTo(1);
    assertThat(cell(grid, "plate", "34FM04", "mttr").isNull()).isTrue();
    assertThat(cell(grid, "plate", "34FM04", "downtime").decimalValue().signum()).isPositive();
    assertThat(report(s.w(), null, "/breakdowns", Map.of("vehicleId", s.v4())).get("rows"))
        .hasSize(1);
  }

  // ------------------------------------------------------------------------------- R.34

  @Test
  void fuelReconciliationListsStatementsUnmatchedReceiptsAndPlateDifference() throws Exception {
    Seed s = seed();
    JsonNode grid = report(s.w(), null, "/fuel-reconciliation", Map.of());
    assertThat(grid.get("rows")).hasSize(3);
    int kind = col(grid, "kind");
    JsonNode statement = null;
    JsonNode v2Row = null;
    JsonNode v4Row = null;
    for (JsonNode row : grid.get("rows")) {
      if ("Ekstre".equals(row.get(kind).asText())) {
        statement = row;
      } else if ("34FM02".equals(row.get(col(grid, "plate")).asText())) {
        v2Row = row;
      } else {
        v4Row = row;
      }
    }
    assertThat(statement.get(col(grid, "statementLiters")).decimalValue())
        .isEqualByComparingTo("270");
    assertThat(statement.get(col(grid, "literDiff")).decimalValue()).isEqualByComparingTo("0");
    assertThat(statement.get(col(grid, "amountDiff")).decimalValue()).isEqualByComparingTo("0");
    assertThat(statement.get(col(grid, "statementAmount")).decimalValue())
        .isEqualByComparingTo("8100");
    assertThat(statement.get(col(grid, "note")).asText()).isEqualTo("Uyumlu");
    assertThat(v2Row.get(col(grid, "note")).asText()).isEqualTo("Ekstrede yok");
    assertThat(v2Row.get(col(grid, "recordedAmount")).decimalValue()).isEqualByComparingTo("2000");
    assertThat(v4Row.get(col(grid, "note")).asText()).contains("34FM03");
    assertThat(
            report(s.w(), null, "/fuel-reconciliation", Map.of("companyId", s.w().companyB()))
                .get("rows"))
        .hasSize(1);
  }

  // ------------------------------------------------------------------------------- R.74

  @Test
  void fuelDiscountComparesAgreedAndAppliedRate() throws Exception {
    Seed s = seed();
    update(w(s), "update %s.fuel_station set discount_rate = 10 where id = ?", s.station());
    JsonNode low = report(s.w(), null, "/fuel-discount", Map.of());
    assertThat(cell(low, "station", "Shell Gebze", "agreed").decimalValue())
        .isEqualByComparingTo("10");
    assertThat(cell(low, "station", "Shell Gebze", "liters").decimalValue())
        .isEqualByComparingTo("270");
    assertThat(cell(low, "station", "Shell Gebze", "average").decimalValue())
        .isEqualByComparingTo("30");
    assertThat(cell(low, "station", "Shell Gebze", "applied").decimalValue())
        .isEqualByComparingTo("6.9");
    assertThat(cell(low, "station", "Shell Gebze", "diff").decimalValue())
        .isEqualByComparingTo("-3.1");
    assertThat(cell(low, "station", "Shell Gebze", "state").asText()).isEqualTo("İskonto düşük");
    update(w(s), "update %s.fuel_station set discount_rate = 5 where id = ?", s.station());
    JsonNode ok = report(s.w(), null, "/fuel-discount", Map.of("stationId", s.station()));
    assertThat(cell(ok, "station", "Shell Gebze", "state").asText()).isEqualTo("Uyumlu");
    update(w(s), "update %s.fuel_station set discount_rate = null where id = ?", s.station());
    JsonNode none = report(s.w(), null, "/fuel-discount", Map.of());
    assertThat(cell(none, "station", "Shell Gebze", "state").asText())
        .isEqualTo("Anlaşma oranı tanımsız");
    JsonNode quiet =
        report(
            s.w(),
            null,
            "/fuel-discount",
            Map.of("from", TODAY.minusDays(200).toString(), "to", TODAY.minusDays(150).toString()));
    assertThat(cell(quiet, "station", "Shell Gebze", "state").asText())
        .isEqualTo("Dönemde ekstre yok");
  }

  // ------------------------------------------------------------------------------- R.39

  @Test
  void driverLedgerAgreesWithTheDriverLedgerEndpoint() throws Exception {
    Seed s = seed();
    JsonNode grid = report(s.w(), null, "/driver-ledger", Map.of());
    assertThat(cell(grid, "driver", "Sürücü FM1", "trips").asInt()).isEqualTo(1);
    JsonNode summary =
        body(send(
                    s.w().t(),
                    null,
                    get("/api/v1/fleet/drivers/" + s.driver() + "/ledger")
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isOk()))
            .get("summary");
    assertThat(cell(grid, "driver", "Sürücü FM1", "km").decimalValue())
        .isEqualByComparingTo(summary.get("totalKm").decimalValue());
    assertThat(cell(grid, "driver", "Sürücü FM1", "expense").decimalValue())
        .isEqualByComparingTo(summary.get("expenseTl").decimalValue());
    assertThat(report(s.w(), null, "/driver-ledger", Map.of("driverId", s.driver())).get("rows"))
        .hasSize(1);
  }

  // ------------------------------------------------------------------------------- R.42

  @Test
  void perDiemAndAdvanceShowOffsetAndNetPayable() throws Exception {
    Seed s = seed();
    JsonNode grid = report(s.w(), null, "/per-diem-advance", Map.of());
    assertThat(grid.get("rows")).hasSize(2);
    int kind = col(grid, "kind");
    for (JsonNode row : grid.get("rows")) {
      if ("Harcırah".equals(row.get(kind).asText())) {
        assertThat(row.get(col(grid, "amount")).decimalValue()).isEqualByComparingTo("900");
        assertThat(row.get(col(grid, "offset")).decimalValue()).isEqualByComparingTo("200");
        assertThat(row.get(col(grid, "net")).decimalValue()).isEqualByComparingTo("700");
        assertThat(row.get(col(grid, "scope")).asText()).isEqualTo("Yurt içi");
        assertThat(row.get(col(grid, "days")).asInt()).isEqualTo(3);
      } else {
        assertThat(row.get(col(grid, "kind")).asText()).startsWith("Avans");
        assertThat(row.get(col(grid, "amount")).decimalValue()).isEqualByComparingTo("1000");
      }
    }
    assertThat(total(grid, "offset").decimalValue()).isEqualByComparingTo("200");
    assertThat(total(grid, "currency").asText()).isEqualTo("TRY");
    assertThat(
            report(s.w(), null, "/per-diem-advance", Map.of("companyId", s.w().companyB()))
                .get("rows"))
        .isEmpty();
  }

  @Test
  void perDiemTotalsAreNotMixedAcrossCurrencies() throws Exception {
    Seed s = seed();
    // Aynı sefer + ayrı sürücü (sefer/sürücü başına tek etkin hak ediş); sonda silinir.
    String other = driver(s.w(), "FM9");
    Map<String, Object> abroad = new LinkedHashMap<>();
    abroad.put(
        "shipment_id",
        row(s.w(), "select shipment_id from %s.per_diem where deleted = false limit 1")
            .get("shipment_id"));
    abroad.put("driver_id", uuid(other));
    abroad.put("account_id", account(s.w(), AccountType.CUSTOMER, null));
    abroad.put("company_id", s.w().companyAId());
    abroad.put("branch_id", uuid(s.w().a1()));
    abroad.put("scope", "ABROAD");
    abroad.put("days", 2);
    abroad.put("amount", new BigDecimal("150"));
    abroad.put("currency", "EUR");
    abroad.put("approval_date", TODAY.minusDays(1));
    abroad.put("status", "APPROVED");
    UUID id = insert(s.w(), "per_diem", abroad);
    try {
      JsonNode grid = report(s.w(), null, "/per-diem-advance", Map.of());
      assertThat(grid.get("rows")).hasSize(3);
      // EUR ile TRY tek hücrede toplanmaz: toplam satırı tutar vermez, not açıklar.
      assertThat(total(grid, "amount").isNull()).isTrue();
      assertThat(total(grid, "net").isNull()).isTrue();
      assertThat(grid.get("notes").toString()).contains("birden çok para birimi");
    } finally {
      update(s.w(), "update %s.per_diem set deleted = true where id = ?", id);
      update(s.w(), "update %s.driver set deleted = true where id = ?", uuid(other));
    }
  }

  @Test
  void perDiemAdvanceUsesSettlementDateAndIncludesDriverPerDiemPayments() throws Exception {
    Seed s = seed();
    UUID settlementId = UUID.randomUUID();
    Map<String, Object> settlement = new LinkedHashMap<>();
    settlement.put("id", settlementId);
    settlement.put("type", "PAYMENT");
    settlement.put("method", "CASH");
    settlement.put("branch_id", uuid(s.w().a1()));
    settlement.put("company_id", uuid(s.w().companyA()));
    settlement.put("fund_account_id", uuid(s.w().fundA1()));
    settlement.put("amount", new BigDecimal("300"));
    settlement.put("currency", "TRY");
    settlement.put("settlement_date", TODAY.minusDays(20));
    settlement.put("status", "POSTED");
    settlement.put("idempotency_key", "it-adv-settle-" + settlementId);
    insert(s.w(), "settlement", settlement);

    Map<String, Object> adv = new LinkedHashMap<>();
    adv.put("request_no", "AV-IT-" + s.w().t());
    adv.put("driver_id", uuid(s.driver()));
    adv.put("company_id", uuid(s.w().companyA()));
    adv.put("branch_id", uuid(s.w().a1()));
    adv.put("kind", "TRIP");
    adv.put("amount", new BigDecimal("300"));
    adv.put("currency", "TRY");
    adv.put("status", "PAID");
    adv.put("channel", "OFFICE");
    adv.put("requested_at", Timestamp.from(Instant.now()));
    adv.put("paid_at", Timestamp.from(Instant.now()));
    adv.put("pay_count", 1);
    adv.put("settlement_id", settlementId);
    UUID advId = insert(s.w(), "driver_advance_request", adv);

    Map<String, Object> payment = new LinkedHashMap<>();
    payment.put("driver_id", uuid(s.driver()));
    payment.put("company_id", uuid(s.w().companyA()));
    payment.put("branch_id", uuid(s.w().a1()));
    payment.put("kind", "PER_DIEM");
    payment.put("amount", new BigDecimal("450"));
    payment.put("currency", "TRY");
    payment.put("payment_date", TODAY.minusDays(18));
    payment.put("status", "POSTED");
    UUID payId = insert(s.w(), "driver_payment", payment);

    try {
      JsonNode grid =
          report(
              s.w(),
              null,
              "/per-diem-advance",
              Map.of("from", TODAY.minusDays(25).toString(), "to", TODAY.minusDays(15).toString()));
      assertThat(grid.get("rows")).hasSize(2);
      assertThat(cell(grid, "kind", "Avans (ödenmiş)", "date").asText())
          .isEqualTo(TODAY.minusDays(20).toString());
      assertThat(cell(grid, "kind", "Harcırah ödemesi", "date").asText())
          .isEqualTo(TODAY.minusDays(18).toString());
      assertThat(total(grid, "amount").decimalValue()).isEqualByComparingTo("450");
      assertThat(total(grid, "net").decimalValue()).isEqualByComparingTo("450");
    } finally {
      update(s.w(), "update %s.driver_advance_request set deleted = true where id = ?", advId);
      update(s.w(), "update %s.driver_payment set deleted = true where id = ?", payId);
      update(s.w(), "update %s.settlement set deleted = true where id = ?", settlementId);
    }
  }

  // ------------------------------------------------------------------------------- R.44

  @Test
  void incidentsListFinesAccidentsAndDriverShare() throws Exception {
    Seed s = seed();
    JsonNode grid = report(s.w(), null, "/incidents", Map.of());
    assertThat(grid.get("rows")).hasSize(2);
    assertThat(cell(grid, "plate", "34FM01", "type").asText()).isEqualTo("Trafik cezası");
    assertThat(cell(grid, "plate", "34FM01", "amount").decimalValue()).isEqualByComparingTo("500");
    assertThat(cell(grid, "plate", "34FM01", "driver").asText()).isEqualTo("Sürücü FM1");
    assertThat(cell(grid, "plate", "34FM01", "driverShare").decimalValue())
        .isEqualByComparingTo("300");
    assertThat(cell(grid, "plate", "34FM03", "type").asText()).isEqualTo("Kaza");
    assertThat(cell(grid, "plate", "34FM03", "driverShare").decimalValue())
        .isEqualByComparingTo("0");
    assertThat(total(grid, "amount").decimalValue()).isEqualByComparingTo("1500");
    assertThat(report(s.w(), null, "/incidents", Map.of("driverId", s.driver())).get("rows"))
        .hasSize(1);
    assertThat(report(s.w(), null, "/incidents", Map.of("vehicleId", s.v3())).get("rows"))
        .hasSize(1);
  }

  // --------------------------------------------------------- maske, yetki, kapsam, dışa aktarım

  @Test
  void moneyColumnsDisappearWithoutFinancialView() throws Exception {
    Seed s = seed();
    String plain = roleUser(s.w(), List.of("REPORT_VIEW", "FLEET_VIEW", "BRANCH_VIEW"), null);
    for (String path :
        List.of(
            "/vehicle-tco",
            "/breakdowns",
            "/fuel-reconciliation",
            "/fuel-discount",
            "/driver-ledger",
            "/incidents")) {
      JsonNode grid = report(s.w(), plain, path, Map.of());
      for (JsonNode c : grid.get("columns")) {
        assertThat(c.get("type").asText()).as(path).isNotEqualTo("money");
      }
    }
    JsonNode tco = report(s.w(), plain, "/vehicle-tco", Map.of());
    assertThat(col(tco, "total")).isEqualTo(-1);
    assertThat(col(tco, "km")).isNotEqualTo(-1);
    assertThat(col(report(s.w(), plain, "/incidents", Map.of()), "driverShare")).isEqualTo(-1);
    try (XSSFWorkbook book =
        new XSSFWorkbook(
            new ByteArrayInputStream(export(s.w(), plain, "VEHICLE_TCO", "xlsx", Map.of())))) {
      Sheet sheet = book.getSheetAt(0);
      assertThat((int) sheet.getRow(3).getLastCellNum()).isEqualTo(tco.get("columns").size());
    }
  }

  @Test
  void permissionsAndScopeAreEnforced() throws Exception {
    Seed s = seed();
    String noFleet = roleUser(s.w(), List.of("REPORT_VIEW", "SHIPMENT_VIEW"), null);
    String noReport = roleUser(s.w(), List.of("FLEET_VIEW"), null);
    String fleetOnly = roleUser(s.w(), List.of("REPORT_VIEW", "FLEET_VIEW"), null);
    for (String path :
        List.of(
            "/vehicle-tco",
            "/breakdowns",
            "/fuel-reconciliation",
            "/fuel-discount",
            "/driver-ledger",
            "/per-diem-advance",
            "/incidents")) {
      send(s.w().t(), noFleet, get(BASE + path)).andExpect(status().isForbidden());
      send(s.w().t(), noReport, get(BASE + path)).andExpect(status().isForbidden());
    }
    // Harcırah/avans personel finans izni ister; yalnız filo izni yetmez (rapor ve dışa aktarım).
    send(s.w().t(), fleetOnly, get(BASE + "/per-diem-advance")).andExpect(status().isForbidden());
    send(
            s.w().t(),
            fleetOnly,
            get(BASE + "/export").param("report", "PER_DIEM_ADVANCE").param("format", "csv"))
        .andExpect(status().isForbidden());
    send(
            s.w().t(),
            noFleet,
            get(BASE + "/export").param("report", "VEHICLE_TCO").param("format", "csv"))
        .andExpect(status().isForbidden());
    send(s.w().t(), fleetOnly, get(BASE + "/vehicle-tco")).andExpect(status().isOk());
    String payroll =
        roleUser(
            s.w(),
            List.of("REPORT_VIEW", "FLEET_VIEW", "FINANCE_EMPLOYEE_VIEW", "PAYROLL_VIEW"),
            null);
    send(s.w().t(), payroll, get(BASE + "/per-diem-advance")).andExpect(status().isOk());
    // Tutarlar maaş tarafıdır: FLEET_EDIT'li operasyon rolü PAYROLL_VIEW olmadan göremez.
    String fleetEditor = roleUser(s.w(), List.of("REPORT_VIEW", "FLEET_VIEW", "FLEET_EDIT"), null);
    send(s.w().t(), fleetEditor, get(BASE + "/per-diem-advance")).andExpect(status().isForbidden());
    send(
            s.w().t(),
            fleetEditor,
            get(BASE + "/export").param("report", "PER_DIEM_ADVANCE").param("format", "csv"))
        .andExpect(status().isForbidden());
    String driverToken = userWithRole(s.w(), "drv", "DRIVER");
    send(s.w().t(), driverToken, get(BASE + "/incidents")).andExpect(status().isForbidden());

    // LIMITED: yalnız A1; B şirketi/b1 iş yeri 403, B şirketi aracı yok.
    String limited =
        roleUser(
            s.w(),
            List.of("REPORT_VIEW", "FLEET_VIEW", "FINANCIAL_VIEW", "BRANCH_VIEW"),
            s.w().a1());
    assertThat(report(s.w(), limited, "/vehicle-tco", Map.of()).get("rows")).hasSize(3);
    assertThat(report(s.w(), limited, "/fuel-reconciliation", Map.of()).get("rows")).hasSize(2);
    send(s.w().t(), limited, get(BASE + "/breakdowns").param("branchId", s.w().b1()))
        .andExpect(status().isForbidden());
    send(s.w().t(), limited, get(BASE + "/incidents").param("companyId", s.w().companyB()))
        .andExpect(status().isForbidden());
  }

  @Test
  void invalidInputsAreRejectedAndEveryReportExports() throws Exception {
    Seed s = seed();
    send(
            s.w().t(),
            null,
            get(BASE + "/incidents")
                .param("from", TODAY.toString())
                .param("to", TODAY.minusDays(1).toString()))
        .andExpect(status().isUnprocessableEntity());
    send(s.w().t(), null, get(BASE + "/export").param("report", "INCIDENTS").param("format", "doc"))
        .andExpect(status().isBadRequest());
    for (String kind :
        List.of(
            "VEHICLE_TCO",
            "BREAKDOWNS",
            "FUEL_RECONCILIATION",
            "FUEL_DISCOUNT",
            "DRIVER_LEDGER",
            "PER_DIEM_ADVANCE",
            "INCIDENTS")) {
      assertThat(export(s.w(), null, kind, "xlsx", Map.of())).isNotEmpty();
      assertThat(export(s.w(), null, kind, "pdf", Map.of())).isNotEmpty();
      assertThat(new String(export(s.w(), null, kind, "csv", Map.of()), StandardCharsets.UTF_8))
          .isNotBlank();
    }
  }

  // ------------------------------------------------------------------------------ yardımcılar

  private static World w(Seed s) {
    return s.w();
  }

  private UUID settlementOfAnyExpense(World w) {
    return (UUID)
        row(
                w,
                "select settlement_id from %s.vehicle_expense where settlement_id is not null"
                    + " limit 1")
            .get("settlement_id");
  }

  private void breakdown(
      World w, String vehicle, String type, Instant occurred, Instant in, Instant out) {
    Map<String, Object> row = new LinkedHashMap<>();
    row.put("branch_id", uuid(w.a1()));
    row.put("vehicle_id", uuid(vehicle));
    row.put("breakdown_type", type);
    row.put("occurred_at", Timestamp.from(occurred));
    row.put("location_kind", "ON_ROAD");
    if (in != null) {
      row.put("service_in_at", Timestamp.from(in));
    }
    if (out != null) {
      row.put("service_out_at", Timestamp.from(out));
    }
    insert(w, "vehicle_breakdown", row);
  }

  private void cashFuel(
      World w,
      String vehicle,
      String branch,
      String fund,
      LocalDate date,
      String liters,
      String amount,
      String km)
      throws Exception {
    Map<String, Object> cash = new HashMap<>();
    cash.put("kind", "FUEL");
    cash.put("date", date.toString());
    cash.put("branchId", branch);
    cash.put("paidBy", "FUND");
    cash.put("fundAccountId", fund);
    cash.put("money", Map.of("amount", amount, "currency", "TRY"));
    cash.put("liters", liters);
    cash.put("odometerKm", km);
    sendJson(w.t(), null, post("/api/v1/fleet/vehicles/" + vehicle + "/expenses"), cash)
        .andExpect(status().isCreated());
  }

  private static Map<String, Object> fuelLine(
      String plate, LocalDate date, String liters, String amount, String km, String receipt) {
    Map<String, Object> line = new HashMap<>();
    line.put("plate", plate);
    line.put("date", date.toString());
    line.put("liters", liters);
    line.put("amount", amount);
    if (km != null) {
      line.put("odometerKm", km);
    }
    line.put("receiptNo", receipt);
    return line;
  }

  private static Map<String, Object> statement(
      World w, String station, List<Map<String, Object>> lines) {
    Map<String, Object> body = new HashMap<>();
    body.put("stationId", station);
    body.put("branchId", w.a1());
    body.put("periodFrom", TODAY.minusDays(10).toString());
    body.put("periodTo", TODAY.toString());
    body.put("currency", "TRY");
    body.put("lines", lines);
    return body;
  }

  private void service(
      World w,
      String vehicle,
      String type,
      int daysAgo,
      String km,
      String amount,
      String nextKm,
      LocalDate nextDate)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("vehicleId", vehicle);
    body.put("branchId", w.a1());
    body.put("type", type);
    body.put("date", TODAY.minusDays(daysAgo).toString());
    body.put("odometerKm", km);
    body.put("money", Map.of("amount", amount, "currency", "TRY"));
    body.put("paidBy", "FUND");
    body.put("fundAccountId", w.fundA1());
    body.put("serviceName", "Servis " + type);
    if (nextKm != null) {
      body.put("nextDueKm", nextKm);
    }
    if (nextDate != null) {
      body.put("nextDueDate", nextDate.toString());
    }
    sendJson(w.t(), null, post("/api/v1/fleet/maintenance/services"), body)
        .andExpect(status().isCreated());
  }
}
