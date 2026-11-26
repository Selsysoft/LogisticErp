package org.ece.blackrose.shipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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

/**
 * P4-B1a (D-15, 02 karar 41): kısmi bedelle iptal. Gerçekleşen açık giderler onaylanıp (tutar
 * düzeltilebilir) tedarikçi carisine yazılır, onaylanmayanlar iptal edilir, isteğe bağlı müşteri
 * iptal bedeli faturası kesilir; sefer CANCELLED olur ve kârlılıkta "iptal zararı" görünür.
 */
class ShipmentCancelWithCostsIT extends SettlementTestSupport {

  private static final String SHIPMENT = "/api/v1/shipment";
  private static final String FAR = TODAY.plusDays(400).toString();

  private record Trip(String id, String leg) {}

  @Test
  void yoldakiSeferKismiBedelleIptalEdilirVeIkinciCagriCiftKayitUretmez() throws Exception {
    World w = world("cwc1");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID carrier = account(w, AccountType.CARRIER, null);
    UUID fuel = account(w, AccountType.SUPPLIER, null);
    UUID toll = account(w, AccountType.SUPPLIER, null);
    UUID other = account(w, AccountType.SUPPLIER, null);
    Trip trip = carrierTrip(w, customer, carrier);
    // Cariye işlenmiş (POSTED) taşeron gideri: dokunulmaz, zarara sayılır.
    postSubcontract(w, trip, "300");
    move(w, trip, "PLANNED", "LOADED", "IN_TRANSIT");
    String fuelCost = addCost(w, trip, "FUEL", fuel, "500", "TRY", null);
    String tollCost = addCost(w, trip, "TOLL", toll, "200", "TRY", null);
    String otherCost = addCost(w, trip, "OTHER", other, "100", "TRY", null);
    String tax = taxRate(w, "K20", "20");

    Map<String, Object> request =
        request(
            List.of(approved(fuelCost, null), approved(tollCost, "150")),
            List.of(otherCost),
            fee("100", tax));
    JsonNode cancelled = body(cancel(w, null, trip, request).andExpect(status().isOk()));
    assertThat(cancelled.get("status").asText()).isEqualTo("CANCELLED");

    // Tedarikçi carilerine yalnız onaylananlar (düzeltilmiş tutarla); onaylanmayan yazılmaz.
    assertThat(accountNet(w, fuel)).isEqualByComparingTo("-500");
    assertThat(accountNet(w, toll)).isEqualByComparingTo("-150");
    assertThat(accountNet(w, other)).isEqualByComparingTo("0");
    assertThat(accountNet(w, carrier)).isEqualByComparingTo("-300");
    Map<String, Object> tollRow =
        row(w, "select status, amount, tl_amount from %s.trip_cost where id = ?::uuid", tollCost);
    assertThat(tollRow.get("status")).isEqualTo("POSTED");
    assertThat((BigDecimal) tollRow.get("amount")).isEqualByComparingTo("150");
    assertThat((BigDecimal) tollRow.get("tl_amount")).isEqualByComparingTo("150");
    Map<String, Object> otherRow =
        row(w, "select status, deleted from %s.trip_cost where id = ?::uuid", otherCost);
    assertThat(otherRow.get("deleted")).isEqualTo(true);
    assertThat(otherRow.get("status")).isEqualTo("OPEN");
    assertThat(audits(w, "TRIP_COST_DISCARDED", otherCost)).isEqualTo(1);
    // Onaylanan giderin ödeme planı da açılır (kapanıştaki yol).
    assertThat(
            count(
                w,
                "select count(*) from %s.payment_plan where account_id = ? and deleted = false",
                fuel))
        .isEqualTo(1);

    // Müşteriye iptal bedeli faturası: kind CANCELLATION_FEE, 100 + %20.
    Map<String, Object> invoice =
        row(
            w,
            "select id::text as id, kind, status, net_amount, total_amount from %s.freight_invoice"
                + " where shipment_id = ?::uuid",
            trip.id());
    assertThat(invoice.get("kind")).isEqualTo("CANCELLATION_FEE");
    assertThat(invoice.get("status")).isEqualTo("ISSUED");
    assertThat((BigDecimal) invoice.get("total_amount")).isEqualByComparingTo("120");
    assertThat(accountNet(w, customer)).isEqualByComparingTo("120");
    assertThat(
            count(
                w,
                "select count(*) from %s.account_transaction where source_type = 'FREIGHT_INVOICE'"
                    + " and source_id = ?::uuid",
                invoice.get("id")))
        .isEqualTo(1);
    JsonNode invoiceView =
        body(
            send(w.t(), null, get(SHIPMENT + "/shipments/" + trip.id() + "/invoice"))
                .andExpect(status().isOk()));
    assertThat(invoiceView.get("kind").asText()).isEqualTo("CANCELLATION_FEE");
    // PDF iptal bedeli olarak basılır; yapılmamış taşıma "navlun" diye görünmez.
    byte[] pdf =
        send(w.t(), null, get(SHIPMENT + "/invoices/" + invoice.get("id") + "/pdf"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    String pdfText =
        new com.lowagie.text.pdf.parser.PdfTextExtractor(new com.lowagie.text.pdf.PdfReader(pdf))
            .getTextFromPage(1);
    assertThat(pdfText).contains("Bedeli").doesNotContain("Navlun");

    // Sefer kârlılığı: gelir yalnız iptal bedeli, gider taşeron + onaylananlar → iptal zararı.
    JsonNode profit =
        body(
            send(w.t(), null, get(SHIPMENT + "/shipments/" + trip.id() + "/profit"))
                .andExpect(status().isOk()));
    assertThat(profit.get("status").asText()).isEqualTo("CANCELLED");
    assertThat(profit.get("cancellationLoss").asBoolean()).isTrue();
    assertThat(profit.get("revenueTl").decimalValue()).isEqualByComparingTo("100");
    assertThat(profit.get("costTl").decimalValue()).isEqualByComparingTo("950");
    assertThat(profit.get("marginTl").decimalValue()).isEqualByComparingTo("-850");
    JsonNode periodProfit =
        body(
            send(
                    w.t(),
                    null,
                    get(SHIPMENT + "/reports/profit")
                        .param("from", TODAY.toString())
                        .param("to", TODAY.plusDays(5).toString()))
                .andExpect(status().isOk()));
    assertThat(periodProfit).hasSize(1);
    assertThat(periodProfit.get(0).get("cancellationLoss").asBoolean()).isTrue();

    // Yönetim raporu: iptal edilen sefer zarar olarak alınır.
    JsonNode report =
        body(
            send(
                    w.t(),
                    null,
                    get("/api/v1/reports/profitability")
                        .param("group", "SHIPMENT")
                        .param("from", TODAY.toString())
                        .param("to", TODAY.plusDays(5).toString()))
                .andExpect(status().isOk()));
    assertThat(report.get("revenueTl").decimalValue()).isEqualByComparingTo("100");
    assertThat(report.get("costTl").decimalValue()).isEqualByComparingTo("950");
    assertThat(report.get("marginTl").decimalValue()).isEqualByComparingTo("-850");
    assertThat(report.get("rows").get(0).get("cancelledShipments").asLong()).isEqualTo(1);
    // P8-B5 (O-33): iptal edilen seferde tahmini gelir yok; iptal bedeli faturalı sütunda.
    assertThat(report.get("billedRevenueTl").decimalValue()).isEqualByComparingTo("100");
    assertThat(report.get("estimatedRevenueTl").decimalValue()).isEqualByComparingTo("0");
    assertThat(profit.get("estimatedRevenueTl").decimalValue()).isEqualByComparingTo("0");
    // Ortalama navlun yalnız navlun faturasından (iptal bedeli sayılmaz).
    JsonNode kpi =
        body(
            send(
                    w.t(),
                    null,
                    get("/api/v1/reports/kpi")
                        .param("from", TODAY.toString())
                        .param("to", TODAY.plusDays(5).toString()))
                .andExpect(status().isOk()));
    assertThat(kpi.get("averageFreightTl").isNull()).isTrue();

    // İkinci çağrı: erken döner, çift kayıt yok.
    long transactions = count(w, "select count(*) from %s.account_transaction");
    cancel(w, null, trip, request).andExpect(status().isOk());
    assertThat(count(w, "select count(*) from %s.account_transaction")).isEqualTo(transactions);
    assertThat(
            count(
                w,
                "select count(*) from %s.freight_invoice where shipment_id = ?::uuid",
                trip.id()))
        .isEqualTo(1);

    // İptal bedeli faturası iptal edilince müşteri sıfırlanır, sefer CANCELLED kalır.
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/invoices/" + invoice.get("id") + "/cancel"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"));
    assertThat(accountNet(w, customer)).isEqualByComparingTo("0");
    assertThat(shipmentStatus(w, trip)).isEqualTo("CANCELLED");
  }

