package org.ece.blackrose.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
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
 * P8-B6 · Sefer ve müşteri raporları (R.10, R.12, R.14, R.21, R.75, R.76, R.77, R.78, R.81). Tek
 * ortak veri seti: iki şirket, A1 ve B1 iş yeri, dört sefer (kapanan, geç teslim, iptal,
 * planlanmamış).
 */
class ShipmentReportIT extends SettlementTestSupport {

  private static final String BASE = "/api/v1/reports";
  private static final Instant START =
      Instant.now().minus(5, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES);
  private static final Instant END = START.plus(2, ChronoUnit.DAYS);
  private static final LocalDate FROM = tenantToday().minusDays(30);
  private static final LocalDate TO = tenantToday().plusDays(1);
  private static final LocalDate FAR = tenantToday().plusDays(400);

  /** s1: A1 kapanan; s2: B1 geç teslim; s3: A1 iptal; s4: A1 planlanmamış. */
  private record Seed(World w, UUID customer, String s1, String s2, String s3, String s4) {}

  private static Seed seed;

  private synchronized Seed seed() throws Exception {
    if (seed != null) {
      return seed;
    }
    World w = world("sr");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    String v1 = docVehicle(w, "34SR01");
    String v2 = docVehicle(w, "34SR02");
    docVehicle(w, "34SR03");
    String d1 = driver(w, "SR1");
    String d2 = driver(w, "SR2");

    JsonNode first = shipment(w, w.a1(), customer, "10000", START);
    String s1 = first.get("id").asText();
    assign(w, first, Map.of("vehicleId", v1, "driverId", d1));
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
    deliverAndInvoice(w, s1, END);
    // P9-B9: s1 etabı 10000 → 10500 km; iki tam dolum arası 150 L → 0,3 L/km.
    jdbc.update(
        "update \"%s\".shipment_leg set start_odometer = 10000, end_odometer = 10500"
                .formatted(w.schema())
            + " where shipment_id = ?",
        UUID.fromString(s1));
    fuelFill(w, v1, TODAY.minusDays(8), "10000", "50");
    fuelFill(w, v1, TODAY.minusDays(1), "10500", "150");

    JsonNode second = shipment(w, w.b1(), customer, "4000", START.plus(1, ChronoUnit.DAYS));
    String s2 = second.get("id").asText();
    assign(w, second, Map.of("vehicleId", v2, "driverId", d2));
    deliverAndInvoice(w, s2, START.plus(3, ChronoUnit.DAYS).plus(3, ChronoUnit.HOURS));

    String s3 = shipment(w, w.a1(), customer, "700", START).get("id").asText();
    jdbc.update(
        "update \"%s\".shipment set status = 'CANCELLED' where id = ?".formatted(w.schema()),
        UUID.fromString(s3));
    String s4 = shipment(w, w.a1(), customer, "500", START).get("id").asText();
    jdbc.update(
        "update \"%s\".shipment set status = 'PLANNED' where id = ?".formatted(w.schema()),
        UUID.fromString(s4));

    // Tahsil davranışı: s1 faturası 10 gün önce kesilmiş, vadesi 4 gün önce; bugün tamamı tahsil.
    // s2 faturası vadesi 5 gün önce geçmiş, tahsilatı yok.
    invoiceDates(w, s1, TODAY.minusDays(10), TODAY.minusDays(4));
    invoiceDates(w, s2, TODAY.minusDays(9), TODAY.minusDays(5));
    UUID invoice1 = invoiceOf(w, s1);
    String total1 =
        jdbc.queryForObject(
                "select total_amount from \"%s\".freight_invoice where id = ?"
                    .formatted(w.schema()),
                BigDecimal.class,
                invoice1)
            .toPlainString();
    collect(
            w,
            null,
            withAllocations(
                body("CASH", customer, w.a1(), w.fundA1(), total1),
                List.of(allocation("FREIGHT_INVOICE", invoice1, total1))),
            null)
        .andExpect(status().isCreated());

    // Teklif dönüşümü: dönüşen, kaybedilen, süresi dolan, açık.
    quote(w, customer, "Q-1", "ACCEPTED", TODAY.plusDays(10));
    jdbc.update(
        "update \"%s\".shipment set quote_id = (select id from \"%s\".quote where number = 'Q-1')"
                .formatted(w.schema(), w.schema())
            + " where id = ?",
        UUID.fromString(s1));
    quote(w, customer, "Q-2", "REJECTED", TODAY.plusDays(10));
    quote(w, customer, "Q-3", "SENT", TODAY.minusDays(3));
    quote(w, customer, "Q-4", "SENT", TODAY.plusDays(10));

    // Geçiş kotası: 5 kota, 2 kullanım.
    UUID permit = UUID.randomUUID();
    jdbc.update(
        "insert into \"%s\".road_permit (id, number, kind, country, valid_from, valid_to, quota,"
                .formatted(w.schema())
            + " created_by, created_at, updated_by, updated_at, deleted)"
            + " values (?, 'KOTA-1', 'BILATERAL', 'DE', ?, ?, 5, 'test', now(), 'test', now(),"
            + " false)",
        permit,
        TODAY.minusDays(20),
        TODAY.plusDays(100));
    for (String shipmentId : List.of(s1, s2)) {
      jdbc.update(
          "insert into \"%s\".permit_usage (id, permit_id, shipment_id, used_on, created_by,"
                  .formatted(w.schema())
              + " created_at, updated_by, updated_at, deleted)"
              + " values (?, ?, ?, ?, 'test', now(), 'test', now(), false)",
          UUID.randomUUID(),
          permit,
          UUID.fromString(shipmentId),
          TODAY.minusDays(1));
    }
    seed = new Seed(w, customer, s1, s2, s3, s4);
    return seed;
  }

