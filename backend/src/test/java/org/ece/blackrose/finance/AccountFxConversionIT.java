package org.ece.blackrose.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * P9-B7 (11.35, 11.5): cari döviz çevirme belgesi (iki bacak, ters kayıt, tekrar önleme) ve MUI
 * tahsilatının açık faturalara en eski vadeden otomatik eşleştirilmesi.
 */
class AccountFxConversionIT extends SettlementTestSupport {

  @Test
  void dovizBakiyesiKurlaTlyeCevrilirTersKaydaDonerCiftGonderimTekBelge() throws Exception {
    World w = world("fxc1");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    manual(w, customer, w.a1(), Direction.DEBIT, "1000", "USD");

    JsonNode created =
        body(
            convert(w, null, customer, conversion(w.a1(), "USD", "TRY", "1000", "34"), "K-1")
                .andExpect(status().isCreated()));
    String id = created.get("id").asText();
    assertThat(created.get("status").asText()).isEqualTo("POSTED");
    assertThat(created.get("to").get("amount").asText()).isEqualTo("34000.00");
    assertThat(created.get("to").get("currency").asText()).isEqualTo("TRY");
    assertThat(created.get("companyId").asText()).isEqualTo(w.companyA());
    assertThat(balance(w, customer, "USD")).isEqualByComparingTo("0");
    assertThat(balance(w, customer, "TRY")).isEqualByComparingTo("34000");
    // TRY bacağı kur 1, USD bacağı kur 34: TL karşılıkları birbirini kapatır.
    assertThat(
            row(
                w,
                "select exchange_rate, tl_amount, direction from %s.account_transaction"
                    + " where source_type = 'FX_CONVERSION_OUT' and source_id = ?::uuid",
                id))
        .containsEntry("direction", "CREDIT");
    assertThat(tlBalance(w, customer)).isEqualByComparingTo("30000");
    // Müşteri Alacakları: kapatan bacak eski dövizin alacağını düşer, yeni döviz alacak olur.
    assertThat(receivableNet(w, customer, "USD")).isEqualByComparingTo("0");
    assertThat(receivableNet(w, customer, "TRY")).isEqualByComparingTo("34000");

    // Aynı anahtarla tekrar: aynı belge, yeni satır yok.
    JsonNode replay =
        body(
            convert(w, null, customer, conversion(w.a1(), "USD", "TRY", "1000", "34"), "K-1")
                .andExpect(status().isCreated()));
    assertThat(replay.get("id").asText()).isEqualTo(id);
    assertThat(count(w, "select count(*) from %s.account_fx_conversion")).isEqualTo(1);
    assertThat(
            count(
                w,
                "select count(*) from %s.account_transaction where source_id = ?::uuid"
                    + " and source_type in ('FX_CONVERSION_OUT', 'FX_CONVERSION_IN')",
                id))
        .isEqualTo(2);

    send(w.t(), null, get(FINANCE + "/fx-conversions/" + id))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.from.currency").value("USD"));

    // Ters kayıt eski hâle döndürür; ikinci ters kayıt 409.
    reverseFx(w, null, id, TODAY, "Hatalı kur")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REVERSED"))
        .andExpect(jsonPath("$.reversedOn").value(TODAY.toString()));
    assertThat(balance(w, customer, "USD")).isEqualByComparingTo("1000");
    assertThat(balance(w, customer, "TRY")).isEqualByComparingTo("0");
    assertThat(receivableNet(w, customer, "USD")).isEqualByComparingTo("1000");
    assertThat(receivableNet(w, customer, "TRY")).isEqualByComparingTo("0");
    expect(reverseFx(w, null, id, TODAY, null), 409, "FX_CONVERSION_REVERSED");
    assertThat(audits(w, "ACCOUNT_DOCUMENT_CANCELLED", "ACCOUNT_FX_CONVERSION:" + id)).isEqualTo(1);
  }

  @Test
  void alacakBakiyesiVeBaskaDovizeKismiCevirme() throws Exception {
    World w = world("fxc2");
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    manual(w, supplier, w.a1(), Direction.CREDIT, "500", "EUR");

    Map<String, Object> cross = conversion(w.a1(), "EUR", "USD", "200", "1.1");
    cross.put("tlRate", "36");
    JsonNode created =
        body(convert(w, null, supplier, cross, null).andExpect(status().isCreated()));
    assertThat(created.get("to").get("amount").asText()).isEqualTo("220.00");
    assertThat(balance(w, supplier, "EUR")).isEqualByComparingTo("-300");
    assertThat(balance(w, supplier, "USD")).isEqualByComparingTo("-220");
    // EUR bacağı verilen TL kuruyla (36); USD bacağının TL karşılığı EUR'unkine eşit.
    BigDecimal outTl =
        (BigDecimal)
            row(
                    w,
                    "select tl_amount from %s.account_transaction"
                        + " where source_type = 'FX_CONVERSION_OUT' and source_id = ?::uuid",
                    created.get("id").asText())
                .get("tl_amount");
    BigDecimal inTl =
        (BigDecimal)
            row(
                    w,
                    "select tl_amount from %s.account_transaction"
                        + " where source_type = 'FX_CONVERSION_IN' and source_id = ?::uuid",
                    created.get("id").asText())
                .get("tl_amount");
    assertThat(outTl).isEqualByComparingTo("7200");
    assertThat(inTl).isEqualByComparingTo("7200");
  }