  @Test
  void dovizGiderdeKurYoksa422VeHicbirYazimYapilmaz() throws Exception {
    World w = world("cwc2");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID fuel = account(w, AccountType.SUPPLIER, null);
    UUID border = account(w, AccountType.SUPPLIER, null);
    Trip trip = carrierTrip(w, customer, account(w, AccountType.CARRIER, null));
    move(w, trip, "PLANNED", "LOADED", "IN_TRANSIT");
    String subcontract = openCostOf(w, trip, "SUBCONTRACTOR");
    String fuelCost = addCost(w, trip, "FUEL", fuel, "100", "TRY", null);
    String borderCost = addCost(w, trip, "BORDER_FEE", border, "50", "EUR", "30");
    long before = count(w, "select count(*) from %s.account_transaction");

    // Açık bir gider ne onaylanmış ne reddedilmişse işlem başlamaz.
    expect(
        cancel(w, null, trip, request(List.of(approved(fuelCost, null)), List.of(), null)),
        422,
        "COSTS_UNRESOLVED");

    ResultActions refused =
        cancel(
            w,
            null,
            trip,
            request(
                List.of(approved(fuelCost, null), approved(borderCost, "40")),
                List.of(subcontract),
                fee("100", taxRate(w, "K20", "20"))));
    expect(refused, 422, "RATE_MISSING");
    assertThat(body(refused).get("message").asText()).contains("sınır geçiş ücreti");

    assertThat(count(w, "select count(*) from %s.account_transaction")).isEqualTo(before);
    assertThat(shipmentStatus(w, trip)).isEqualTo("IN_TRANSIT");
    assertThat(
            count(
                w,
                "select count(*) from %s.trip_cost where shipment_id = ?::uuid and status = 'OPEN'"
                    + " and deleted = false",
                trip.id()))
        .isEqualTo(3);
    assertThat(
            count(
                w,
                "select count(*) from %s.freight_invoice where shipment_id = ?::uuid",
                trip.id()))
        .isEqualTo(0);
    assertThat(
            count(
                w,
                "select count(*) from %s.trip_cost where id = ?::uuid and amount = 50",
                borderCost))
        .isEqualTo(1);
  }