  // ------------------------------------------------------------------ R.10 / R.12 / R.81

  @Test
  void tripDumpListsVehicleTrailerDriverRouteCargoAndTotals() throws Exception {
    Seed s = seed();
    JsonNode report = report(s, null, "/trips", Map.of());
    assertThat(report.get("rows")).hasSize(4);
    assertThat(report.get("revenueTl").decimalValue()).isEqualByComparingTo("14500");
    // P16b: s1 etabına km oranlı yakıt payı (bağsız dolum, 1000 TL) da gider.
    assertThat(report.get("costTl").decimalValue()).isEqualByComparingTo("3500");
    assertThat(report.get("marginTl").decimalValue()).isEqualByComparingTo("11000");
    assertThat(report.get("tonnage").decimalValue()).isEqualByComparingTo("20");
    JsonNode closed = row(report, "shipmentId", s.s1());
    assertThat(closed.get("vehicle").asText()).isEqualTo("34SR01");
    assertThat(closed.get("driver").asText()).isEqualTo("Sürücü SR1");
    assertThat(closed.get("route").asText()).isEqualTo("İstanbul → Ankara");
    assertThat(closed.get("cargo").asText()).isEqualTo("Yük");
    assertThat(closed.get("revenueTl").decimalValue()).isEqualByComparingTo("10000");
    assertThat(closed.get("marginTl").decimalValue()).isEqualByComparingTo("6500");

    // Süzgeçler: iş yeri, şirket, durum, araç.
    assertThat(report(s, null, "/trips", Map.of("branchId", s.w().b1())).get("rows")).hasSize(1);
    assertThat(report(s, null, "/trips", Map.of("companyId", s.w().companyB())).get("rows"))
        .hasSize(1);
    assertThat(report(s, null, "/trips", Map.of("status", "CANCELLED")).get("rows")).hasSize(1);
    UUID plate = vehicleId(s, "34SR01");
    assertThat(report(s, null, "/trips", Map.of("vehicleId", plate)).get("rows")).hasSize(1);
  }

  @Test
  void profitTonnageGroupsAgreeWithTheProfitBasis() throws Exception {
    Seed s = seed();
    for (String group : List.of("CUSTOMER", "ROUTE", "MONTH", "VEHICLE", "DRIVER")) {
      JsonNode report = report(s, null, "/profit-tonnage", Map.of("group", group));
      assertThat(report.get("revenueTl").decimalValue()).as(group).isEqualByComparingTo("14500");
      assertThat(report.get("costTl").decimalValue()).as(group).isEqualByComparingTo("3500");
      assertThat(report.get("tonnage").decimalValue()).as(group).isEqualByComparingTo("15");
      assertThat(report.get("marginPercent").decimalValue())
          .as(group)
          .isEqualByComparingTo("75.86");
    }
    JsonNode customer = report(s, null, "/profit-tonnage", Map.of("group", "CUSTOMER"));
    assertThat(customer.get("rows")).hasSize(1);
    assertThat(customer.get("rows").get(0).get("revenuePerTonTl").decimalValue())
        .isEqualByComparingTo("966.67");
    JsonNode vehicle = report(s, null, "/profit-tonnage", Map.of("group", "VEHICLE"));
    List<String> labels = new ArrayList<>();
    vehicle.get("rows").forEach(r -> labels.add(r.get("label").asText()));
    assertThat(labels).containsExactlyInAnyOrder("34SR01", "34SR02", "Atanmamış");
    assertThat(row(vehicle, "label", "34SR01").get("marginTl").decimalValue())
        .isEqualByComparingTo("6500");
  }

