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

/**
 * P6-B1 (DA-1 1.11, 1.23, 1.40): toplu (çok seferli) navlun faturası. Müşteri + şirket + para
 * birimiyle faturası kesilmemiş teslim edilmiş seferler ve açık müşteri payları listelenir; seçilen
 * seferler tek faturada birer kalem olur, cariye tek borç yazılır, seferler INVOICED olur. İptal
 * tüm seferleri DELIVERED'a döndürür ve ters kayıt yazar.
 */
class BulkFreightInvoiceIT extends SettlementTestSupport {

  private static final String SHIPMENT = "/api/v1/shipment";
  private static final String UNINVOICED = SHIPMENT + "/shipments/uninvoiced";
  private static final String BULK = SHIPMENT + "/freight-invoices/bulk";

  @Test
  void ucSeferTekFaturaCariyeTekBorcIptaldeHepsiGeriDoner() throws Exception {
    World w = world("bf1");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    String tax = taxRate(w, "BF20", "20");
    String t1 = trip(w, customer, w.a1(), "34BF01");
    String t2 = trip(w, customer, w.a1(), "34BF02");
    String t3 = trip(w, customer, w.a2(), "34BF03");
    String fuel = id(addCost(w, t1, supplier, "200"));
    for (String trip : List.of(t1, t2, t3)) {
      deliver(w, trip);
    }

    JsonNode open = uninvoiced(w, null, customer, w.companyA(), "TRY");
    assertThat(shipmentIds(open)).containsExactlyInAnyOrder(t1, t2, t3);
    JsonNode first = shipmentRow(open, t1);
    assertThat(first.get("plates").asText()).contains("34BF01");
    assertThat(new BigDecimal(first.get("net").get("amount").asText()))
        .isEqualByComparingTo("1000");
    assertThat(open.get("rebills")).hasSize(1);
    JsonNode rebill = open.get("rebills").get(0);
    assertThat(rebill.get("tripCostId").asText()).isEqualTo(fuel);
    assertThat(rebill.get("shipmentId").asText()).isEqualTo(t1);
    String share = rebill.get("shareId").asText();
    // Başka şirket ya da para birimi süzgeci boş döner.
    assertThat(uninvoiced(w, null, customer, w.companyB(), "TRY").get("shipments")).isEmpty();
    assertThat(uninvoiced(w, null, customer, w.companyA(), "USD").get("shipments")).isEmpty();

    Map<String, Object> request = bulk(w, customer, "TF-0001", List.of(t1, t2, t3), List.of(share));
    request.put("rebillTaxRateId", tax);
    JsonNode issued =
        body(sendJson(w.t(), null, post(BULK), request).andExpect(status().isCreated()));
    String invoiceId = issued.get("id").asText();
    assertThat(issued.get("kind").asText()).isEqualTo("BULK");
    assertThat(issued.get("shipmentId").isNull()).isTrue();
    assertThat(issued.get("number").asText()).isEqualTo("TF-0001");
    // 3 × 1000 navlun + 200 yansıtılan gider.
    assertThat(new BigDecimal(issued.get("net").get("amount").asText()))
        .isEqualByComparingTo("3200");
    BigDecimal total = new BigDecimal(issued.get("total").get("amount").asText());

    // Çift gönderim: aynı istek aynı faturayı döner, ikinci fatura yazılmaz.
    JsonNode again =
        body(sendJson(w.t(), null, post(BULK), request).andExpect(status().isCreated()));
    assertThat(again.get("id").asText()).isEqualTo(invoiceId);
    assertThat(count(w, "select count(*) from %s.freight_invoice where number = 'TF-0001'"))
        .isEqualTo(1);

    for (String trip : List.of(t1, t2, t3)) {
      assertThat(statusOf(w, trip)).isEqualTo("INVOICED");
      JsonNode current =
          body(
              send(w.t(), null, get(SHIPMENT + "/shipments/" + trip + "/invoice"))
                  .andExpect(status().isOk()));
      assertThat(current.get("id").asText()).isEqualTo(invoiceId);
    }
    JsonNode history =
        body(
            send(w.t(), null, get(SHIPMENT + "/shipments/" + t2 + "/invoices"))
                .andExpect(status().isOk()));
    assertThat(history.findValuesAsText("id")).containsExactly(invoiceId);
    // Cariye tek borç.
    assertThat(
            count(
                w,
                "select count(*) from %s.account_transaction where account_id = ?"
                    + " and deleted = false",
                customer))
        .isEqualTo(1);
    assertThat(accountNet(w, customer)).isEqualByComparingTo(total);

    // Kalemler: sefer başına bir kalem (plaka ve güzergâh açıklamada) + yansıtılan gider.
    JsonNode lines =
        body(
            send(w.t(), null, get(SHIPMENT + "/invoices/" + invoiceId + "/lines"))
                .andExpect(status().isOk()));
    assertThat(lines).hasSize(4);
    List<String> lineShipments = new ArrayList<>();
    for (JsonNode line : lines) {
      if (!line.get("shipmentId").isNull()) {
        lineShipments.add(line.get("shipmentId").asText());
        assertThat(line.get("description").asText()).contains("İstanbul").contains("Ankara");
      } else {
        assertThat(line.get("tripCostId").asText()).isEqualTo(fuel);
      }
    }
    assertThat(lineShipments).containsExactlyInAnyOrder(t1, t2, t3);
    assertThat(lines.toString()).contains("34BF02");

    // Faturalanan sefer ve pay listeden düşer; tek seferli fatura yolu reddeder.
    JsonNode after = uninvoiced(w, null, customer, w.companyA(), "TRY");
    assertThat(after.get("shipments")).isEmpty();
    assertThat(after.get("rebills")).isEmpty();
    expect(singleInvoice(w, t1), 409, "INVOICE_NOT_ALLOWED");

    // Belge yüklenmedi: "fatura belgesi yok" toplu faturadaki seferde de görünür.
    JsonNode list =
        body(
            send(w.t(), null, get(SHIPMENT + "/shipments").param("size", "50"))
                .andExpect(status().isOk()));
    assertThat(missing(list, t2)).contains("INVOICE_DOCUMENT_MISSING");
    // Kârlılık: seferin navlunu + yansıtılan gideri gelirdir.
    JsonNode profit =
        body(
            send(w.t(), null, get(SHIPMENT + "/shipments/" + t1 + "/profit"))
                .andExpect(status().isOk()));
    assertThat(profit.get("revenueTl").decimalValue()).isEqualByComparingTo("1200");
    assertThat(profit.get("invoiced").asBoolean()).isTrue();
    // Kârlılık raporu da toplu fatura kalemlerini gelir sayar (sefer ekranıyla aynı).
    JsonNode report =
        body(
            send(
                    w.t(),
                    null,
                    get("/api/v1/reports/profitability")
                        .param("group", "SHIPMENT")
                        .param("from", TODAY.minusDays(10).toString())
                        .param("to", TODAY.plusDays(10).toString()))
                .andExpect(status().isOk()));
    assertThat(report.get("revenueTl").decimalValue()).isEqualByComparingTo("3200");
    for (JsonNode reportRow : report.get("rows")) {
      if (t1.equals(reportRow.get("key").asText())) {
        assertThat(reportRow.get("revenueTl").decimalValue()).isEqualByComparingTo("1200");
      }
    }
    JsonNode kpi =
        body(
            send(
                    w.t(),
                    null,
                    get("/api/v1/reports/kpi")
                        .param("from", TODAY.minusDays(10).toString())
                        .param("to", TODAY.plusDays(10).toString()))
                .andExpect(status().isOk()));
    assertThat(kpi.get("averageFreightTl").decimalValue()).isEqualByComparingTo("1000");
    // Arama fatura numarasını toplu faturada da bulur.
    JsonNode searched =
        body(
            send(w.t(), null, get(SHIPMENT + "/shipments").param("search", "tf-0001"))
                .andExpect(status().isOk()));
    assertThat(searched.get("content").findValuesAsText("id")).contains(t1, t2, t3);

    // İptal: üç sefer DELIVERED, cari ters kayıtla sıfır, pay yeniden açık.
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/invoices/" + invoiceId + "/cancel"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    for (String trip : List.of(t1, t2, t3)) {
      assertThat(statusOf(w, trip)).isEqualTo("DELIVERED");
    }
    assertThat(accountNet(w, customer)).isEqualByComparingTo("0");
    assertThat(
            count(
                w,
                "select count(*) from %s.account_transaction where account_id = ?"
                    + " and deleted = false",
                customer))
        .isEqualTo(2);
    JsonNode reopened = uninvoiced(w, null, customer, w.companyA(), "TRY");
    assertThat(shipmentIds(reopened)).containsExactlyInAnyOrder(t1, t2, t3);
    assertThat(reopened.get("rebills")).hasSize(1);
    // İptal ikinci kez çağrılırsa değişmez.
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/invoices/" + invoiceId + "/cancel"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    assertThat(accountNet(w, customer)).isEqualByComparingTo("0");
    // İptal edilen faturanın belgesi kalemleriyle basılır.
    byte[] pdf =
        send(w.t(), null, get(SHIPMENT + "/invoices/" + invoiceId + "/pdf"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    String text =
        new com.lowagie.text.pdf.parser.PdfTextExtractor(new com.lowagie.text.pdf.PdfReader(pdf))
            .getTextFromPage(1);
    assertThat(text).contains("TF-0001").contains("34BF03").doesNotContain("Navlun bedeli");
    // Seferler yeniden (tek tek) faturalanabilir; iptal edilen numara yeniden kullanılamaz.
    String serial =
        body(singleInvoice(w, t1).andExpect(status().isCreated())).get("number").asText();
    // Otomatik serinin biçimindeki numara elle verilemez (sonraki tek seferli fatura kilitlenirdi).
    String nextSerial =
        serial.substring(0, serial.lastIndexOf('-') + 1)
            + String.format(
                "%0" + (serial.length() - serial.lastIndexOf('-') - 1) + "d",
                Long.parseLong(serial.substring(serial.lastIndexOf('-') + 1)) + 1);
    expect(
        sendJson(w.t(), null, post(BULK), bulk(w, customer, nextSerial, List.of(t2), List.of())),
        409,
        "INVOICE_NUMBER_RESERVED");
    expect(
        sendJson(w.t(), null, post(BULK), bulk(w, customer, "TF-0001", List.of(t2), List.of())),
        409,
        "INVOICE_NUMBER_TAKEN");
    // Ek güvence: serinin sıradaki numarası (eski veriyle) doluysa sayaç ilerler, seri kilitlenmez.
    jdbc.update(
        "update \"%s\".freight_invoice set number = ? where id = ?::uuid".formatted(w.schema()),
        nextSerial,
        invoiceId);
    String afterTaken =
        body(singleInvoice(w, t3).andExpect(status().isCreated())).get("number").asText();
    assertThat(afterTaken).isNotEqualTo(nextSerial).startsWith(serial.substring(0, 3));
  }

  @Test
  void farkliSirketParaBirimiMusteriVeDurum409DogrulamaHatasi400() throws Exception {
    World w = world("bf2");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID other = account(w, AccountType.CUSTOMER, null);
    String a = trip(w, customer, w.a1(), "34BF21");
    String b = trip(w, customer, w.b1(), "34BF22");
    String foreign = trip(w, other, w.a1(), "34BF23");
    String planned = trip(w, customer, w.a1(), "34BF24");
    for (String trip : List.of(a, b, foreign)) {
      deliver(w, trip);
    }

    expect(
        sendJson(w.t(), null, post(BULK), bulk(w, customer, "X-1", List.of(a, b), List.of())),
        409,
        "BULK_INVOICE_COMPANY_MISMATCH");
    Map<String, Object> usd = bulk(w, customer, "X-1", List.of(a), List.of());
    usd.put("currency", "USD");
    expect(sendJson(w.t(), null, post(BULK), usd), 409, "BULK_INVOICE_CURRENCY_MISMATCH");
    expect(
        sendJson(w.t(), null, post(BULK), bulk(w, customer, "X-1", List.of(a, foreign), List.of())),
        409,
        "BULK_INVOICE_ACCOUNT_MISMATCH");
    expect(
        sendJson(w.t(), null, post(BULK), bulk(w, customer, "X-1", List.of(a, planned), List.of())),
        409,
        "INVOICE_NOT_ALLOWED");
    expect(
        sendJson(
            w.t(),
            null,
            post(BULK),
            bulk(w, customer, "X-1", List.of(a), List.of(UUID.randomUUID().toString()))),
        409,
        "REBILL_NOT_OPEN");
    expect(
        sendJson(w.t(), null, post(BULK), bulk(w, customer, "X-1", List.of(), List.of())),
        400,
        "BULK_INVOICE_EMPTY");
    expect(
        sendJson(w.t(), null, post(BULK), bulk(w, customer, "X-1", List.of(a, a), List.of())),
        400,
        "SHIPMENT_DUPLICATED");
    Map<String, Object> dates = bulk(w, customer, "X-1", List.of(a), List.of());
    dates.put("dueDate", TODAY.minusDays(1).toString());
    expect(sendJson(w.t(), null, post(BULK), dates), 400, "INVOICE_DATES_INVALID");
    Map<String, Object> blank = bulk(w, customer, " ", List.of(a), List.of());
    sendJson(w.t(), null, post(BULK), blank).andExpect(status().isBadRequest());
    // Hiçbir şey yazılmadı.
    assertThat(accountNet(w, customer)).isEqualByComparingTo("0");
    assertThat(statusOf(w, a)).isEqualTo("DELIVERED");

    // Aynı numara başka içerikle (başka sefer) 409; şirket B'de aynı numara serbest.
    String issued =
        id(sendJson(w.t(), null, post(BULK), bulk(w, customer, "X-1", List.of(a), List.of())));
    // Kapanmış seferin toplu faturası iptal edilemez.
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/shipments/" + a + "/close"),
            Map.of("date", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()))
        .andExpect(status().isOk());
    expect(
        sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/invoices/" + issued + "/cancel"),
            Map.of("date", TODAY.toString())),
        409,
        "INVOICE_NOT_CANCELLABLE");
    // Tarih aralığı ters ise 400.
    expect(
        send(
            w.t(),
            null,
            get(UNINVOICED)
                .param("accountId", customer.toString())
                .param("companyId", w.companyA())
                .param("currency", "TRY")
                .param("from", TODAY.toString())
                .param("to", TODAY.minusDays(1).toString())),
        400,
        "DATE_RANGE_INVALID");
    Map<String, Object> companyB = bulk(w, customer, "X-1", List.of(b), List.of());
    companyB.put("companyId", w.companyB());
    sendJson(w.t(), null, post(BULK), companyB).andExpect(status().isCreated());
    String c = trip(w, customer, w.a1(), "34BF25");
    deliver(w, c);
    expect(
        sendJson(w.t(), null, post(BULK), bulk(w, customer, "X-1", List.of(c), List.of())),
        409,
        "INVOICE_NUMBER_TAKEN");
  }

  /**
   * Kısmi faturalanan seferin (tek seferli faturaya yalnız bir yansıtma kalemi alınmış) kalan
   * yansıtma kalemi sonraki toplu faturada seçilir; toplu faturanın iptali yalnız kendi seferini
   * geri döndürür.
   */
  @Test
  void kismiFaturalananSeferinKalanYansitmaKalemiTopluFaturadaSecilir() throws Exception {
    World w = world("bf3");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    String tax = taxRate(w, "BF3", "20");
    String partial = trip(w, customer, w.a1(), "34BF31");
    String next = trip(w, customer, w.a1(), "34BF32");
    String fuel = id(addCost(w, partial, supplier, "100"));
    String toll = id(addCost(w, partial, supplier, "50"));
    deliver(w, partial);
    deliver(w, next);
    Map<String, Object> single = new HashMap<>();
    single.put("invoiceDate", TODAY.toString());
    single.put("dueDate", TODAY.plusDays(30).toString());
    single.put("rebillCostIds", List.of(fuel));
    single.put("rebillTaxRateId", tax);
    sendJson(w.t(), null, post(SHIPMENT + "/shipments/" + partial + "/invoice"), single)
        .andExpect(status().isCreated());

    JsonNode open = uninvoiced(w, null, customer, w.companyA(), "TRY");
    assertThat(shipmentIds(open)).containsExactly(next);
    assertThat(open.get("rebills")).hasSize(1);
    assertThat(open.get("rebills").get(0).get("tripCostId").asText()).isEqualTo(toll);
    String share = open.get("rebills").get(0).get("shareId").asText();

    // Başka müşterinin açık payı bu faturaya eklenemez; vergi oranı verilmezse seferin KDV'si.
    UUID other = account(w, AccountType.CUSTOMER, null);
    String foreignTrip = trip(w, other, w.a1(), "34BF33");
    String foreignCost = id(addCost(w, foreignTrip, supplier, "70"));
    String foreignShare =
        row(
                w,
                "select id::text as id from %s.cost_share where source_id = ?::uuid"
                    + " and party = 'CUSTOMER'",
                foreignCost)
            .get("id")
            .toString();
    expect(
        sendJson(
            w.t(),
            null,
            post(BULK),
            bulk(w, customer, "TF-3", List.of(next), List.of(foreignShare))),
        409,
        "BULK_INVOICE_ACCOUNT_MISMATCH");

    Map<String, Object> request = bulk(w, customer, "TF-3", List.of(next), List.of(share));
    request.put("rebillTaxRateId", tax);
    JsonNode issued =
        body(sendJson(w.t(), null, post(BULK), request).andExpect(status().isCreated()));
    assertThat(new BigDecimal(issued.get("net").get("amount").asText()))
        .isEqualByComparingTo("1050");
    assertThat(uninvoiced(w, null, customer, w.companyA(), "TRY").get("rebills")).isEmpty();
    // Kısmi faturalanan seferin geliri: kendi faturası (1100) + toplu faturadaki kalem (50).
    JsonNode profit =
        body(
            send(w.t(), null, get(SHIPMENT + "/shipments/" + partial + "/profit"))
                .andExpect(status().isOk()));
    assertThat(profit.get("revenueTl").decimalValue()).isEqualByComparingTo("1150");
    // Seferin yansıtma kalemi toplu faturadaysa fatura geçmişinde görünür (iptal buradan).
    JsonNode partialHistory =
        body(
            send(w.t(), null, get(SHIPMENT + "/shipments/" + partial + "/invoices"))
                .andExpect(status().isOk()));
    assertThat(partialHistory.findValuesAsText("id")).contains(issued.get("id").asText());

    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/invoices/" + issued.get("id").asText() + "/cancel"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    assertThat(statusOf(w, next)).isEqualTo("DELIVERED");
    assertThat(statusOf(w, partial)).isEqualTo("INVOICED");
    JsonNode reopened = uninvoiced(w, null, customer, w.companyA(), "TRY");
    assertThat(reopened.get("rebills")).hasSize(1);

    // Yalnız yansıtma kalemli toplu fatura kalıcı listede bulunur ve oradan iptal edilir.
    Map<String, Object> rebillOnly =
        bulk(
            w,
            customer,
            "TF-4",
            List.of(),
            List.of(reopened.get("rebills").get(0).get("shareId").asText()));
    rebillOnly.put("rebillTaxRateId", tax);
    String onlyRebill =
        body(sendJson(w.t(), null, post(BULK), rebillOnly).andExpect(status().isCreated()))
            .get("id")
            .asText();
    JsonNode listed =
        body(
            send(
                    w.t(),
                    null,
                    get(SHIPMENT + "/freight-invoices")
                        .param("kind", "BULK")
                        .param("accountId", customer.toString())
                        .param("companyId", w.companyA())
                        .param("from", TODAY.toString())
                        .param("to", TODAY.toString()))
                .andExpect(status().isOk()));
    assertThat(listed.get("content").findValuesAsText("number")).containsExactly("TF-4", "TF-3");
    JsonNode cancelledOnly =
        body(
            send(
                    w.t(),
                    null,
                    get(SHIPMENT + "/freight-invoices")
                        .param("kind", "BULK")
                        .param("status", "CANCELLED"))
                .andExpect(status().isOk()));
    assertThat(cancelledOnly.get("content").findValuesAsText("number")).containsExactly("TF-3");
    assertThat(
            body(send(w.t(), null, get(SHIPMENT + "/shipments/" + partial + "/invoices"))
                    .andExpect(status().isOk()))
                .findValuesAsText("id"))
        .contains(onlyRebill);
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/invoices/" + onlyRebill + "/cancel"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    assertThat(uninvoiced(w, null, customer, w.companyA(), "TRY").get("rebills")).hasSize(1);
  }

  @Test
  void ayniIstekEsZamanliIkiKezTekFatura() throws Exception {
    World w = world("bf4");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    String a = trip(w, customer, w.a1(), "34BF41");
    String b = trip(w, customer, w.a1(), "34BF42");
    deliver(w, a);
    deliver(w, b);
    Map<String, Object> request = bulk(w, customer, "TF-4", List.of(a, b), List.of());
    List<Integer> statuses =
        concurrently(
            () -> sendJson(w.t(), null, post(BULK), request).andReturn().getResponse().getStatus(),
            () -> sendJson(w.t(), null, post(BULK), request).andReturn().getResponse().getStatus());
    assertThat(statuses).containsOnly(201);
    assertThat(count(w, "select count(*) from %s.freight_invoice where number = 'TF-4'"))
        .isEqualTo(1);
    assertThat(
            count(
                w,
                "select count(*) from %s.account_transaction where account_id = ?"
                    + " and deleted = false",
                customer))
        .isEqualTo(1);
  }

  @Test
  void yetkiKapsamVeMaliMaske() throws Exception {
    World w = world("bf5");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    String a1Trip = trip(w, customer, w.a1(), "34BF51");
    String a2Trip = trip(w, customer, w.a2(), "34BF52");
    deliver(w, a1Trip);
    deliver(w, a2Trip);
    String ops = userWithRole(w, "ops", "OPERATIONS");
    String limited = limitedUser(w, "sube", "FINANCE", List.of(w.a2()));

    send(
            w.t(),
            ops,
            get(UNINVOICED)
                .param("accountId", customer.toString())
                .param("companyId", w.companyA())
                .param("currency", "TRY"))
        .andExpect(status().isForbidden());
    sendJson(w.t(), ops, post(BULK), bulk(w, customer, "Y-1", List.of(a2Trip), List.of()))
        .andExpect(status().isForbidden());

    assertThat(shipmentIds(uninvoiced(w, limited, customer, w.companyA(), "TRY")))
        .containsExactly(a2Trip);
    expect(
        sendJson(w.t(), limited, post(BULK), bulk(w, customer, "Y-1", List.of(a1Trip), List.of())),
        403,
        "BRANCH_OUT_OF_SCOPE");
    send(
            w.t(),
            limited,
            get(UNINVOICED)
                .param("accountId", customer.toString())
                .param("companyId", w.companyA())
                .param("currency", "try"))
        .andExpect(status().isBadRequest());

    // Mali görme izni olmayan faturacı: tutarlar boş, numara ve güzergâh kalır.
    sendJson(
            w.t(),
            null,
            post("/api/v1/identity/roles"),
            Map.of(
                "code",
                "FATURACI",
                "name",
                "FATURACI",
                "priority",
                5,
                "landingPath",
                "/dashboard",
                "permissions",
                List.of("SHIPMENT_VIEW", "SHIPMENT_INVOICE")))
        .andExpect(status().isCreated());
    String clerk = userWithRole(w, "fatura", "FATURACI");
    JsonNode masked = uninvoiced(w, clerk, customer, w.companyA(), "TRY");
    JsonNode row = shipmentRow(masked, a1Trip);
    assertThat(row.get("net").isNull()).isTrue();
    assertThat(row.get("total").isNull()).isTrue();
    assertThat(row.get("number").asText()).isNotBlank();
    JsonNode issued =
        body(
            sendJson(w.t(), clerk, post(BULK), bulk(w, customer, "Y-2", List.of(a1Trip), List.of()))
                .andExpect(status().isCreated()));
    assertThat(issued.get("total").isNull()).isTrue();
    assertThat(issued.get("number").asText()).isEqualTo("Y-2");

    // Kalıcı fatura listesi: maske, iş yeri kapsamı ve izin.
    JsonNode list =
        body(
            send(
                    w.t(),
                    clerk,
                    get(SHIPMENT + "/freight-invoices")
                        .param("kind", "BULK")
                        .param("accountId", customer.toString()))
                .andExpect(status().isOk()));
    assertThat(list.get("content").findValuesAsText("number")).containsExactly("Y-2");
    assertThat(list.get("content").get(0).get("total").isNull()).isTrue();
    JsonNode limitedList =
        body(
            send(w.t(), limited, get(SHIPMENT + "/freight-invoices").param("kind", "BULK"))
                .andExpect(status().isOk()));
    assertThat(limitedList.get("content").findValuesAsText("number")).doesNotContain("Y-2");
    send(w.t(), ops, get(SHIPMENT + "/freight-invoices").param("kind", "BULK"))
        .andExpect(status().isForbidden());
  }

  // --- yardımcılar

  private Map<String, Object> bulk(
      World w, UUID customer, String number, List<String> shipments, List<String> shares) {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer.toString());
    body.put("companyId", w.companyA());
    body.put("currency", "TRY");
    body.put("number", number);
    body.put("invoiceDate", TODAY.toString());
    body.put("dueDate", TODAY.plusDays(30).toString());
    body.put("shipmentIds", shipments);
    body.put("rebillShareIds", shares);
    return body;
  }

  private JsonNode uninvoiced(World w, String token, UUID customer, String company, String currency)
      throws Exception {
    return body(
        send(
                w.t(),
                token,
                get(UNINVOICED)
                    .param("accountId", customer.toString())
                    .param("companyId", company)
                    .param("currency", currency)
                    .param("from", TODAY.minusDays(10).toString())
                    .param("to", TODAY.plusDays(10).toString()))
            .andExpect(status().isOk()));
  }

  private static List<String> shipmentIds(JsonNode result) {
    return result.get("shipments").findValuesAsText("id");
  }

  private static JsonNode shipmentRow(JsonNode result, String id) {
    for (JsonNode row : result.get("shipments")) {
      if (id.equals(row.get("id").asText())) {
        return row;
      }
    }
    throw new AssertionError("Sefer yok: " + id);
  }

  private static List<String> missing(JsonNode page, String id) {
    for (JsonNode row : page.get("content")) {
      if (id.equals(row.get("id").asText())) {
        return row.get("missing").findValuesAsText("code");
      }
    }
    throw new AssertionError("Satır yok: " + id);
  }

  private String statusOf(World w, String trip) throws Exception {
    return body(send(w.t(), null, get(SHIPMENT + "/shipments/" + trip)).andExpect(status().isOk()))
        .get("status")
        .asText();
  }

  private ResultActions singleInvoice(World w, String trip) throws Exception {
    return sendJson(
        w.t(),
        null,
        post(SHIPMENT + "/shipments/" + trip + "/invoice"),
        Map.of("invoiceDate", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()));
  }

  private ResultActions addCost(World w, String trip, UUID account, String amount)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", "FUEL");
    body.put("accountId", account.toString());
    body.put("money", Map.of("amount", amount, "currency", "TRY"));
    body.put("date", TODAY.toString());
    body.put("rebill", "CUSTOMER");
    return sendJson(w.t(), null, post(SHIPMENT + "/shipments/" + trip + "/costs"), body);
  }

  private void deliver(World w, String trip) throws Exception {
    String base = SHIPMENT + "/shipments/" + trip;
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

  private String trip(World w, UUID customer, String branch, String plate) throws Exception {
    Instant start = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer.toString());
    body.put("branchId", branch);
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", start.toString());
    body.put("plannedDelivery", start.plus(2, ChronoUnit.DAYS).toString());
    body.put("manualNet", "1000");
    body.put("currency", "TRY");
    body.put("cargo", List.of(Map.of("description", "Kumaş", "weightKg", "500")));
    // Aynı gün/müşteri/güzergâhta başka iş yerindeki sefer bilinçli (P9-B5 uyarısı onaylı).
    body.put("confirmDuplicate", true);
    JsonNode shipment =
        body(
            sendJson(w.t(), null, post(SHIPMENT + "/shipments"), body)
                .andExpect(status().isCreated()));
    String leg = shipment.get("legs").get(0).get("id").asText();
    Map<String, Object> assign = new HashMap<>();
    assign.put("carrierAccountId", account(w, AccountType.CARRIER, null).toString());
    assign.put("carrierCost", Map.of("amount", "400", "currency", "TRY"));
    assign.put("carrierPlate", plate);
    sendJson(w.t(), null, post(SHIPMENT + "/legs/" + leg + "/assign"), assign)
        .andExpect(status().isOk());
    return shipment.get("id").asText();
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