  @Test
  void faturaliSeferReddedilirYetkisizVeBaskaIsYeriKullanicisi403() throws Exception {
    World w = world("cwc3");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    Trip trip = carrierTrip(w, customer, account(w, AccountType.CARRIER, null));
    String limited = limitedUser(w, "sube", "FINANCE", List.of(w.a2()));
    String operations = userWithRole(w, "ops", "OPERATIONS");
    Map<String, Object> empty =
        request(List.of(), List.of(openCostOf(w, trip, "SUBCONTRACTOR")), null);

    expect(cancel(w, limited, trip, empty), 403, "BRANCH_OUT_OF_SCOPE");
    cancel(w, operations, trip, empty).andExpect(status().isForbidden());
    assertThat(shipmentStatus(w, trip)).isEqualTo("QUOTED");

    // Teklif durumundaki seferde kısmi bedelle iptal yoktur (durum ucu yeterli).
    expect(cancel(w, null, trip, empty), 409, "SHIPMENT_INVALID_TRANSITION");

    move(w, trip, "PLANNED", "LOADED", "IN_TRANSIT");
    String base = SHIPMENT + "/shipments/" + trip.id();
    sendJson(
            w.t(),
            null,
            post(base + "/pod"),
            Map.of("recipientName", "Teslim Alan", "deliveredAt", Instant.now().toString()))
        .andExpect(status().isOk());
    move(w, trip, "DELIVERED");
    sendJson(
            w.t(),
            null,
            post(base + "/invoice"),
            Map.of("invoiceDate", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()))
        .andExpect(status().isCreated());
    expect(cancel(w, null, trip, empty), 409, "SHIPMENT_INVALID_TRANSITION");
    assertThat(shipmentStatus(w, trip)).isEqualTo("INVOICED");
  }

