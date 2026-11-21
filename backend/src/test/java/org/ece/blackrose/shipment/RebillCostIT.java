package org.ece.blackrose.shipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.ResultActions;

/**
 * P4-B2b (DA-1 1.40, 02 karar 31): masrafın sahibi. Müşteriye yansıtılacak sefer gideri ve araç
 * masrafı faturalanana dek "müşteriden tahsil edilecekler" listesinde görünür; navlun faturasına
 * kalem olarak eklenir (bir gider tek fatura), cariye tek fatura kaydı yazılır; fatura iptalinde
 * gider listeye döner; kapanış ve araç özetinde uyarı.
 */
class RebillCostIT extends SettlementTestSupport {

  private static final String SHIPMENT = "/api/v1/shipment";
  private static final String REBILL = SHIPMENT + "/rebill-costs";

  private record Trip(String id, String leg) {}

  @Test
  void yansitilacakGiderFaturayaEklenirListedenDuserIptaldeGeriDonerVeCariTekKayit()
      throws Exception {
    World w = world("rb1");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID other = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    String tax = taxRate(w, "RB20", "20");
    Trip trip = trip(w, customer);

    // Müşteriye yansıtılacak (müşteri boş → seferin müşterisi) ve bize ait gider.
    JsonNode fuel = body(addCost(w, trip, "FUEL", supplier, "200", "CUSTOMER", null));
    assertThat(fuel.get("rebill").asText()).isEqualTo("CUSTOMER");
    assertThat(fuel.get("rebillAccountId").asText()).isEqualTo(customer.toString());
    String fuelId = fuel.get("id").asText();
    JsonNode toll = body(addCost(w, trip, "TOLL", supplier, "100", null, null));
    assertThat(toll.get("rebill").asText()).isEqualTo("OURS");

    // Sefersiz araç masrafı: yansıtılacak müşteri zorunlu; listede seferi boş görünür.
    String vehicle = vehicle(w, "34RB01");
    expect(rebillExpense(w, vehicle, "300", "CUSTOMER", null), 400, "REBILL_ACCOUNT_REQUIRED");
    String expense = id(rebillExpense(w, vehicle, "300", "CUSTOMER", customer));
    JsonNode beforeLink = list(w, null, Map.of("vehicleId", vehicle));
    assertThat(beforeLink.get("totalElements").asLong()).isEqualTo(1);
    JsonNode unlinked = beforeLink.get("content").get(0);
    assertThat(unlinked.get("source").asText()).isEqualTo("VEHICLE_EXPENSE");
    assertThat(unlinked.get("shipmentId").isNull()).isTrue();
    assertThat(unlinked.get("pendingDays").asInt()).isZero();

    // Sefere bağlanan araç masrafı listede bir kez (sefer gideri olarak) görünür.
    String linked = id(linkExpense(w, trip, expense));
    JsonNode afterLink = list(w, null, Map.of("vehicleId", vehicle));
    assertThat(afterLink.get("totalElements").asLong()).isEqualTo(1);
    assertThat(afterLink.get("content").get(0).get("id").asText()).isEqualTo(linked);
    assertThat(afterLink.get("content").get(0).get("source").asText()).isEqualTo("TRIP_COST");
    JsonNode tripItems = list(w, null, Map.of("shipmentId", trip.id()));
    assertThat(ids(tripItems)).containsExactlyInAnyOrder(fuelId, linked);

    // Süzgeç adetleri (müşteri alanı) ve özet.
    JsonNode facets = body(send(w.t(), null, get(REBILL + "/facets")).andExpect(status().isOk()));
    JsonNode account = facet(facets, "account");
    assertThat(account.get("values").get(0).get("value").asText()).isEqualTo(customer.toString());
    assertThat(account.get("values").get(0).get("count").asLong()).isEqualTo(2);
    JsonNode summary = summary(w, null, "shipmentId", trip.id());
    assertThat(summary.get("count").asLong()).isEqualTo(2);
    assertThat(new BigDecimal(summary.get("totalTl").asText())).isEqualByComparingTo("500");

    deliver(w, trip);
    // Başka müşteriye yansıtılacak gider bu faturaya eklenemez; başka seferin gideri de.
    String foreign = id(addCost(w, trip, "OTHER", supplier, "50", "CUSTOMER", other));
    expect(invoice(w, trip, List.of(foreign), tax), 422, "REBILL_ACCOUNT_MISMATCH");
    expect(invoice(w, trip, List.of(toll.get("id").asText()), tax), 422, "COST_NOT_REBILLABLE");
    sendJson(w.t(), null, put(SHIPMENT + "/costs/" + foreign + "/rebill"), Map.of("rebill", "OURS"))
        .andExpect(status().isOk());

    JsonNode issued = body(invoice(w, trip, List.of(fuelId), tax).andExpect(status().isCreated()));
    // Başlık navlunu ve kalemi içerir: 1000 + 200 net, kalem KDV'si 40.
    assertThat(new BigDecimal(issued.get("net").get("amount").asText()))
        .isEqualByComparingTo("1200");
    BigDecimal total = new BigDecimal(issued.get("total").get("amount").asText());
    String invoiceId = issued.get("id").asText();
    JsonNode lines =
        body(
            send(w.t(), null, get(SHIPMENT + "/invoices/" + invoiceId + "/lines"))
                .andExpect(status().isOk()));
    assertThat(lines).hasSize(1);
    assertThat(lines.get(0).get("tripCostId").asText()).isEqualTo(fuelId);
    assertThat(new BigDecimal(lines.get(0).get("vat").get("amount").asText()))
        .isEqualByComparingTo("40");
    // PDF kalem dökümü basar (navlun + yansıtılan gider).
    byte[] pdf =
        send(w.t(), null, get(SHIPMENT + "/invoices/" + invoiceId + "/pdf"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    String pdfText =
        new com.lowagie.text.pdf.parser.PdfTextExtractor(new com.lowagie.text.pdf.PdfReader(pdf))
            .getTextFromPage(1);
    assertThat(pdfText).contains("Navlun bedeli").contains("Kalem");
    // Cariye tek fatura kaydı (kalem başına yazım yok).
    assertThat(
            count(
                w,
                "select count(*) from %s.account_transaction where account_id = ?"
                    + " and deleted = false",
                customer))
        .isEqualTo(1);
    assertThat(accountNet(w, customer)).isEqualByComparingTo(total);
    // Faturalanan gider listeden düşer; ikinci faturaya eklenemez (kısmi tekil dizin).
    assertThat(ids(list(w, null, Map.of("shipmentId", trip.id())))).containsExactly(linked);
    assertThatThrownBy(
            () ->
                insert(
                    w,
                    "freight_invoice_line",
                    Map.of(
                        "invoice_id",
                        UUID.fromString(invoiceId),
                        "trip_cost_id",
                        UUID.fromString(fuelId))))
        .isInstanceOf(DataIntegrityViolationException.class);
    // Faturası kesilmiş sefere geç gelen yansıtılacak gider eklenemez; bize ait gider eklenir.
    expect(
        addCost(w, trip, "TOLL", supplier, "10", "CUSTOMER", null),
        422,
        "SHIPMENT_ALREADY_INVOICED");
    addCost(w, trip, "TOLL", supplier, "10", null, null).andExpect(status().isCreated());
    // Faturadaki gider yeniden sınıflandırılamaz.
    expect(
        sendJson(
            w.t(), null, put(SHIPMENT + "/costs/" + fuelId + "/rebill"), Map.of("rebill", "OURS")),
        409,
        "REBILL_ALREADY_INVOICED");

    // Fatura iptali: kalem silinir, gider listeye döner, cari sıfırlanır.
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/invoices/" + invoiceId + "/cancel"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    assertThat(ids(list(w, null, Map.of("shipmentId", trip.id()))))
        .containsExactlyInAnyOrder(fuelId, linked);
    assertThat(accountNet(w, customer)).isEqualByComparingTo("0");
    assertThat(
            count(
                w,
                "select count(*) from %s.freight_invoice_line where trip_cost_id = ?"
                    + " and deleted = false",
                UUID.fromString(fuelId)))
        .isZero();

    // Yeniden kesilen fatura aynı gideri yeniden alır; kapanış yanıtı kalan için uyarır.
    invoice(w, trip, List.of(fuelId), tax).andExpect(status().isCreated());
    JsonNode closed =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(SHIPMENT + "/shipments/" + trip.id() + "/close"),
                    Map.of("date", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()))
                .andExpect(status().isOk()));
    JsonNode warning = closed.get("unbilledRebill");
    assertThat(warning.get("count").asLong()).isEqualTo(1);
    assertThat(new BigDecimal(warning.get("totalTl").asText())).isEqualByComparingTo("300");
    // Araç özeti: faturalanmamış yansıtılacak masraf.
    JsonNode vehicleSummary = summary(w, null, "vehicleId", vehicle);
    assertThat(vehicleSummary.get("count").asLong()).isEqualTo(1);
    assertThat(new BigDecimal(vehicleSummary.get("totals").get(0).get("amount").asText()))
        .isEqualByComparingTo("300");
    // Yansıtılan gider gelir olarak da görünür (fatura netinde).
    JsonNode profit =
        body(
            send(w.t(), null, get(SHIPMENT + "/shipments/" + trip.id() + "/profit"))
                .andExpect(status().isOk()));
    assertThat(profit.get("revenueTl").decimalValue()).isEqualByComparingTo("1200");
  }