  @Test
  void profitTonnageBreaksDownByTonnageClassAndPickupDeliveryPointsWithFuelPerKm()
      throws Exception {
    Seed s = seed();
    for (String group : List.of("TONNAGE_CLASS", "PICKUP_POINT", "DELIVERY_POINT")) {
      JsonNode report = report(s, null, "/profit-tonnage", Map.of("group", group));
      // Kırılım toplamları sefer tabanıyla (CUSTOMER) eşit.
      assertThat(report.get("revenueTl").decimalValue()).as(group).isEqualByComparingTo("14500");
      assertThat(report.get("costTl").decimalValue()).as(group).isEqualByComparingTo("3500");
      assertThat(report.get("tonnage").decimalValue()).as(group).isEqualByComparingTo("15");
      BigDecimal rowRevenue = BigDecimal.ZERO;
      long rowShipments = 0;
      for (JsonNode row : report.get("rows")) {
        rowRevenue = rowRevenue.add(row.get("revenueTl").decimalValue());
        rowShipments += row.get("shipments").asLong();
      }
      assertThat(rowRevenue).as(group).isEqualByComparingTo("14500");
      assertThat(rowShipments).as(group).isEqualTo(3);
      // Yakıt: yalnız s1 etabının payı; km başına litre.
      assertThat(report.get("fuelLiters").decimalValue()).as(group).isEqualByComparingTo("150");
      assertThat(report.get("fuelKm").decimalValue()).as(group).isEqualByComparingTo("500");
      assertThat(report.get("fuelLitersPerKm").decimalValue())
          .as(group)
          .isEqualByComparingTo("0.3");
    }
    JsonNode points = report(s, null, "/profit-tonnage", Map.of("group", "PICKUP_POINT"));
    assertThat(row(points, "label", "İstanbul").get("shipments").asLong()).isEqualTo(3);
    JsonNode classes = report(s, null, "/profit-tonnage", Map.of("group", "TONNAGE_CLASS"));
    assertThat(classes.get("rows").size()).isPositive();
    JsonNode vehicle = report(s, null, "/profit-tonnage", Map.of("group", "VEHICLE"));
    assertThat(row(vehicle, "label", "34SR01").get("fuelLitersPerKm").decimalValue())
        .isEqualByComparingTo("0.3");
    assertThat(row(vehicle, "label", "34SR02").get("fuelLitersPerKm").isNull()).isTrue();
    // Mali izni olmayan: tutarlar yok, yakıt litresi (mali değil) kalır.
    String ops = roleUser(s.w(), List.of("REPORT_VIEW", "SHIPMENT_VIEW", "BRANCH_VIEW"), null);
    JsonNode masked = report(s, ops, "/profit-tonnage", Map.of("group", "PICKUP_POINT"));
    assertThat(masked.get("revenueTl").isNull()).isTrue();
    assertThat(masked.get("rows").get(0).get("revenueTl").isNull()).isTrue();
    assertThat(masked.get("fuelLitersPerKm").decimalValue()).isEqualByComparingTo("0.3");
    // Dışa aktarım yeni kırılımla da çalışır.
    byte[] xlsx =
        export(s, null, "PROFIT_TONNAGE", "xlsx", Map.of("tonnageGroup", "DELIVERY_POINT"));
    assertThat(new String(xlsx, 0, 2, StandardCharsets.ISO_8859_1)).isEqualTo("PK");
  }