  @Test
  void planliSeferIptalindeAracSerbestKalir() throws Exception {
    World w = world("cwc4");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    String truck = compliantVehicle(w, "34CW01");
    String driver = compliantDriver(w, "CW1");
    Trip first = trip(w, customer);
    assign(w, first, Map.of("vehicleId", truck, "driverId", driver)).andExpect(status().isOk());
    move(w, first, "PLANNED");
    Trip second = trip(w, customer);
    expect(
        assign(w, second, Map.of("vehicleId", truck, "driverId", driver)),
        409,
        "ASSIGNMENT_CONFLICT");

    cancel(w, null, first, request(List.of(), List.of(), null))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"));
    assertThat(
            count(
                w,
                "select count(*) from %s.freight_invoice where shipment_id = ?::uuid",
                first.id()))
        .isEqualTo(0);
    assign(w, second, Map.of("vehicleId", truck, "driverId", driver)).andExpect(status().isOk());
  }

  @Test
  void iptalBedeliFaturasiIptalEdilipYenidenKesilirTekGecerliFaturaKalir() throws Exception {
    World w = world("cwc5");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    Trip trip = carrierTrip(w, customer, account(w, AccountType.CARRIER, null));
    move(w, trip, "PLANNED", "LOADED", "IN_TRANSIT");
    String tax = taxRate(w, "K20", "20");
    String subcontract = openCostOf(w, trip, "SUBCONTRACTOR");
    cancel(w, null, trip, request(List.of(), List.of(subcontract), fee("100", tax)))
        .andExpect(status().isOk());
    String first =
        (String)
            row(
                    w,
                    "select id::text as id from %s.freight_invoice where shipment_id = ?::uuid",
                    trip.id())
                .get("id");
    assertThat(accountNet(w, customer)).isEqualByComparingTo("120");

    // Geçerli fatura varken yeniden kesme 409; cari değişmez.
    long before = count(w, "select count(*) from %s.account_transaction");
    expect(reissue(w, null, trip, fee("200", tax)), 409, "INVOICE_ALREADY_ISSUED");
    assertThat(count(w, "select count(*) from %s.account_transaction")).isEqualTo(before);

    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/invoices/" + first + "/cancel"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    assertThat(accountNet(w, customer)).isEqualByComparingTo("0");

    JsonNode reissued =
        body(reissue(w, null, trip, fee("200", tax)).andExpect(status().isCreated()));
    assertThat(reissued.get("kind").asText()).isEqualTo("CANCELLATION_FEE");
    assertThat(reissued.get("status").asText()).isEqualTo("ISSUED");
    assertThat(new BigDecimal(reissued.get("total").get("amount").asText()))
        .isEqualByComparingTo("240");
    assertThat(reissued.get("id").asText()).isNotEqualTo(first);
    String firstNumber =
        (String)
            row(w, "select number from %s.freight_invoice where id = ?::uuid", first).get("number");
    assertThat(reissued.get("number").asText()).isNotEqualTo(firstNumber);
    assertThat(accountNet(w, customer)).isEqualByComparingTo("240");
    assertThat(shipmentStatus(w, trip)).isEqualTo("CANCELLED");
    assertThat(
            count(
                w,
                "select count(*) from %s.freight_invoice where shipment_id = ?::uuid"
                    + " and status = 'ISSUED'",
                trip.id()))
        .isEqualTo(1);
    assertThat(audits(w, "CANCELLATION_FEE_ISSUED", reissued.get("id").asText())).isEqualTo(1);

    // İkinci istek 409; cari hareket sayısı değişmez.
    long afterReissue = count(w, "select count(*) from %s.account_transaction");
    expect(reissue(w, null, trip, fee("200", tax)), 409, "INVOICE_ALREADY_ISSUED");
    assertThat(count(w, "select count(*) from %s.account_transaction")).isEqualTo(afterReissue);

    // Geçmiş: iptal edilen dahil iki fatura, yeniden eskiye.
    JsonNode history =
        body(
            send(w.t(), null, get(SHIPMENT + "/shipments/" + trip.id() + "/invoices"))
                .andExpect(status().isOk()));
    assertThat(history).hasSize(2);
    assertThat(history.get(0).get("id").asText()).isEqualTo(reissued.get("id").asText());
    assertThat(history.get(1).get("status").asText()).isEqualTo("CANCELLED");

    // Kârlılık yeni bedeli gösterir.
    JsonNode profit =
        body(
            send(w.t(), null, get(SHIPMENT + "/shipments/" + trip.id() + "/profit"))
                .andExpect(status().isOk()));
    assertThat(profit.get("revenueTl").decimalValue()).isEqualByComparingTo("200");

    // Yeniden kesilen fatura iptal edilince bakiye 0.
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/invoices/" + reissued.get("id").asText() + "/cancel"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    assertThat(accountNet(w, customer)).isEqualByComparingTo("0");
  }