  @Test
  void limitedKullaniciBaskaIsYerininGiderleriniGormezVeDegistiremez() throws Exception {
    World w = world("rb2");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    Trip trip = trip(w, customer);
    String cost = id(addCost(w, trip, "FUEL", supplier, "200", "CUSTOMER", null));
    String limited = limitedUser(w, "sube", "FINANCE", List.of(w.a2()));
    String ops = limitedUser(w, "ops", "OPERATIONS", List.of(w.a2()));
    String warehouse = userWithRole(w, "depo", "WAREHOUSE");

    assertThat(list(w, null, Map.of()).get("totalElements").asLong()).isEqualTo(1);
    assertThat(list(w, limited, Map.of()).get("totalElements").asLong()).isZero();
    JsonNode facets =
        body(send(w.t(), limited, get(REBILL + "/facets")).andExpect(status().isOk()));
    assertThat(facet(facets, "account").get("values")).isEmpty();
    expect(
        send(w.t(), limited, get(REBILL + "/summary").param("shipmentId", trip.id())),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        sendJson(
            w.t(), ops, put(SHIPMENT + "/costs/" + cost + "/rebill"), Map.of("rebill", "OURS")),
        403,
        "BRANCH_OUT_OF_SCOPE");
    send(w.t(), warehouse, get(REBILL)).andExpect(status().isForbidden());
    sendJson(w.t(), limited, put(SHIPMENT + "/costs/" + cost + "/rebill"), Map.of("rebill", "OURS"))
        .andExpect(status().isForbidden());
  }