  @Test
  void customerStatementPdfListsTripsWithInvoicedFlagAndTotals() throws Exception {
    Seed s = seed();
    JsonNode statement = statement(s, null, Map.of("accountId", s.customer()));
    // Teklif ve iptal hariç: s1 (faturalı), s2 (faturalı), s4 (faturasız, planlanmış).
    assertThat(statement.get("rows")).hasSize(3);
    assertThat(statement.get("customer").asText()).isNotBlank();
    assertThat(statement.get("invoicedCount").asLong()).isEqualTo(2);
    assertThat(statement.get("uninvoicedCount").asLong()).isEqualTo(1);
    assertThat(
            statement
                .get("invoicedTl")
                .decimalValue()
                .add(statement.get("uninvoicedTl").decimalValue()))
        .isEqualByComparingTo(statement.get("totalTl").decimalValue());
    assertThat(statement.get("invoicedTl").decimalValue()).isEqualByComparingTo("14000");
    JsonNode first = row(statement, "shipmentId", s.s1());
    assertThat(first.get("invoiced").asBoolean()).isTrue();
    assertThat(first.get("plates").asText()).isEqualTo("34SR01");
    assertThat(first.get("route").asText()).isEqualTo("İstanbul → Ankara");
    assertThat(first.get("amountTl").decimalValue()).isEqualByComparingTo("10000");
    assertThat(row(statement, "shipmentId", s.s4()).get("invoiced").asBoolean()).isFalse();

    var response =
        send(
                s.w().t(),
                null,
                get(BASE + "/customer-statement/pdf")
                    .param("accountId", s.customer().toString())
                    .param("from", FROM.toString())
                    .param("to", TO.toString()))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse();
    assertThat(response.getContentType()).startsWith("application/pdf");
    assertThat(response.getHeader("Content-Disposition")).contains("icmal");
    byte[] pdf = response.getContentAsByteArray();
    assertThat(new String(pdf, 0, 4, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF");
    String text = pdfText(pdf);
    assertThat(text).contains("İcmal").contains("Faturalı").contains("Faturasız");
    for (JsonNode row : statement.get("rows")) {
      assertThat(text).contains(row.get("number").asText());
    }
    assertThat(text).contains("14.500,00");
    // Tutar tabanı etiketli: KDV hariç net TL; faturasız satır tahminidir.
    assertThat(text.replaceAll("[\\s\\u00a0]+", " "))
        .contains("Net (KDV hariç, TL)")
        .contains("Faturasız (tahmini)");
    assertThat(text).contains("KDV hariç");

    // Mali izni olmayan: JSON'da tutar yok, PDF'te tutar ve toplam yok.
    String ops = roleUser(s.w(), List.of("REPORT_VIEW", "SHIPMENT_VIEW", "BRANCH_VIEW"), null);
    JsonNode masked = statement(s, ops, Map.of("accountId", s.customer()));
    assertThat(masked.get("rows")).hasSize(3);
    assertThat(masked.get("rows").get(0).get("amountTl").isNull()).isTrue();
    assertThat(masked.get("totalTl").isNull()).isTrue();
    byte[] maskedPdf =
        send(
                s.w().t(),
                ops,
                get(BASE + "/customer-statement/pdf")
                    .param("accountId", s.customer().toString())
                    .param("from", FROM.toString())
                    .param("to", TO.toString()))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    String maskedText = pdfText(maskedPdf);
    assertThat(maskedText).contains(statement.get("rows").get(0).get("number").asText());
    assertThat(maskedText).doesNotContain("14.500,00").doesNotContain("10.000,00");

    // Yetki ve doğrulama.
    String driver = userWithRole(s.w(), "drvst", "DRIVER");
    send(
            s.w().t(),
            driver,
            get(BASE + "/customer-statement/pdf").param("accountId", s.customer().toString()))
        .andExpect(status().isForbidden());
    send(s.w().t(), null, get(BASE + "/customer-statement")).andExpect(status().isBadRequest());
    send(
            s.w().t(),
            null,
            get(BASE + "/customer-statement")
                .param("accountId", s.customer().toString())
                .param("from", TO.toString())
                .param("to", FROM.toString()))
        .andExpect(status().isBadRequest());
    // Başka şirketin iş yerine sınırlı kullanıcı yalnız kendi iş yerinin seferlerini görür.
    String limited =
        roleUser(
            s.w(), List.of("REPORT_VIEW", "SHIPMENT_VIEW", "BRANCH_VIEW"), s.w().b1().toString());
    JsonNode scoped = statement(s, limited, Map.of("accountId", s.customer()));
    assertThat(scoped.get("rows")).hasSize(1);
    assertThat(scoped.get("rows").get(0).get("number").asText()).isNotBlank();
  }

  @Test
  void organizationProfitabilityGroupsByCompanyBranchGroupAndBranch() throws Exception {
    Seed s = seed();
    JsonNode company = report(s, null, "/org-profitability", Map.of("group", "COMPANY"));
    assertThat(company.get("rows")).hasSize(2);
    assertThat(company.get("revenueTl").decimalValue()).isEqualByComparingTo("14500");
    assertThat(row(company, "key", s.w().companyA()).get("revenueTl").decimalValue())
        .isEqualByComparingTo("10500");
    assertThat(row(company, "key", s.w().companyA()).get("costTl").decimalValue())
        .isEqualByComparingTo("3500");
    assertThat(row(company, "key", s.w().companyB()).get("marginTl").decimalValue())
        .isEqualByComparingTo("4000");
    JsonNode branch = report(s, null, "/org-profitability", Map.of("group", "BRANCH"));
    assertThat(branch.get("rows")).hasSize(2);
    assertThat(row(branch, "key", s.w().b1()).get("shipments").asLong()).isEqualTo(1);
    JsonNode groups = report(s, null, "/org-profitability", Map.of("group", "BRANCH_GROUP"));
    assertThat(groups.get("rows")).hasSize(1);
    assertThat(groups.get("rows").get(0).get("label").asText()).isEqualTo("Şubesiz");
    // Şirket süzgeci tek şirketi bırakır.
    JsonNode onlyB =
        report(
            s,
            null,
            "/org-profitability",
            Map.of("group", "COMPANY", "companyId", s.w().companyB()));
    assertThat(onlyB.get("rows")).hasSize(1);
  }

  // ------------------------------------------------------------------- R.14 / R.78

  @Test
  void punctualityMeasuresPickupAndDeliveryAgainstPlan() throws Exception {
    Seed s = seed();
    JsonNode report = report(s, null, "/punctuality", Map.of());
    assertThat(report.get("rows")).hasSize(3);
    assertThat(report.get("deliveryMeasured").asLong()).isEqualTo(2);
    assertThat(report.get("deliveryOnTime").asLong()).isEqualTo(1);
    assertThat(report.get("deliveryOnTimePercent").decimalValue()).isEqualByComparingTo("50");
    assertThat(report.get("averageDeliveryDelayMinutes").decimalValue())
        .isEqualByComparingTo("180");
    JsonNode late = row(report, "shipmentId", s.s2());
    assertThat(late.get("deliveryDelayMinutes").asLong()).isEqualTo(180);
    assertThat(row(report, "shipmentId", s.s1()).get("deliveryDelayMinutes").asLong()).isZero();
    // Yükleme: iki sefer yüklendi, planlanan yükleme geçmişte olduğundan ikisi de geç.
    assertThat(report.get("pickupMeasured").asLong()).isEqualTo(2);
    assertThat(report.get("pickupOnTime").asLong()).isZero();
    assertThat(row(report, "shipmentId", s.s4()).get("pickupDelayMinutes").isNull()).isTrue();
  }

  @Test
  void exceptionsListUnplannedLoadsAndCancellations() throws Exception {
    Seed s = seed();
    JsonNode report = report(s, null, "/exceptions", Map.of());
    assertThat(report.get("unplanned").asLong()).isEqualTo(1);
    assertThat(report.get("cancelled").asLong()).isEqualTo(1);
    assertThat(row(report, "shipmentId", s.s4()).get("kind").asText()).isEqualTo("UNPLANNED");
    assertThat(row(report, "shipmentId", s.s3()).get("kind").asText()).isEqualTo("CANCELLED");
    assertThat(report.get("rows")).hasSize(2);
    assertThat(report.get("costTl").decimalValue()).isEqualByComparingTo("0");
  }

  // ------------------------------------------------------------------------- R.75

  @Test
  void customerProfitabilityShowsCollectionBehaviour() throws Exception {
    Seed s = seed();
    JsonNode report = report(s, null, "/customer-profitability", Map.of());
    assertThat(report.get("rows")).hasSize(1);
    JsonNode row = report.get("rows").get(0);
    assertThat(row.get("shipments").asLong()).isEqualTo(3);
    assertThat(row.get("revenueTl").decimalValue()).isEqualByComparingTo("14500");
    assertThat(row.get("marginTl").decimalValue()).isEqualByComparingTo("11000");
    assertThat(row.get("invoices").asLong()).isEqualTo(2);
    assertThat(row.get("invoicedTl").decimalValue()).isEqualByComparingTo("14000");
    assertThat(row.get("collectedTl").decimalValue()).isEqualByComparingTo("10000");
    assertThat(row.get("averageCollectionDays").decimalValue()).isEqualByComparingTo("10");
    assertThat(row.get("averageDelayDays").decimalValue()).isEqualByComparingTo("4");
    assertThat(row.get("overdueInvoices").asLong()).isEqualTo(1);
    assertThat(row.get("overdueTl").decimalValue()).isEqualByComparingTo("4000");
    assertThat(report.get("overdueTl").decimalValue()).isEqualByComparingTo("4000");
    // İş yeri süzgeci: yalnız B1 faturası (tahsilatsız).
    JsonNode b1 =
        report(s, null, "/customer-profitability", Map.of("branchId", s.w().b1())).get("rows");
    assertThat(b1.get(0).get("invoices").asLong()).isEqualTo(1);
    assertThat(b1.get(0).get("averageCollectionDays").isNull()).isTrue();
  }

  // --------------------------------------------------------------- R.21 / R.76 / R.77

  @Test
  void quoteConversionCountsConvertedLostExpiredAndOpen() throws Exception {
    Seed s = seed();
    JsonNode report = report(s, null, "/quote-conversion", Map.of());
    assertThat(report.get("total").asLong()).isEqualTo(4);
    assertThat(report.get("converted").asLong()).isEqualTo(1);
    assertThat(report.get("rejected").asLong()).isEqualTo(1);
    assertThat(report.get("expired").asLong()).isEqualTo(1);
    assertThat(report.get("open").asLong()).isEqualTo(1);
    assertThat(report.get("conversionPercent").decimalValue()).isEqualByComparingTo("25");
    assertThat(row(report, "number", "Q-1").get("shipmentNumber").isNull()).isFalse();
    assertThat(row(report, "number", "Q-2").get("outcome").asText()).isEqualTo("REJECTED");
    assertThat(row(report, "number", "Q-3").get("outcome").asText()).isEqualTo("EXPIRED");
    assertThat(row(report, "number", "Q-1").get("netAmount").decimalValue())
        .isEqualByComparingTo("100");
    // Şirket B'nin teklifi yok.
    assertThat(
            report(s, null, "/quote-conversion", Map.of("companyId", s.w().companyB()))
                .get("total")
                .asLong())
        .isZero();
  }

  @Test
  void transitQuotaShowsUsageAndExplainsEmptyData() throws Exception {
    Seed s = seed();
    JsonNode report = report(s, null, "/transit-quota", Map.of());
    assertThat(report.get("rows")).hasSize(1);
    JsonNode permit = report.get("rows").get(0);
    assertThat(permit.get("quota").asInt()).isEqualTo(5);
    assertThat(permit.get("used").asLong()).isEqualTo(2);
    assertThat(permit.get("remaining").asLong()).isEqualTo(3);
    assertThat(report.get("note").isNull()).isTrue();
    JsonNode empty =
        report(
            s,
            null,
            "/transit-quota",
            Map.of("from", TODAY.minusDays(900).toString(), "to", TODAY.minusDays(800).toString()));
    assertThat(empty.get("rows")).isEmpty();
    assertThat(empty.get("note").asText()).contains("kota");
  }

  @Test
  void vehicleDailyListsOperationStatusPerTruck() throws Exception {
    Seed s = seed();
    JsonNode report = report(s, null, "/vehicle-daily", Map.of());
    assertThat(report.get("rows")).hasSize(3);
    assertThat(row(report, "plate", "34SR01").get("status").asText())
        .isEqualTo("UNLOADED_AVAILABLE");
    assertThat(row(report, "plate", "34SR01").get("location").asText()).isEqualTo("Ankara");
    assertThat(row(report, "plate", "34SR03").get("status").asText()).isEqualTo("AT_GARAGE");
    Map<String, Long> counts = new HashMap<>();
    report
        .get("counts")
        .forEach(c -> counts.put(c.get("status").asText(), c.get("vehicles").asLong()));
    assertThat(counts).containsEntry("UNLOADED_AVAILABLE", 2L).containsEntry("AT_GARAGE", 1L);
    assertThat(report(s, null, "/vehicle-daily", Map.of("status", "AT_GARAGE")).get("rows"))
        .hasSize(1);
  }

  // -------------------------------------------------- dışa aktarım, mali maske, yetki

  @Test
  void everyReportExportsToXlsxAndCsvWithFinancialColumnsOnlyForAuthorizedUsers() throws Exception {
    Seed s = seed();
    for (String kind :
        List.of(
            "TRIPS",
            "PROFIT_TONNAGE",
            "PUNCTUALITY",
            "QUOTE_CONVERSION",
            "CUSTOMER_PROFITABILITY",
            "TRANSIT_QUOTA",
            "VEHICLE_DAILY",
            "EXCEPTIONS",
            "ORG_PROFITABILITY")) {
      byte[] xlsx = export(s, null, kind, "xlsx", Map.of());
      assertThat(new String(xlsx, 0, 2, StandardCharsets.ISO_8859_1)).as(kind).isEqualTo("PK");
      byte[] csv = export(s, null, kind, "csv", Map.of());
      assertThat(csv.length).as(kind).isPositive();
    }
    // Sefer dökümü Excel'i: başlık satırı ve toplam satırı mali sütunlarla birlikte.
    try (XSSFWorkbook book =
        new XSSFWorkbook(new ByteArrayInputStream(export(s, null, "TRIPS", "xlsx", Map.of())))) {
      Sheet sheet = book.getSheetAt(0);
      assertThat(sheet.getRow(3).getCell(0).getStringCellValue()).isEqualTo("Sefer no");
      // 13 sütun + R.15 bekleme/müşteri masrafı (P9-B2) sonda: saat, ücret, tutar, durak, para.
      assertThat(sheet.getRow(3).getLastCellNum()).isEqualTo((short) 18);
      int last = sheet.getLastRowNum();
      assertThat(sheet.getRow(last).getCell(10).getNumericCellValue()).isEqualTo(14500d);
    }
    // Mali izni olmayan kullanıcı (operasyon): tutar sütunları ve değerleri yok.
    String ops = roleUser(s.w(), List.of("REPORT_VIEW", "SHIPMENT_VIEW", "BRANCH_VIEW"), null);
    JsonNode masked = report(s, ops, "/trips", Map.of());
    assertThat(masked.get("rows")).hasSize(4);
    assertThat(masked.get("revenueTl").isNull()).isTrue();
    assertThat(masked.get("rows").get(0).get("costTl").isNull()).isTrue();
    assertThat(
            report(s, ops, "/profit-tonnage", Map.of("group", "CUSTOMER")).get("costTl").isNull())
        .isTrue();
    assertThat(
            report(s, ops, "/org-profitability", Map.of("group", "COMPANY"))
                .get("marginTl")
                .isNull())
        .isTrue();
    try (XSSFWorkbook book =
        new XSSFWorkbook(new ByteArrayInputStream(export(s, ops, "TRIPS", "xlsx", Map.of())))) {
      // 10 sütun + bekleme saati (mali değil).
      assertThat(book.getSheetAt(0).getRow(3).getLastCellNum()).isEqualTo((short) 11);
    }
    // Operasyon rolünün müşteri/teklif/filo/gümrük izni yoksa o raporlar 403.
    send(s.w().t(), ops, get(BASE + "/customer-profitability")).andExpect(status().isForbidden());
    send(
            s.w().t(),
            ops,
            get(BASE + "/trip-reports/export")
                .param("report", "TRANSIT_QUOTA")
                .param("format", "xlsx"))
        .andExpect(status().isForbidden());
    // Sürücü rolü rapor göremez.
    String driver = userWithRole(s.w(), "drv", "DRIVER");
    send(s.w().t(), driver, get(BASE + "/trips")).andExpect(status().isForbidden());
  }

  @Test
  void limitedUserSeesOnlyTheirBranchAndCannotReadTenantWideReports() throws Exception {
    Seed s = seed();
    String limited =
        roleUser(
            s.w(),
            List.of(
                "REPORT_VIEW",
                "SHIPMENT_VIEW",
                "FINANCE_VIEW",
                "FINANCIAL_VIEW",
                "CRM_VIEW",
                "CUSTOMS_VIEW",
                "BRANCH_VIEW"),
            s.w().a1());
    JsonNode trips = report(s, limited, "/trips", Map.of());
    assertThat(trips.get("rows")).hasSize(3);
    assertThat(trips.get("revenueTl").decimalValue()).isEqualByComparingTo("10500");
    expect(
        send(s.w().t(), limited, get(BASE + "/trips").param("branchId", s.w().b1())),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        send(s.w().t(), limited, get(BASE + "/quote-conversion")),
        403,
        "BRANCH_SCOPE_ALL_REQUIRED");
    expect(
        send(s.w().t(), limited, get(BASE + "/transit-quota")), 403, "BRANCH_SCOPE_ALL_REQUIRED");
    assertThat(report(s, limited, "/org-profitability", Map.of("group", "COMPANY")).get("rows"))
        .hasSize(1);
  }

  @Test
  void invalidInputsAreRejected() throws Exception {
    Seed s = seed();
    expect(
        send(
            s.w().t(),
            null,
            get(BASE + "/trips").param("from", TO.toString()).param("to", FROM.toString())),
        400,
        "PERIOD_INVALID");
    expect(
        send(
            s.w().t(),
            null,
            get(BASE + "/trips")
                .param("from", TODAY.minusDays(3000).toString())
                .param("to", TO.toString())),
        400,
        "PERIOD_TOO_LONG");
    expect(
        send(
            s.w().t(),
            null,
            get(BASE + "/trip-reports/export").param("report", "TRIPS").param("format", "docx")),
        400,
        "EXPORT_FORMAT_INVALID");
    send(s.w().t(), null, get(BASE + "/profit-tonnage").param("group", "NOPE"))
        .andExpect(status().isBadRequest());
  }

  // ------------------------------------------------------------------------ yardımcılar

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

  private JsonNode report(Seed s, String token, String path, Map<String, Object> params)
      throws Exception {
    var request = get(BASE + path);
    if (!params.containsKey("from")) {
      request.param("from", FROM.toString()).param("to", TO.toString());
    }
    params.forEach((k, v) -> request.param(k, v.toString()));
    return body(send(s.w().t(), token, request).andExpect(status().isOk()));
  }

  private JsonNode statement(Seed s, String token, Map<String, Object> params) throws Exception {
    var request = get(BASE + "/customer-statement");
    if (!params.containsKey("from")) {
      request.param("from", FROM.toString()).param("to", TO.toString());
    }
    params.forEach((k, v) -> request.param(k, v.toString()));
    return body(send(s.w().t(), token, request).andExpect(status().isOk()));
  }

  private static String pdfText(byte[] pdf) throws Exception {
    try (PdfReader reader = new PdfReader(pdf)) {
      StringBuilder text = new StringBuilder();
      PdfTextExtractor extractor = new PdfTextExtractor(reader);
      for (int page = 1; page <= reader.getNumberOfPages(); page++) {
        text.append(extractor.getTextFromPage(page)).append('\n');
      }
      return text.toString();
    }
  }

  private void fuelFill(World w, String vehicle, LocalDate date, String km, String liters) {
    String schema = w.schema();
    jdbc.update(
        ("insert into \"%s\".vehicle_expense (id, vehicle_id, kind, expense_date, odometer_km,"
                + " amount, currency, tl_amount, branch_id, company_id, paid_by, liters,"
                + " partial_fill, created_by, created_at, updated_by, updated_at, deleted)"
                + " values (?, ?, 'FUEL', ?, ?, 1000, 'TRY', 1000, ?,"
                + " (select company_id from \"%s\".branch where id = ?), 'UTTS', ?, false,"
                + " 'test', now(), 'test', now(), false)")
            .formatted(schema, schema),
        UUID.randomUUID(),
        UUID.fromString(vehicle),
        date,
        new BigDecimal(km),
        UUID.fromString(w.a1()),
        UUID.fromString(w.a1()),
        new BigDecimal(liters));
  }

  private byte[] export(
      Seed s, String token, String kind, String format, Map<String, Object> params)
      throws Exception {
    var request =
        get(BASE + "/trip-reports/export")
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

  private UUID vehicleId(Seed s, String plate) {
    return jdbc.queryForObject(
        "select id from \"%s\".vehicle where plate = ?".formatted(s.w().schema()),
        UUID.class,
        plate);
  }

  private void invoiceDates(World w, String shipmentId, LocalDate date, LocalDate due) {
    jdbc.update(
        "update \"%s\".freight_invoice set invoice_date = ?, due_date = ? where shipment_id = ?"
            .formatted(w.schema()),
        date,
        due,
        UUID.fromString(shipmentId));
  }

  private UUID invoiceOf(World w, String shipmentId) {
    return jdbc.queryForObject(
        "select id from \"%s\".freight_invoice where shipment_id = ? and status = 'ISSUED'"
            .formatted(w.schema()),
        UUID.class,
        UUID.fromString(shipmentId));
  }

  private void quote(World w, UUID customer, String number, String status, LocalDate validUntil) {
    jdbc.update(
        "insert into \"%s\".quote (id, number, version, account_id, currency, valid_until, status,"
                .formatted(w.schema())
            + " net_amount, vat_amount, withholding_amount, total_amount, company_id, created_by,"
            + " created_at, updated_by, updated_at, deleted)"
            + " values (?, ?, 1, ?, 'TRY', ?, ?, 100, 20, 0, 120, ?, 'test', now(), 'test', now(),"
            + " false)",
        UUID.randomUUID(),
        number,
        customer,
        validUntil,
        status,
        w.companyAId());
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

  private String docVehicle(World w, String plate) throws Exception {
    String id =
        id(
            sendJson(
                w.t(),
                null,
                post("/api/v1/fleet/vehicles"),
                Map.of("plate", plate, "kind", "TRUCK", "ownership", "OWNED", "status", "ACTIVE")));
    documents(w, "VEHICLE", id, List.of("INSPECTION", "TRAFFIC_INSURANCE"));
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
}