  @Test
  void bedelsizIptalEdilmisSefereSonradanIptalBedeliKesilir() throws Exception {
    World w = world("cwc6");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    Trip trip = carrierTrip(w, customer, account(w, AccountType.CARRIER, null));
    String tax = taxRate(w, "K20", "20");

    // İptal edilmemiş sefer: 409.
    expect(reissue(w, null, trip, fee("100", tax)), 409, "CANCELLATION_FEE_NOT_ALLOWED");

    move(w, trip, "PLANNED");
    String subcontract = openCostOf(w, trip, "SUBCONTRACTOR");
    cancel(w, null, trip, request(List.of(), List.of(subcontract), null))
        .andExpect(status().isOk());

    // Vade tarihten önce: 400, hiçbir şey yazılmaz.
    Map<String, Object> badDates = new HashMap<>(fee("100", tax));
    badDates.put("dueDate", TODAY.minusDays(1).toString());
    expect(reissue(w, null, trip, badDates), 400, "INVOICE_DATES_INVALID");

    JsonNode invoice =
        body(reissue(w, null, trip, fee("100", tax)).andExpect(status().isCreated()));
    assertThat(invoice.get("kind").asText()).isEqualTo("CANCELLATION_FEE");
    assertThat(accountNet(w, customer)).isEqualByComparingTo("120");
    assertThat(
            count(
                w,
                "select count(*) from %s.account_transaction where source_type = 'FREIGHT_INVOICE'"
                    + " and source_id = ?::uuid",
                invoice.get("id").asText()))
        .isEqualTo(1);
    assertThat(shipmentStatus(w, trip)).isEqualTo("CANCELLED");
  }