  /**
   * İptal edilen sefer faturalanamaz: yansıtılacak gider gelir tahmini sayılmaz (zarar gizlenmez),
   * "müşteriden tahsil edilecekler"den düşer ve iptal edilmiş sefere yeni yansıtma yazılamaz. Canlı
   * seferde liste alt toplamı kâr hesabıyla aynı tahmini içerir.
   */
  @Test
  void iptalEdilenSeferdeYansitmaGelirSayilmazListedenDuserVeYeniYansitmaReddedilir()
      throws Exception {
    World w = world("rb3");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    Trip trip = trip(w, customer);
    String rebilled = id(addCost(w, trip, "FUEL", supplier, "1000", "CUSTOMER", null));
    String subcontract = null;
    for (JsonNode cost :
        body(send(w.t(), null, get(SHIPMENT + "/shipments/" + trip.id() + "/costs")))) {
      if ("SUBCONTRACTOR".equals(cost.get("kind").asText())) {
        subcontract = cost.get("id").asText();
      }
    }

    // Canlı sefer: liste alt toplamı = kâr ekranı geliri (navlun 1000 + yansıtılacak 1000).
    JsonNode liveProfit = profit(w, trip);
    assertThat(liveProfit.get("revenueTl").decimalValue()).isEqualByComparingTo("2000");
    JsonNode totals =
        body(send(w.t(), null, get(SHIPMENT + "/shipments").param("accountId", customer.toString()))
                .andExpect(status().isOk()))
            .get("totals");
    assertThat(totals.get("revenueTl").decimalValue()).isEqualByComparingTo("2000");

    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/shipments/" + trip.id() + "/status"),
            Map.of("status", "PLANNED"))
        .andExpect(status().isOk());
    Map<String, Object> cancel = new HashMap<>();
    cancel.put("reason", "Müşteri iptal etti");
    cancel.put("date", TODAY.toString());
    cancel.put("dueDate", TODAY.plusDays(30).toString());
    cancel.put("approvedCosts", List.of(Map.of("costId", rebilled)));
    cancel.put("discardedCostIds", List.of(subcontract));
    sendJson(w.t(), null, post(SHIPMENT + "/shipments/" + trip.id() + "/cancel-with-costs"), cancel)
        .andExpect(status().isOk());