  @Test
  void dogrulamaVeIsKurallari() throws Exception {
    World w = world("fxc3");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    manual(w, customer, w.a1(), Direction.DEBIT, "100", "USD");

    expect(
        convert(w, null, customer, conversion(w.a1(), "USD", "USD", "10", "1"), null),
        422,
        "FX_CONVERSION_SAME_CURRENCY");
    // R-BE ORTA-3: iki haneye yuvarlanınca sıfır olan hedef tutar 422 (genel 409/500 değil).
    expect(
        convert(w, null, customer, conversion(w.a1(), "USD", "TRY", "0.01", "0.1"), null),
        422,
        "FX_CONVERSION_AMOUNT_TOO_SMALL");
    Map<String, Object> tiny = conversion(w.a1(), "USD", "EUR", "0.01", "0.1");
    tiny.put("tlRate", "34");
    expect(convert(w, null, customer, tiny, null), 422, "FX_CONVERSION_AMOUNT_TOO_SMALL");
    expect(
        convert(w, null, customer, conversion(w.a1(), "EUR", "TRY", "10", "36"), null),
        422,
        "FX_CONVERSION_NO_BALANCE");
    // Bakiye B şirketinde yok (şirket kırılımlı bakiye).
    expect(
        convert(w, null, customer, conversion(w.b1(), "USD", "TRY", "10", "34"), null),
        422,
        "FX_CONVERSION_NO_BALANCE");
    convert(w, null, customer, conversion(w.a1(), "USD", "TRY", "100.01", "34"), null)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("FX_CONVERSION_EXCEEDS_BALANCE"))
        .andExpect(jsonPath("$.details[0]").value("max=100"));
    Map<String, Object> noRate = conversion(w.a1(), "USD", "TRY", "10", "34");
    noRate.remove("rate");
    convert(w, null, customer, noRate, null).andExpect(status().isBadRequest());
    expect(
        convert(w, null, UUID.randomUUID(), conversion(w.a1(), "USD", "TRY", "10", "34"), null),
        404,
        "ACCOUNT_NOT_FOUND");
    expect(
        send(w.t(), null, get(FINANCE + "/fx-conversions/" + UUID.randomUUID())),
        404,
        "FX_CONVERSION_NOT_FOUND");
    expect(reverseFx(w, null, UUID.randomUUID(), TODAY, null), 404, "FX_CONVERSION_NOT_FOUND");