  @Test
  void iptalBedeliYenidenKesmeKurYoksa422YetkisizVeBaskaIsYeri403() throws Exception {
    World w = world("cwc7");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    Trip trip = carrierTrip(w, customer, account(w, AccountType.CARRIER, null), "EUR");
    String tax = taxRate(w, "K20", "20");
    move(w, trip, "PLANNED");
    String subcontract = openCostOf(w, trip, "SUBCONTRACTOR");
    cancel(w, null, trip, request(List.of(), List.of(subcontract), null))
        .andExpect(status().isOk());
    long before = count(w, "select count(*) from %s.account_transaction");

    expect(reissue(w, null, trip, fee("100", tax)), 422, "RATE_MISSING");
    String limited = limitedUser(w, "sube", "FINANCE", List.of(w.a2()));
    expect(reissue(w, limited, trip, fee("100", tax)), 403, "BRANCH_OUT_OF_SCOPE");
    reissue(w, userWithRole(w, "ops", "OPERATIONS"), trip, fee("100", tax))
        .andExpect(status().isForbidden());
    send(w.t(), limited, get(SHIPMENT + "/shipments/" + trip.id() + "/invoices"))
        .andExpect(status().isForbidden());

    assertThat(count(w, "select count(*) from %s.account_transaction")).isEqualTo(before);
    assertThat(
            count(
                w,
                "select count(*) from %s.freight_invoice where shipment_id = ?::uuid",
                trip.id()))
        .isEqualTo(0);
  }

  // --- yardımcılar

  private ResultActions reissue(World w, String token, Trip trip, Map<String, Object> fee)
      throws Exception {
    return sendJson(
        w.t(), token, post(SHIPMENT + "/shipments/" + trip.id() + "/cancellation-fee"), fee);
  }

  private static Map<String, Object> request(
      List<Map<String, Object>> approvedCosts, List<String> discarded, Map<String, Object> fee) {
    Map<String, Object> body = new HashMap<>();
    body.put("reason", "Müşteri yükü iptal etti");
    body.put("date", TODAY.toString());
    body.put("dueDate", TODAY.plusDays(30).toString());
    body.put("approvedCosts", approvedCosts);
    body.put("discardedCostIds", discarded);
    body.put("fee", fee);
    return body;
  }

  private static Map<String, Object> approved(String costId, String amount) {
    Map<String, Object> item = new HashMap<>();
    item.put("costId", costId);
    item.put("amount", amount);
    return item;
  }

  private static Map<String, Object> fee(String net, String taxRateId) {
    return Map.of(
        "net",
        net,
        "taxRateId",
        taxRateId,
        "date",
        TODAY.toString(),
        "dueDate",
        TODAY.plusDays(15).toString());
  }

  private ResultActions cancel(World w, String token, Trip trip, Map<String, Object> body)
      throws Exception {
    return sendJson(
        w.t(), token, post(SHIPMENT + "/shipments/" + trip.id() + "/cancel-with-costs"), body);
  }

  private Trip trip(World w, UUID customer) throws Exception {
    return trip(w, customer, "TRY");
  }