    JsonNode profit = profit(w, trip);
    assertThat(profit.get("revenueTl").decimalValue()).isEqualByComparingTo("0");
    assertThat(profit.get("costTl").decimalValue()).isEqualByComparingTo("1000");
    assertThat(profit.get("marginTl").decimalValue()).isEqualByComparingTo("-1000");
    assertThat(list(w, null, Map.of("shipmentId", trip.id())).get("totalElements").asLong())
        .isZero();
    assertThat(summary(w, null, "shipmentId", trip.id()).get("count").asLong()).isZero();
    expect(
        sendJson(
            w.t(),
            null,
            put(SHIPMENT + "/costs/" + rebilled + "/rebill"),
            Map.of("rebill", "CUSTOMER")),
        422,
        "SHIPMENT_CANCELLED");
  }

  /**
   * Sefere bağlanan araç masrafı KDV dahildir: kaleme net ayrıştırılarak eklenir. Başka müşteriye
   * yansıtılacak gider faturalanabilir görünmez. Faturadaki araç masrafı ters çevrilemez; iptal
   * edilen faturanın PDF'i kalemleri göstermeye devam eder.
   */
  @Test
  void aracMasrafiKdvDahilAyrisirFaturadakiMasrafTersCevrilemezIptalPdfKalemliKalir()
      throws Exception {
    World w = world("rb4");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID other = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    String tax = taxRate(w, "RB4", "20");
    Trip trip = trip(w, customer);
    String vehicle = vehicle(w, "34RB04");
    String expense = id(rebillExpense(w, vehicle, "1200", "CUSTOMER", customer));
    String linked = id(linkExpense(w, trip, expense));
    String foreign = id(addCost(w, trip, "OTHER", supplier, "50", "CUSTOMER", other));
    deliver(w, trip);

    Map<String, Boolean> invoiceable = new HashMap<>();
    list(w, null, Map.of("shipmentId", trip.id()))
        .get("content")
        .forEach(
            row -> invoiceable.put(row.get("id").asText(), row.get("invoiceable").asBoolean()));
    assertThat(invoiceable).containsEntry(linked, true).containsEntry(foreign, false);

    JsonNode issued = body(invoice(w, trip, List.of(linked), tax).andExpect(status().isCreated()));
    String invoiceId = issued.get("id").asText();
    JsonNode lines =
        body(
            send(w.t(), null, get(SHIPMENT + "/invoices/" + invoiceId + "/lines"))
                .andExpect(status().isOk()));
    assertThat(new BigDecimal(lines.get(0).get("net").get("amount").asText()))
        .isEqualByComparingTo("1000");
    assertThat(new BigDecimal(lines.get(0).get("vat").get("amount").asText()))
        .isEqualByComparingTo("200");
    assertThat(new BigDecimal(issued.get("net").get("amount").asText()))
        .isEqualByComparingTo("2000");

    expect(
        sendJson(
            w.t(),
            null,
            post("/api/v1/fleet/expenses/" + expense + "/reverse"),
            Map.of("date", TODAY.toString())),
        409,
        "REBILL_ALREADY_INVOICED");

    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/invoices/" + invoiceId + "/cancel"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    byte[] pdf =
        send(w.t(), null, get(SHIPMENT + "/invoices/" + invoiceId + "/pdf"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    String pdfText =
        new com.lowagie.text.pdf.parser.PdfTextExtractor(new com.lowagie.text.pdf.PdfReader(pdf))
            .getTextFromPage(1);
    assertThat(pdfText).contains("Kalem").contains("Navlun bedeli");
  }

  // --- yardımcılar

  private JsonNode profit(World w, Trip trip) throws Exception {
    return body(
        send(w.t(), null, get(SHIPMENT + "/shipments/" + trip.id() + "/profit"))
            .andExpect(status().isOk()));
  }

  private JsonNode list(World w, String token, Map<String, String> params) throws Exception {
    var request = get(REBILL);
    params.forEach(request::param);
    return body(send(w.t(), token, request).andExpect(status().isOk()));
  }

  private JsonNode summary(World w, String token, String param, String value) throws Exception {
    return body(
        send(w.t(), token, get(REBILL + "/summary").param(param, value))
            .andExpect(status().isOk()));
  }

  private static List<String> ids(JsonNode page) {
    List<String> result = new ArrayList<>();
    page.get("content").forEach(item -> result.add(item.get("id").asText()));
    return result;
  }

  private static JsonNode facet(JsonNode facets, String field) {
    for (JsonNode facet : facets) {
      if (field.equals(facet.get("field").asText())) {
        return facet;
      }
    }
    throw new AssertionError("Süzgeç yok: " + field);
  }

  private ResultActions addCost(
      World w, Trip trip, String kind, UUID account, String amount, String rebill, UUID target)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", kind);
    body.put("accountId", account.toString());
    body.put("money", Map.of("amount", amount, "currency", "TRY"));
    body.put("date", TODAY.toString());
    body.put("rebill", rebill);
    body.put("rebillAccountId", target == null ? null : target.toString());
    return sendJson(w.t(), null, post(SHIPMENT + "/shipments/" + trip.id() + "/costs"), body);
  }

  private ResultActions linkExpense(World w, Trip trip, String expense) throws Exception {
    return sendJson(
        w.t(),
        null,
        post(SHIPMENT + "/shipments/" + trip.id() + "/costs"),
        Map.of("kind", "OTHER", "vehicleExpenseId", expense));
  }

  private ResultActions rebillExpense(
      World w, String vehicle, String amount, String rebill, UUID target) throws Exception {
    Map<String, Object> expense = new HashMap<>();
    expense.put("kind", "REPAIR");
    expense.put("date", TODAY.toString());
    expense.put("branchId", w.a1());
    expense.put("fundAccountId", w.fundA1());
    expense.put("money", Map.of("amount", amount, "currency", "TRY"));
    expense.put("rebill", rebill);
    expense.put("rebillAccountId", target == null ? null : target.toString());
    return sendJson(w.t(), null, post("/api/v1/fleet/vehicles/" + vehicle + "/expenses"), expense);
  }

  private ResultActions invoice(World w, Trip trip, List<String> costs, String tax)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("invoiceDate", TODAY.toString());
    body.put("dueDate", TODAY.plusDays(30).toString());
    body.put("rebillCostIds", costs);
    body.put("rebillTaxRateId", tax);
    return sendJson(w.t(), null, post(SHIPMENT + "/shipments/" + trip.id() + "/invoice"), body);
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
    Trip trip =
        new Trip(shipment.get("id").asText(), shipment.get("legs").get(0).get("id").asText());
    // Teslim için etaba taşeron atanır (taşeron gideri bize ait).
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/legs/" + trip.leg() + "/assign"),
            Map.of(
                "carrierAccountId",
                account(w, AccountType.CARRIER, null).toString(),
                "carrierCost",
                Map.of("amount", "400", "currency", "TRY")))
        .andExpect(status().isOk());
    return trip;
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
}