    String id = id(convert(w, null, customer, conversion(w.a1(), "USD", "TRY", "40", "34"), "K-3"));
    // Başka cari için aynı anahtar 422.
    UUID other = account(w, AccountType.CUSTOMER, null);
    expect(
        convert(w, null, other, conversion(w.a1(), "USD", "TRY", "40", "34"), "K-3"),
        422,
        "IDEMPOTENCY_KEY_REUSED");
    // İptal tarihi belge tarihinden önce olamaz.
    expect(
        reverseFx(w, null, id, TODAY.minusDays(1), null),
        422,
        "FX_CONVERSION_REVERSE_DATE_INVALID");
    assertThat(count(w, "select count(*) from %s.account_fx_conversion")).isEqualTo(1);
  }

  @Test
  void yetkiVeIsYeriKapsami() throws Exception {
    World w = world("fxc4");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    manual(w, customer, w.a1(), Direction.DEBIT, "100", "USD");
    manual(w, customer, w.a2(), Direction.DEBIT, "100", "USD");

    String accounting = userWithRole(w, "muhasebe", "ACCOUNTING");
    convert(w, accounting, customer, conversion(w.a1(), "USD", "TRY", "10", "34"), null)
        .andExpect(status().isForbidden());

    String limited = limitedUser(w, "sinirli", "FINANCE", List.of(w.a1()));
    expect(
        convert(w, limited, customer, conversion(w.a2(), "USD", "TRY", "10", "34"), null),
        403,
        "BRANCH_OUT_OF_SCOPE");
    String inA2 =
        id(convert(w, null, customer, conversion(w.a2(), "USD", "TRY", "10", "34"), "A2"));
    expect(
        send(w.t(), limited, get(FINANCE + "/fx-conversions/" + inA2)), 403, "BRANCH_OUT_OF_SCOPE");
    expect(reverseFx(w, limited, inA2, TODAY, null), 403, "BRANCH_OUT_OF_SCOPE");
    expect(
        convert(w, limited, customer, conversion(w.a1(), "USD", "TRY", "10", "34"), "A2"),
        403,
        "BRANCH_OUT_OF_SCOPE");
    String inA1 =
        id(convert(w, limited, customer, conversion(w.a1(), "USD", "TRY", "10", "34"), null));
    reverseFx(w, limited, inA1, TODAY, null).andExpect(status().isOk());
  }

  @Test
  void tahsilatEnEskiVadedenDagitilirIlkFaturaOdendi() throws Exception {
    World w = world("fxc5");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID newer = freightInvoice(w, customer, w.a1(), w.companyA(), "100", "TRY");
    UUID older = freightInvoice(w, customer, w.a1(), w.companyA(), "100", "TRY");
    update(w, "update %s.freight_invoice set due_date = ? where id = ?", TODAY.minusDays(5), newer);
    update(
        w, "update %s.freight_invoice set due_date = ? where id = ?", TODAY.minusDays(20), older);

    String collection =
        id(
            sendJson(
                w.t(),
                null,
                post(COLLECTIONS).param("autoAllocate", "true"),
                body("CASH", customer, w.a1(), w.fundA1(), "150")));
    assertThat(
            count(
                w,
                "select count(*) from %s.settlement_allocation where settlement_id = ?::uuid"
                    + " and freight_invoice_id = ? and amount = 100",
                collection,
                older))
        .isEqualTo(1);
    assertThat(
            count(
                w,
                "select count(*) from %s.settlement_allocation where settlement_id = ?::uuid"
                    + " and freight_invoice_id = ? and amount = 50",
                collection,
                newer))
        .isEqualTo(1);

    JsonNode invoices =
        body(
            send(
                    w.t(),
                    null,
                    get(FINANCE + "/accounts/" + customer + "/invoices")
                        .param("direction", "SALES"))
                .andExpect(status().isOk()));
    Map<String, Boolean> paid = new HashMap<>();
    invoices.forEach(row -> paid.put(row.get("id").asText(), row.get("paid").asBoolean()));
    assertThat(paid).containsEntry(older.toString(), true).containsEntry(newer.toString(), false);

    // Kalan 50'yi aşan tahsilat: kalan kadar eşleşir, fazlası eşleşmesiz kalır.
    String second =
        id(
            sendJson(
                w.t(),
                null,
                post(COLLECTIONS).param("autoAllocate", "true"),
                body("CASH", customer, w.a1(), w.fundA1(), "80")));
    assertThat(
            count(
                w,
                "select count(*) from %s.settlement_allocation where settlement_id = ?::uuid"
                    + " and freight_invoice_id = ? and amount = 50",
                second,
                newer))
        .isEqualTo(1);
    // Açık fatura kalmadı: eşleşmesiz tahsilat.
    String third =
        id(
            sendJson(
                w.t(),
                null,
                post(COLLECTIONS).param("autoAllocate", "true"),
                body("CASH", customer, w.a1(), w.fundA1(), "10")));
    assertThat(
            count(
                w,
                "select count(*) from %s.settlement_allocation where settlement_id = ?::uuid",
                third))
        .isZero();
    // Ters kayıtla tahsilat iptal edilince fatura yeniden açık.
    reverseSettlement(w, collection);
    JsonNode after =
        body(
            send(
                    w.t(),
                    null,
                    get(FINANCE + "/accounts/" + customer + "/invoices")
                        .param("direction", "SALES"))
                .andExpect(status().isOk()));
    after.forEach(
        row -> {
          if (row.get("id").asText().equals(older.toString())) {
            assertThat(row.get("paid").asBoolean()).isFalse();
          }
        });
  }

  /** Tevkifatlı cari belge: eşleşebilir tutar (net ödenecek) kapanınca "ödendi" olur. */
  @Test
  void tevkifatliBelgeNetOdenecekKapaninacaOdendi() throws Exception {
    World w = world("fxc7");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    // Brüt (KDV dahil) 120, tevkifat sonrası cariye yansıyan / ödenecek 100.
    UUID document =
        accountDocument(
            w,
            customer,
            w.a1(),
            w.companyA(),
            "RECEIVABLE",
            "SATIS_FATURASI",
            "120",
            true,
            "100",
            "100");
    sendJson(
            w.t(),
            null,
            post(COLLECTIONS),
            withAllocations(
                body("CASH", customer, w.a1(), w.fundA1(), "100"),
                List.of(allocation("ACCOUNT_DOCUMENT", document, "100"))))
        .andExpect(status().isCreated());
    JsonNode invoices =
        body(
            send(
                    w.t(),
                    null,
                    get(FINANCE + "/accounts/" + customer + "/invoices")
                        .param("direction", "SALES"))
                .andExpect(status().isOk()));
    assertThat(invoices).hasSize(1);
    assertThat(invoices.get(0).get("id").asText()).isEqualTo(document.toString());
    assertThat(invoices.get(0).get("paid").asBoolean()).isTrue();
  }

  @Test
  void elleVerilenEslestirmeKorunurCarisizOtomatikYok() throws Exception {
    World w = world("fxc6");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID first = freightInvoice(w, customer, w.a1(), w.companyA(), "100", "TRY");
    UUID second = freightInvoice(w, customer, w.a1(), w.companyA(), "100", "TRY");
    update(w, "update %s.freight_invoice set due_date = ? where id = ?", TODAY.minusDays(9), first);
    update(w, "update %s.freight_invoice set due_date = ? where id = ?", TODAY, second);

    String collection =
        id(
            sendJson(
                w.t(),
                null,
                post(COLLECTIONS).param("autoAllocate", "true"),
                withAllocations(
                    body("CASH", customer, w.a1(), w.fundA1(), "60"),
                    List.of(allocation("FREIGHT_INVOICE", second, "60")))));
    assertThat(
            count(
                w,
                "select count(*) from %s.settlement_allocation where settlement_id = ?::uuid"
                    + " and freight_invoice_id = ?",
                collection,
                second))
        .isEqualTo(1);
    assertThat(
            count(
                w,
                "select count(*) from %s.settlement_allocation where settlement_id = ?::uuid",
                collection))
        .isEqualTo(1);
    // Otomatik eşleştirme bayrağı olmadan eşleşme yazılmaz.
    String plain = id(collect(w, null, body("CASH", customer, w.a1(), w.fundA1(), "10"), null));
    assertThat(
            count(
                w,
                "select count(*) from %s.settlement_allocation where settlement_id = ?::uuid",
                plain))
        .isZero();
  }

  // --- yardımcılar

  private static Map<String, Object> conversion(
      String branch, String from, String to, String amount, String rate) {
    Map<String, Object> body = new HashMap<>();
    body.put("branchId", branch);
    body.put("date", TODAY.toString());
    body.put("fromCurrency", from);
    body.put("toCurrency", to);
    body.put("amount", amount);
    body.put("rate", rate);
    body.put("description", "Kur çevirme");
    return body;
  }

  private ResultActions convert(
      World w, String token, UUID account, Map<String, Object> body, String key) throws Exception {
    MockHttpServletRequestBuilder request =
        post(FINANCE + "/accounts/" + account + "/fx-conversions");
    if (key != null) {
      request.header("Idempotency-Key", key);
    }
    return sendJson(w.t(), token, request, body);
  }

  /** Müşteri Alacakları ucundaki cari × döviz satırının net alacağı (satır yoksa sıfır). */
  private BigDecimal receivableNet(World w, UUID account, String currency) throws Exception {
    for (JsonNode row :
        body(
            send(w.t(), null, get(FINANCE + "/customer-receivables")).andExpect(status().isOk()))) {
      if (row.get("accountId").asText().equals(account.toString())
          && row.get("currency").asText().equals(currency)) {
        return row.get("netAmount").decimalValue();
      }
    }
    return BigDecimal.ZERO;
  }

  private ResultActions reverseFx(World w, String token, Object id, LocalDate date, String reason)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("date", date.toString());
    if (reason != null) {
      body.put("reason", reason);
    }
    return sendJson(w.t(), token, post(FINANCE + "/fx-conversions/" + id + "/reverse"), body);
  }

  private void reverseSettlement(World w, String settlement) throws Exception {
    sendJson(
            w.t(),
            null,
            post(SETTLEMENTS + "/" + settlement + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
  }

  private BigDecimal balance(World w, UUID account, String currency) {
    return jdbc.queryForObject(
        ("select coalesce(sum(case when direction = 'DEBIT' then amount else -amount end), 0)"
                + " from \"%s\".account_transaction where account_id = ? and currency = ?"
                + " and deleted = false")
            .formatted(w.schema()),
        BigDecimal.class,
        account,
        currency);
  }

  private BigDecimal tlBalance(World w, UUID account) {
    return jdbc.queryForObject(
        ("select coalesce(sum(case when direction = 'DEBIT' then tl_amount else -tl_amount end),"
                + " 0) from \"%s\".account_transaction where account_id = ? and deleted = false")
            .formatted(w.schema()),
        BigDecimal.class,
        account);
  }
}