  private Trip trip(World w, UUID customer, String currency) throws Exception {
    Instant start = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer.toString());
    body.put("branchId", w.a1());
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", start.toString());
    body.put("plannedDelivery", start.plus(2, ChronoUnit.DAYS).toString());
    body.put("manualNet", "1000");
    body.put("currency", currency);
    body.put("cargo", List.of(Map.of("description", "Kumaş", "weightKg", "500")));
    JsonNode shipment =
        body(
            sendJson(w.t(), null, post(SHIPMENT + "/shipments"), body)
                .andExpect(status().isCreated()));
    return new Trip(shipment.get("id").asText(), shipment.get("legs").get(0).get("id").asText());
  }

  /** Etabı taşerona verilmiş sefer; atamadaki bedel açık taşeron gideri olur. */
  private Trip carrierTrip(World w, UUID customer, UUID carrier) throws Exception {
    return carrierTrip(w, customer, carrier, "TRY");
  }

  private Trip carrierTrip(World w, UUID customer, UUID carrier, String currency) throws Exception {
    Trip trip = trip(w, customer, currency);
    assign(
            w,
            trip,
            Map.of(
                "carrierAccountId",
                carrier.toString(),
                "carrierCost",
                Map.of("amount", "1000", "currency", "TRY")))
        .andExpect(status().isOk());
    return trip;
  }

  private ResultActions assign(World w, Trip trip, Map<String, Object> body) throws Exception {
    return sendJson(w.t(), null, post(SHIPMENT + "/legs/" + trip.leg() + "/assign"), body);
  }

  private void move(World w, Trip trip, String... targets) throws Exception {
    for (String target : targets) {
      sendJson(
              w.t(),
              null,
              post(SHIPMENT + "/shipments/" + trip.id() + "/status"),
              Map.of("status", target))
          .andExpect(status().isOk());
    }
  }

  /** ZTO ekranından kaydedilen taşeron gideri: hemen cariye yazılır (POSTED). */
  private void postSubcontract(World w, Trip trip, String net) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("money", Map.of("amount", net, "currency", "TRY"));
    body.put("vatAmount", "0");
    body.put("withholdingAmount", "0");
    body.put("deductionAmount", "0");
    body.put("documentNo", "TF-1");
    body.put("documentType", "ALIS_FATURASI");
    body.put("costDate", TODAY.toString());
    sendJson(
            w.t(),
            null,
            put(SHIPMENT + "/shipments/" + trip.id() + "/legs/" + trip.leg() + "/subcontract-cost"),
            body)
        .andExpect(status().isOk());
  }

  private String addCost(
      World w, Trip trip, String kind, UUID account, String amount, String currency, String rate)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", kind);
    body.put("accountId", account.toString());
    body.put("money", Map.of("amount", amount, "currency", currency));
    body.put("date", TODAY.toString());
    body.put("exchangeRate", rate);
    return id(sendJson(w.t(), null, post(SHIPMENT + "/shipments/" + trip.id() + "/costs"), body));
  }

  private String openCostOf(World w, Trip trip, String kind) throws Exception {
    for (JsonNode cost :
        body(send(w.t(), null, get(SHIPMENT + "/shipments/" + trip.id() + "/costs")))) {
      if (kind.equals(cost.get("kind").asText()) && "OPEN".equals(cost.get("status").asText())) {
        return cost.get("id").asText();
      }
    }
    throw new AssertionError("Açık gider yok: " + kind);
  }

  private String shipmentStatus(World w, Trip trip) {
    return (String)
        row(w, "select status from %s.shipment where id = ?::uuid", trip.id()).get("status");
  }

  private String taxRate(World w, String code, String vat) throws Exception {
    return id(
        sendJson(
            w.t(),
            null,
            post("/api/v1/crm/tax-rates"),
            Map.of(
                "code",
                code,
                "name",
                code,
                "vatPercent",
                vat,
                "withholdingNumerator",
                0,
                "withholdingDenominator",
                10)));
  }

  private String compliantVehicle(World w, String plate) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", "TRUCK");
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    body.put("branchId", w.a1());
    String id = id(sendJson(w.t(), null, post("/api/v1/fleet/vehicles"), body));
    for (String type : List.of("INSPECTION", "TRAFFIC_INSURANCE")) {
      document(w, "VEHICLE", id, type);
    }
    return id;
  }

  private String compliantDriver(World w, String code) throws Exception {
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
    for (String type : new ArrayList<>(List.of("LICENSE", "SRC", "PSYCHOTECHNIC"))) {
      document(w, "DRIVER", id, type);
    }
    return id;
  }

  private void document(World w, String subject, String id, String type) throws Exception {
    sendJson(
            w.t(),
            null,
            post("/api/v1/fleet/" + subject + "/" + id + "/documents"),
            Map.of("docType", type, "expiresOn", FAR))
        .andExpect(status().isCreated());
  }
}
