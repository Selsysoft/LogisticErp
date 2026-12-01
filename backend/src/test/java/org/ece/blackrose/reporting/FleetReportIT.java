package org.ece.blackrose.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.ece.blackrose.finance.SettlementTestSupport;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.junit.jupiter.api.Test;

/**
 * P8-B7 · Araç, yakıt ve bakım raporları (R.24, R.25, R.27, R.31, R.32, R.35, R.36, R.72). Tek
 * ortak veri seti: iki şirket; v1 (sefer, yakıt ekstresi, onarım, poliçe), v3 (yakıt, bakım/lastik
 * servisleri), v4 (gecikmiş bakım), v2 (B şirketi, kasadan yakıt), bir dorse ve bir demirbaş.
 */
class FleetReportIT extends SettlementTestSupport {

  private static final String BASE = "/api/v1/reports/fleet";
  private static final LocalDate FROM = tenantToday().minusDays(30);
  private static final LocalDate TO = tenantToday().plusDays(1);
  private static final LocalDate FAR = tenantToday().plusDays(400);

  private record Seed(
      World w, UUID account, UUID station, UUID v1, UUID v2, UUID v3, UUID v4, UUID trailer) {}

  private static Seed seed;

  private synchronized Seed seed() throws Exception {
    if (seed != null) {
      return seed;
    }
    World w = world("fl");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID stationAccount = account(w, AccountType.SUPPLIER, null);
    String v1 = docVehicle(w, "34FR01", w.a1(), "TRUCK");
    String v2 = plainVehicle(w, "34FR02", w.b1(), "TRUCK");
    String v3 = plainVehicle(w, "34FR03", w.a1(), "TRUCK");
    String v4 = plainVehicle(w, "34FR04", w.a1(), "TRUCK");
    String trailer = docVehicle(w, "34FR90", w.a1(), "TRAILER");
    String d1 = driver(w, "FR1");

    // Sefer: v1 + dorse + sürücü, teslim ve faturalı (gelir yalnız çekiciye yazılır).
    Instant start = Instant.now().minus(5, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES);
    JsonNode shipment = shipment(w, w.a1(), customer, "10000", start);
    String shipmentId = shipment.get("id").asText();
    assign(w, shipment, Map.of("vehicleId", v1, "trailerId", trailer, "driverId", d1));
    deliverAndInvoice(w, shipmentId, start.plus(2, ChronoUnit.DAYS));

    // Yakıt: istasyon ekstresi (v1 iki, v3 bir satır) + v2 kasadan.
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
                    fuelLine("34FR01", TODAY.minusDays(8), "100", "3000", "10000", "R-1"),
                    fuelLine("34FR01", TODAY.minusDays(3), "120", "3600", "10500", "R-2"),
                    fuelLine("34FR03", TODAY.minusDays(5), "50", "1500", null, "R-3"))))
        .andExpect(status().isCreated());
    Map<String, Object> cash = new HashMap<>();
    cash.put("kind", "FUEL");
    cash.put("date", TODAY.minusDays(2).toString());
    cash.put("branchId", w.b1());
    cash.put("paidBy", "FUND");
    cash.put("fundAccountId", w.fundB1());
    cash.put("money", Map.of("amount", "2000", "currency", "TRY"));
    cash.put("liters", "40");
    cash.put("odometerKm", "100");
    sendJson(w.t(), null, post("/api/v1/fleet/vehicles/" + v2 + "/expenses"), cash)
        .andExpect(status().isCreated());

    // v1 onarım (KDV'siz 1200) ve poliçe (yıllık 3650 → günlük 10).
    Map<String, Object> repair = new HashMap<>();
    repair.put("kind", "REPAIR");
    repair.put("date", TODAY.minusDays(4).toString());
    repair.put("branchId", w.a1());
    repair.put("fundAccountId", w.fundA1());
    repair.put("money", Map.of("amount", "1200", "currency", "TRY"));
    sendJson(w.t(), null, post("/api/v1/fleet/vehicles/" + v1 + "/expenses"), repair)
        .andExpect(status().isCreated());
    LocalDate yearStart = TODAY.withDayOfYear(1);
    Map<String, Object> policy = new HashMap<>();
    policy.put("type", "TRAFFIC_INSURANCE");
    policy.put("startDate", yearStart.toString());
    policy.put("endDate", yearStart.plusYears(1).minusDays(1).toString());
    policy.put("paymentDate", TODAY.minusDays(20).toString());
    policy.put("insurerName", "Sigorta AŞ");
    policy.put("branchId", w.a1());
    policy.put("fundAccountId", w.fundA1());
    policy.put("money", Map.of("amount", "3650", "currency", "TRY"));
    sendJson(w.t(), null, post("/api/v1/fleet/vehicles/" + v1 + "/policies"), policy)
        .andExpect(status().isCreated());

    // v3 servisleri: plan1 geç, plan2 zamanında, plan3 açık, lastik servisi plan değil.
    service(w, v3, "PERIODIC_MAINTENANCE", 20, "1000", "600", "2000", TODAY.minusDays(5));
    service(w, v3, "PERIODIC_MAINTENANCE", 4, "2300", "700", "3300", TODAY.plusDays(30));
    service(w, v3, "PERIODIC_MAINTENANCE", 1, "3200", "800", "4200", TODAY.plusDays(60));
    service(w, v3, "TYRE_SERVICE", 0, "3250", "500", null, null);
    // v4: planlanan tarih geçti, sonraki bakım yok.
    service(w, v4, "PERIODIC_MAINTENANCE", 15, "800", "400", "1800", TODAY.minusDays(1));

    // Demirbaş v1'e zimmetli; 150 TL değerinde, 4 adet.
    Map<String, Object> asset = new HashMap<>();
    asset.put("name", "Reflektör");
    asset.put("category", "Ekipman");
    asset.put("quantity", 4);
    asset.put("branchId", w.a1());
    asset.put("value", Map.of("amount", "150", "currency", "TRY"));
    String assetId = id(sendJson(w.t(), null, post("/api/v1/fleet/assets"), asset));
    Map<String, Object> give = new HashMap<>();
    give.put("vehicleId", v1);
    give.put("quantity", 3);
    give.put("date", TODAY.toString());
    sendJson(w.t(), null, post("/api/v1/fleet/assets/" + assetId + "/assignments"), give)
        .andExpect(status().isCreated());

    seed =
        new Seed(
            w,
            stationAccount,
            UUID.fromString(station),
            UUID.fromString(v1),
            UUID.fromString(v2),
            UUID.fromString(v3),
            UUID.fromString(v4),
            UUID.fromString(trailer));
    return seed;
  }

  // ------------------------------------------------------------------------------- R.24

  @Test
  void vehicleProfitabilitySplitsExpenseKindsAndAgreesWithTheVehicleLedger() throws Exception {
    Seed s = seed();
    JsonNode report = report(s, null, "/vehicle-profitability", Map.of());
    JsonNode v1 = row(report, "plate", "34FR01");
    // Gider türü sütunları: yakıt 6600, onarım 1200 (bakım-onarım sütunu), poliçe payı > 0.
    assertThat(v1.get("fuelTl").decimalValue()).isEqualByComparingTo("6600");
    assertThat(v1.get("maintenanceTl").decimalValue()).isEqualByComparingTo("1200");
    assertThat(v1.get("tripCount").asInt()).isEqualTo(1);
    assertThat(v1.get("revenueTl").decimalValue()).isEqualByComparingTo("10000");
    assertThat(v1.get("policyTl").decimalValue()).isPositive();
    assertThat(v1.get("otherTl").decimalValue()).isEqualByComparingTo("0");
    assertThat(v1.get("expenseTl").decimalValue())
        .isEqualByComparingTo(
            v1.get("fuelTl")
                .decimalValue()
                .add(v1.get("maintenanceTl").decimalValue())
                .add(v1.get("policyTl").decimalValue()));
    assertThat(v1.get("netProfitTl").decimalValue())
        .isEqualByComparingTo(
            v1.get("revenueTl").decimalValue().subtract(v1.get("expenseTl").decimalValue()));
    assertThat(v1.get("litersPer100Km")).isNotNull();

    JsonNode v3 = row(report, "plate", "34FR03");
    assertThat(v3.get("maintenanceTl").decimalValue()).isEqualByComparingTo("2100");
    assertThat(v3.get("tyreTl").decimalValue()).isEqualByComparingTo("500");
    assertThat(v3.get("fuelTl").decimalValue()).isEqualByComparingTo("1500");

    // Satırların toplamı raporun toplamıdır.
    BigDecimal net = BigDecimal.ZERO;
    BigDecimal revenue = BigDecimal.ZERO;
    for (JsonNode r : report.get("rows")) {
      net = net.add(r.get("netProfitTl").decimalValue());
      revenue = revenue.add(r.get("revenueTl").decimalValue());
    }
    assertThat(report.get("netProfitTl").decimalValue()).isEqualByComparingTo(net);
    assertThat(report.get("revenueTl").decimalValue()).isEqualByComparingTo(revenue);
    // Dorse sefer gelirini ikinci kez almaz; filo geliri yönetim kârlılık raporunun araç
    // kırılımıyla (ProfitBasis) aynıdır.
    for (JsonNode r : report.get("rows")) {
      if ("34FR90".equals(r.get("plate").asText())) {
        assertThat(r.get("revenueTl").decimalValue()).isEqualByComparingTo("0");
      }
    }
    assertThat(report.get("revenueTl").decimalValue()).isEqualByComparingTo("10000");
    JsonNode basis =
        body(
            send(
                    s.w().t(),
                    null,
                    get("/api/v1/reports/profitability")
                        .param("group", "VEHICLE")
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isOk()));
    assertThat(basis.get("revenueTl").decimalValue())
        .isEqualByComparingTo(report.get("revenueTl").decimalValue());

    // Araç dökümü (P7-B3) başlığıyla aynı gelir; poliçe dışı gider aynı (v3'te poliçe yok).
    JsonNode ledger1 = ledgerSummary(s, s.v1());
    assertThat(ledger1.get("revenueTl").decimalValue())
        .isEqualByComparingTo(v1.get("revenueTl").decimalValue());
    JsonNode ledger3 = ledgerSummary(s, s.v3());
    assertThat(ledger3.get("expenseTl").decimalValue())
        .isEqualByComparingTo(v3.get("expenseTl").decimalValue());
    assertThat(ledger3.get("netProfitTl").decimalValue())
        .isEqualByComparingTo(v3.get("netProfitTl").decimalValue());
    assertThat(ledger1.get("totalKm").decimalValue())
        .isEqualByComparingTo(v1.get("totalKm").decimalValue());
    assertThat(ledger1.get("litersPer100Km").decimalValue())
        .isEqualByComparingTo(v1.get("litersPer100Km").decimalValue());

    // Süzgeçler: iş yeri, şirket, araç.
    assertThat(
            report(s, null, "/vehicle-profitability", Map.of("companyId", s.w().companyB()))
                .get("rows"))
        .hasSize(1);
    assertThat(report(s, null, "/vehicle-profitability", Map.of("vehicleId", s.v3())).get("rows"))
        .hasSize(1);
    assertThat(
            report(s, null, "/vehicle-profitability", Map.of("branchId", s.w().b1())).get("rows"))
        .hasSize(1);
  }

  // ------------------------------------------------------------------------------- R.25

  @Test
  void vehicleLedgerReportIsUnpagedAndExportsTheSameRows() throws Exception {
    Seed s = seed();
    JsonNode report =
        body(
            send(
                    s.w().t(),
                    null,
                    get(BASE + "/vehicle-ledger")
                        .param("vehicleId", s.v3().toString())
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isOk()));
    assertThat(report.get("summary").get("plate").asText()).isEqualTo("34FR03");
    assertThat(report.get("content").size()).isGreaterThanOrEqualTo(5);
    assertThat(report.get("totalElements").asLong()).isEqualTo(report.get("content").size());
    JsonNode expenses =
        body(
            send(
                    s.w().t(),
                    null,
                    get(BASE + "/vehicle-ledger")
                        .param("vehicleId", s.v3().toString())
                        .param("type", "EXPENSE")
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isOk()));
    assertThat(expenses.get("content").size()).isLessThan(report.get("content").size());
    try (XSSFWorkbook book =
        new XSSFWorkbook(
            new ByteArrayInputStream(
                export(s, null, "VEHICLE_LEDGER", "xlsx", Map.of("vehicleId", s.v3()))))) {
      Sheet sheet = book.getSheetAt(0);
      assertThat(sheet.getLastRowNum()).isGreaterThanOrEqualTo(report.get("content").size());
    }
    expect(
        send(
            s.w().t(),
            null,
            get(BASE + "/export").param("report", "VEHICLE_LEDGER").param("format", "csv")),
        400,
        "VEHICLE_REQUIRED");
    send(s.w().t(), null, get(BASE + "/vehicle-ledger")).andExpect(status().isBadRequest());
  }

  // ------------------------------------------------------------------------------- R.27

  @Test
  void inventoryListsVehiclesTrailersAndAssetsWithHolders() throws Exception {
    Seed s = seed();
    JsonNode all = report(s, null, "/inventory", Map.of());
    assertThat(all.get("vehicles").asLong()).isEqualTo(4);
    assertThat(all.get("trailers").asLong()).isEqualTo(1);
    assertThat(all.get("assets").asLong()).isEqualTo(1);
    assertThat(all.get("rows")).hasSize(6);
    JsonNode asset = row(all, "category", "ASSET");
    assertThat(asset.get("quantity").asLong()).isEqualTo(4);
    assertThat(asset.get("valueAmount").decimalValue()).isEqualByComparingTo("150");
    assertThat(asset.get("holders").asText()).contains("34FR01 x3");
    assertThat(row(all, "code", "34FR01").get("holders").asText()).contains("Reflektör x3");
    assertThat(row(all, "category", "TRAILER").get("code").asText()).isEqualTo("34FR90");
    assertThat(report(s, null, "/inventory", Map.of("kind", "TRAILER")).get("rows")).hasSize(1);
    assertThat(report(s, null, "/inventory", Map.of("kind", "ASSET")).get("rows")).hasSize(1);
    assertThat(report(s, null, "/inventory", Map.of("kind", "VEHICLE")).get("rows")).hasSize(4);
    assertThat(report(s, null, "/inventory", Map.of("companyId", s.w().companyB())).get("rows"))
        .hasSize(1);
  }

  // ------------------------------------------------------------------------------- R.72

  @Test
  void vehicleTripsGroupByVehicleAndDriver() throws Exception {
    Seed s = seed();
    JsonNode report = report(s, null, "/vehicle-trips", Map.of());
    JsonNode vehicle = null;
    for (JsonNode v : report.get("vehicles")) {
      if ("34FR01".equals(v.get("plate").asText())) {
        vehicle = v;
      }
    }
    assertThat(vehicle).isNotNull();
    assertThat(vehicle.get("tripCount").asInt()).isEqualTo(1);
    assertThat(vehicle.get("driverCount").asInt()).isEqualTo(1);
    JsonNode pair = row(report, "plate", "34FR01");
    assertThat(pair.get("driverName").asText()).isEqualTo("Sürücü FR1");
    assertThat(pair.get("tripCount").asInt()).isEqualTo(1);
    // Araç × sürücü dökümü P7-B3 uç sonucuyla aynı.
    JsonNode ledger =
        body(
            send(
                    s.w().t(),
                    null,
                    get("/api/v1/fleet/vehicles/" + s.v1() + "/driver-breakdown")
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isOk()));
    assertThat(ledger.get(0).get("tripCount").asInt()).isEqualTo(pair.get("tripCount").asInt());
  }

  // ------------------------------------------------------------------------------- R.31

  @Test
  void fuelPurchaseTotalEqualsTheStationAccountMovements() throws Exception {
    Seed s = seed();
    JsonNode report =
        report(s, null, "/fuel-purchases", Map.of("stationId", s.station().toString()));
    assertThat(report.get("rows")).hasSize(3);
    assertThat(report.get("amountTl").decimalValue()).isEqualByComparingTo("8100");
    assertThat(report.get("liters").decimalValue()).isEqualByComparingTo("270");
    // İstasyon toplamı = istasyon carisindeki hareketlerin toplamı (alacak, eksi bakiye).
    BigDecimal accountTotal = accountNet(s.w(), s.account()).negate();
    JsonNode station = report.get("stations").get(0);
    assertThat(station.get("onAccountTl").decimalValue()).isEqualByComparingTo(accountTotal);
    assertThat(station.get("amountTl").decimalValue()).isEqualByComparingTo(accountTotal);
    assertThat(station.get("station").asText()).isEqualTo("Shell Gebze");
    JsonNode first = row(report, "receiptNo", "R-1");
    assertThat(first.get("plate").asText()).isEqualTo("34FR01");
    assertThat(first.get("tlPerLiter").decimalValue()).isEqualByComparingTo("30");
    assertThat(first.get("statementLine").asBoolean()).isTrue();

    // Tüm yakıt: kasadan v2 alımı da gelir ama istasyon carisine yazılmaz.
    JsonNode everything = report(s, null, "/fuel-purchases", Map.of());
    assertThat(everything.get("rows")).hasSize(4);
    assertThat(everything.get("amountTl").decimalValue()).isEqualByComparingTo("10100");
    JsonNode cash = row(everything, "plate", "34FR02");
    assertThat(cash.get("paymentMethod").asText()).isEqualTo("FUND");
    assertThat(cash.get("station").isNull()).isTrue();
    assertThat(report(s, null, "/fuel-purchases", Map.of("vehicleId", s.v3())).get("rows"))
        .hasSize(1);
    assertThat(
            report(s, null, "/fuel-purchases", Map.of("companyId", s.w().companyB())).get("rows"))
        .hasSize(1);
    assertThat(report(s, null, "/fuel-purchases", Map.of("branchId", s.w().b1())).get("rows"))
        .hasSize(1);
  }

  // ------------------------------------------------------------------------------- R.32

  @Test
  void fuelConsumptionAgreesWithTheFuelAllocation() throws Exception {
    Seed s = seed();
    JsonNode report = report(s, null, "/fuel-consumption", Map.of());
    JsonNode v1 = row(report, "plate", "34FR01");
    JsonNode allocation =
        body(send(
                    s.w().t(),
                    null,
                    get("/api/v1/fleet/vehicles/" + s.v1() + "/fuel-allocation")
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isOk()))
            .get("summary");
    assertThat(v1.get("liters").decimalValue())
        .isEqualByComparingTo(allocation.get("totalLiters").decimalValue());
    assertThat(v1.get("km").decimalValue())
        .isEqualByComparingTo(allocation.get("totalKm").decimalValue());
    if (!allocation.get("litersPer100Km").isNull()) {
      assertThat(v1.get("litersPer100Km").decimalValue())
          .isEqualByComparingTo(allocation.get("litersPer100Km").decimalValue());
    }
    assertThat(report.get("months")).isNotEmpty();
    BigDecimal monthLiters = BigDecimal.ZERO;
    for (JsonNode month : report.get("months")) {
      monthLiters = monthLiters.add(month.get("liters").decimalValue());
    }
    assertThat(monthLiters).isEqualByComparingTo("310");
    // Ay fiyatı = KDV hariç tutar / litre (tüm filo: 10100 / 310).
    BigDecimal amount = BigDecimal.ZERO;
    for (JsonNode month : report.get("months")) {
      amount = amount.add(month.get("amountTl").decimalValue());
    }
    assertThat(amount).isEqualByComparingTo("10100");
  }

  // ------------------------------------------------------------------------------- R.35

  @Test
  void maintenancePlanComparesPlannedAndActualKmAndDate() throws Exception {
    Seed s = seed();
    JsonNode report = report(s, null, "/maintenance-plan", Map.of());
    assertThat(report.get("onTime").asLong()).isEqualTo(1);
    assertThat(report.get("late").asLong()).isEqualTo(1);
    assertThat(report.get("overdue").asLong()).isEqualTo(1);
    assertThat(report.get("open").asLong()).isEqualTo(1);
    assertThat(report.get("compliancePercent").decimalValue()).isEqualByComparingTo("50");
    JsonNode late = null;
    for (JsonNode r : report.get("rows")) {
      if ("LATE".equals(r.get("state").asText())) {
        late = r;
      }
    }
    assertThat(late).isNotNull();
    assertThat(late.get("plate").asText()).isEqualTo("34FR03");
    assertThat(late.get("plannedKm").decimalValue()).isEqualByComparingTo("2000");
    assertThat(late.get("doneKm").decimalValue()).isEqualByComparingTo("2300");
    assertThat(late.get("kmDelta").decimalValue()).isEqualByComparingTo("300");
    assertThat(late.get("dayDelta").asLong()).isEqualTo(1);
    JsonNode overdue = row(report, "state", "OVERDUE");
    assertThat(overdue.get("plate").asText()).isEqualTo("34FR04");
    assertThat(overdue.get("doneKm").isNull()).isTrue();
    assertThat(report(s, null, "/maintenance-plan", Map.of("vehicleId", s.v4())).get("rows"))
        .hasSize(1);
  }

  // ------------------------------------------------------------------------------- R.36

  @Test
  void maintenanceCostsListServiceRepairAndTyreExpenses() throws Exception {
    Seed s = seed();
    JsonNode report = report(s, null, "/maintenance-costs", Map.of());
    assertThat(report.get("maintenanceTl").decimalValue()).isEqualByComparingTo("2500");
    assertThat(report.get("repairTl").decimalValue()).isEqualByComparingTo("1200");
    assertThat(report.get("tyreTl").decimalValue()).isEqualByComparingTo("500");
    assertThat(report.get("netTl").decimalValue()).isEqualByComparingTo("4200");
    assertThat(report.get("rows")).hasSize(6);
    assertThat(row(report, "kind", "TIRE").get("serviceName").asText())
        .isEqualTo("Servis TYRE_SERVICE");
    // v3: araç dökümündeki bakım + onarım + lastik toplamıyla aynı.
    JsonNode v3 = report(s, null, "/maintenance-costs", Map.of("vehicleId", s.v3()));
    assertThat(v3.get("netTl").decimalValue()).isEqualByComparingTo("2600");
    JsonNode ledger3 = ledgerSummary(s, s.v3());
    assertThat(ledger3.get("expenseTl").decimalValue())
        .isEqualByComparingTo(
            v3.get("netTl").decimalValue().add(new BigDecimal("1500"))); // + yakıt
  }

  // ------------------------------------------------------------------- yetki, kapsam, dışa aktarım

  @Test
  void exportsAllReportsInEveryFormatAndMasksMoneyWithoutFinancialView() throws Exception {
    Seed s = seed();
    for (String kind :
        List.of(
            "VEHICLE_PROFITABILITY",
            "INVENTORY",
            "VEHICLE_TRIPS",
            "FUEL_PURCHASES",
            "FUEL_CONSUMPTION",
            "MAINTENANCE_PLAN",
            "MAINTENANCE_COSTS")) {
      assertThat(export(s, null, kind, "xlsx", Map.of())).isNotEmpty();
      assertThat(export(s, null, kind, "pdf", Map.of())).isNotEmpty();
      String csv = new String(export(s, null, kind, "csv", Map.of()), StandardCharsets.UTF_8);
      assertThat(csv).isNotBlank();
    }
    try (XSSFWorkbook book =
        new XSSFWorkbook(
            new ByteArrayInputStream(export(s, null, "FUEL_PURCHASES", "xlsx", Map.of())))) {
      Sheet sheet = book.getSheetAt(0);
      // Başlık satırı 4. satırda: mali yetkili 11 sütun.
      assertThat(sheet.getRow(3).getLastCellNum()).isEqualTo((short) 11);
    }

    String plain = roleUser(s.w(), List.of("REPORT_VIEW", "FLEET_VIEW", "BRANCH_VIEW"), null);
    JsonNode masked = report(s, plain, "/vehicle-profitability", Map.of());
    assertThat(masked.get("revenueTl").isNull()).isTrue();
    assertThat(masked.get("rows").get(0).get("expenseTl").isNull()).isTrue();
    assertThat(masked.get("rows").get(0).get("totalKm").isNull()).isFalse();
    assertThat(report(s, plain, "/fuel-purchases", Map.of()).get("amountTl").isNull()).isTrue();
    assertThat(report(s, plain, "/maintenance-costs", Map.of()).get("netTl").isNull()).isTrue();
    assertThat(
            row(report(s, plain, "/inventory", Map.of()), "category", "ASSET")
                .get("valueAmount")
                .isNull())
        .isTrue();
    try (XSSFWorkbook book =
        new XSSFWorkbook(
            new ByteArrayInputStream(export(s, plain, "FUEL_PURCHASES", "xlsx", Map.of())))) {
      assertThat(book.getSheetAt(0).getRow(3).getLastCellNum()).isEqualTo((short) 8);
    }

    // Filo izni olmayan rapor göremez; sürücü rolü de.
    String noFleet = roleUser(s.w(), List.of("REPORT_VIEW", "SHIPMENT_VIEW"), null);
    send(s.w().t(), noFleet, get(BASE + "/inventory")).andExpect(status().isForbidden());
    send(
            s.w().t(),
            noFleet,
            get(BASE + "/export").param("report", "INVENTORY").param("format", "csv"))
        .andExpect(status().isForbidden());
    String noReport = roleUser(s.w(), List.of("FLEET_VIEW"), null);
    send(s.w().t(), noReport, get(BASE + "/fuel-purchases")).andExpect(status().isForbidden());
    String driver = userWithRole(s.w(), "drv", "DRIVER");
    send(s.w().t(), driver, get(BASE + "/vehicle-profitability")).andExpect(status().isForbidden());
  }

  @Test
  void limitedUserSeesOnlyTheirBranch() throws Exception {
    Seed s = seed();
    String limited =
        roleUser(
            s.w(),
            List.of("REPORT_VIEW", "FLEET_VIEW", "FINANCIAL_VIEW", "BRANCH_VIEW"),
            s.w().a1());
    JsonNode profit = report(s, limited, "/vehicle-profitability", Map.of());
    for (JsonNode r : profit.get("rows")) {
      assertThat(r.get("plate").asText()).isNotEqualTo("34FR02");
    }
    assertThat(report(s, limited, "/fuel-purchases", Map.of()).get("rows")).hasSize(3);
    assertThat(report(s, limited, "/inventory", Map.of()).get("vehicles").asLong()).isEqualTo(3);
    expect(
        send(
            s.w().t(), limited, get(BASE + "/vehicle-profitability").param("branchId", s.w().b1())),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        send(
            s.w().t(), limited, get(BASE + "/fuel-purchases").param("companyId", s.w().companyB())),
        403,
        "COMPANY_OUT_OF_SCOPE");
    // Kapsam dışı araç dökümü 403/404.
    send(s.w().t(), limited, get(BASE + "/vehicle-ledger").param("vehicleId", s.v2().toString()))
        .andExpect(status().is4xxClientError());
  }

  @Test
  void invalidInputsAreRejected() throws Exception {
    Seed s = seed();
    expect(
        send(
            s.w().t(),
            null,
            get(BASE + "/fuel-purchases")
                .param("from", TO.toString())
                .param("to", FROM.toString())),
        400,
        "PERIOD_INVALID");
    expect(
        send(
            s.w().t(),
            null,
            get(BASE + "/maintenance-costs")
                .param("from", TODAY.minusDays(3000).toString())
                .param("to", TO.toString())),
        400,
        "PERIOD_TOO_LONG");
    expect(
        send(
            s.w().t(),
            null,
            get(BASE + "/export").param("report", "INVENTORY").param("format", "docx")),
        400,
        "EXPORT_FORMAT_INVALID");
    send(s.w().t(), null, get(BASE + "/export").param("report", "NOPE").param("format", "csv"))
        .andExpect(status().isBadRequest());
  }

  // ------------------------------------------------------------------------------ yardımcılar

  private JsonNode ledgerSummary(Seed s, UUID vehicle) throws Exception {
    return body(send(
                s.w().t(),
                null,
                get("/api/v1/fleet/vehicles/" + vehicle + "/ledger")
                    .param("from", FROM.toString())
                    .param("to", TO.toString())
                    .param("size", "200"))
            .andExpect(status().isOk()))
        .get("summary");
  }

  private JsonNode report(Seed s, String token, String path, Map<String, Object> params)
      throws Exception {
    var request = get(BASE + path);
    if (!params.containsKey("from")) {
      request.param("from", FROM.toString()).param("to", TO.toString());
    }
    params.forEach((k, v) -> request.param(k, v.toString()));
    return body(send(s.w().t(), token, request).andExpect(status().isOk()));
  }

  private byte[] export(
      Seed s, String token, String kind, String format, Map<String, Object> params)
      throws Exception {
    var request =
        get(BASE + "/export")
            .param("report", kind)
            .param("format", format)
            .param("from", FROM.toString())
            .param("to", TO.toString());
    params.forEach((k, v) -> request.param(k, v.toString()));
    return send(s.w().t(), token, request)
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsByteArray();
  }

  private static JsonNode row(JsonNode report, String field, Object value) {
    for (JsonNode row : report.get("rows")) {
      if (row.has(field) && value.toString().equals(row.get(field).asText())) {
        return row;
      }
    }
    throw new AssertionError(field + "=" + value + " satırı yok: " + report.get("rows"));
  }

  /** Verilen izinlerle özel rol + kullanıcı; {@code branch} doluysa LIMITED kapsam. */
  private String roleUser(World w, List<String> permissions, String branch) throws Exception {
    String code = "R" + System.nanoTime();
    String role =
        id(
            sendJson(
                w.t(),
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
    String email = code.toLowerCase() + "@" + w.t() + ".test";
    sendJson(
            w.t(),
            null,
            post("/api/v1/identity/users"),
            Map.of("email", email, "fullName", "Rapor", "roleIds", List.of(role)))
        .andExpect(status().isCreated());
    String token = acceptInviteAndLogin(w.t(), email);
    if (branch != null) {
      String userId = null;
      for (JsonNode user :
          body(send(w.t(), null, get("/api/v1/identity/users").param("size", "100")))
              .get("content")) {
        if (email.equals(user.get("email").asText())) {
          userId = user.get("id").asText();
        }
      }
      Map<String, Object> scope = new HashMap<>();
      scope.put("scope", "LIMITED");
      scope.put("branchIds", List.of(branch));
      scope.put("defaultBranchId", branch);
      sendJson(w.t(), null, put("/api/v1/identity/users/" + userId + "/branch-scope"), scope)
          .andExpect(status().isOk());
    }
    return token;
  }

  private String plainVehicle(World w, String plate, String branch, String kind) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", kind);
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    return id(sendJson(w.t(), null, post("/api/v1/fleet/vehicles"), body));
  }

  private String docVehicle(World w, String plate, String branch, String kind) throws Exception {
    String id = plainVehicle(w, plate, branch, kind);
    documents(
        w,
        "VEHICLE",
        id,
        "TRAILER".equals(kind)
            ? List.of("INSPECTION", "KASKO", "CMR_INSURANCE")
            : List.of("INSPECTION", "TRAFFIC_INSURANCE"));
    return id;
  }

  private String driver(World w, String code) throws Exception {
    String id =
        id(
            sendJson(
                w.t(),
                null,
                post("/api/v1/fleet/drivers"),
                Map.of(
                    "code",
                    code,
                    "fullName",
                    "Sürücü " + code,
                    "status",
                    "ACTIVE",
                    "branchId",
                    w.a1())));
    documents(w, "DRIVER", id, List.of("LICENSE", "SRC", "PSYCHOTECHNIC"));
    return id;
  }

  private void documents(World w, String subject, String id, List<String> types) throws Exception {
    for (String type : types) {
      sendJson(
              w.t(),
              null,
              post("/api/v1/fleet/" + subject + "/" + id + "/documents"),
              Map.of("docType", type, "expiresOn", FAR.toString()))
          .andExpect(status().isCreated());
    }
  }

  private JsonNode shipment(World w, String branch, UUID customer, String net, Instant start)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer.toString());
    body.put("branchId", branch);
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", start.toString());
    body.put("plannedDelivery", start.plus(2, ChronoUnit.DAYS).toString());
    body.put("currency", "TRY");
    body.put("manualNet", net);
    body.put("cargo", List.of(Map.of("description", "Yük", "weightKg", "5000")));
    return body(
        sendJson(w.t(), null, post("/api/v1/shipment/shipments"), body)
            .andExpect(status().isCreated()));
  }

  private void assign(World w, JsonNode shipment, Map<String, Object> body) throws Exception {
    sendJson(
            w.t(),
            null,
            post(
                "/api/v1/shipment/legs/"
                    + shipment.get("legs").get(0).get("id").asText()
                    + "/assign"),
            body)
        .andExpect(status().isOk());
  }

  private void deliverAndInvoice(World w, String id, Instant deliveredAt) throws Exception {
    for (String next : List.of("PLANNED", "LOADED", "IN_TRANSIT")) {
      sendJson(
              w.t(),
              null,
              post("/api/v1/shipment/shipments/" + id + "/status"),
              Map.of("status", next))
          .andExpect(status().isOk());
    }
    sendJson(
            w.t(),
            null,
            post("/api/v1/shipment/shipments/" + id + "/pod"),
            Map.of("recipientName", "Alıcı", "deliveredAt", deliveredAt.toString()))
        .andExpect(status().isOk());
    sendJson(
            w.t(),
            null,
            post("/api/v1/shipment/shipments/" + id + "/status"),
            Map.of("status", "DELIVERED"))
        .andExpect(status().isOk());
    sendJson(
            w.t(),
            null,
            post("/api/v1/shipment/shipments/" + id + "/invoice"),
            Map.of(
                "invoiceDate", TODAY.toString(),
                "dueDate", tenantToday().plusDays(20).toString()))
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
