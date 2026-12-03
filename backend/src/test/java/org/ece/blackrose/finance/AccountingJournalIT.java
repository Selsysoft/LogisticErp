package org.ece.blackrose.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.junit.jupiter.api.Test;

/**
 * DA 13.1 + 13.10: hesap eşlemesi CRUD (FINANCE_MANAGE, şirket kapsamı, tekillik, denetim) ve nötr
 * yevmiye fişi — örnek dönemde her fiş borç = alacak, eşlemesi eksik türler raporu, diğer şirketin
 * belgeleri yok, dosyada "EŞLEME YOK".
 */
class AccountingJournalIT extends SettlementTestSupport {

  private static final String ACCOUNTING = FINANCE + "/accounting";
  private static final String MAPPINGS = ACCOUNTING + "/mappings";

  @Test
  void eslemeCrudTekillikKapsamVeYetki() throws Exception {
    World w = world("acm");
    String created =
        id(sendJson(w.t(), null, post(MAPPINGS), mapping(w.companyA(), "SALES_INVOICE", "600")));
    expect(
        sendJson(w.t(), null, post(MAPPINGS), mapping(w.companyA(), "SALES_INVOICE", "601")),
        409,
        "MAPPING_EXISTS");
    // Aynı tür diğer şirkette ayrı eşlenebilir.
    id(sendJson(w.t(), null, post(MAPPINGS), mapping(w.companyB(), "SALES_INVOICE", "600.02")));
    expect(
        sendJson(w.t(), null, post(MAPPINGS), mapping(w.companyA(), "sales", "600")),
        400,
        "VALIDATION_ERROR");

    Map<String, Object> change = new HashMap<>();
    change.put("sourceKind", "SALES_INVOICE");
    change.put("accountCode", "600.01");
    change.put("accountName", "Yurt içi satışlar");
    JsonNode updated =
        body(
            sendJson(w.t(), null, put(MAPPINGS + "/" + created), change)
                .andExpect(status().isOk()));
    assertThat(updated.get("accountCode").asText()).isEqualTo("600.01");
    JsonNode list =
        body(
            send(w.t(), null, get(MAPPINGS).param("companyId", w.companyA()))
                .andExpect(status().isOk()));
    assertThat(list).hasSize(1);
    assertThat(list.get(0).get("accountName").asText()).isEqualTo("Yurt içi satışlar");

    send(w.t(), null, delete(MAPPINGS + "/" + created)).andExpect(status().isNoContent());
    assertThat(body(send(w.t(), null, get(MAPPINGS).param("companyId", w.companyA())))).isEmpty();
    expect(send(w.t(), null, delete(MAPPINGS + "/" + created)), 404, "MAPPING_NOT_FOUND");
    assertThat(audits(w, "FINANCE_SETTINGS_UPDATED", "ACCOUNTING_MAPPING:" + created)).isEqualTo(3);

    String viewer = userWith(w, "acmgor", Set.of("FINANCE_VIEW"));
    send(w.t(), viewer, get(MAPPINGS).param("companyId", w.companyA()))
        .andExpect(status().isForbidden());
    send(
            w.t(),
            viewer,
            get(ACCOUNTING + "/journal/summary")
                .param("companyId", w.companyA())
                .param("from", TODAY.toString())
                .param("to", TODAY.toString()))
        .andExpect(status().isForbidden());

    roleWith(w, "R_ACMLIM", Set.of("FINANCE_VIEW", "FINANCE_MANAGE"));
    String limited = limitedUser(w, "acmlim", "R_ACMLIM", List.of(w.b1()));
    send(w.t(), limited, get(MAPPINGS).param("companyId", w.companyA()))
        .andExpect(status().isForbidden());
    send(w.t(), limited, get(MAPPINGS).param("companyId", w.companyB())).andExpect(status().isOk());
  }

  @Test
  void ornekDonemdeFislerDengeliEksikEslemeRaporlanirDigerSirketYok() throws Exception {
    World w = world("acj");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    String bank = bankFund(w, "BANKA-A1", w.a1(), "TRY");

    // Satış: net 1000, KDV 200, tevkifat 40 → müşteri 1160.
    UUID invoice = freightInvoice(w, customer, w.a1(), w.companyA(), "1160", "TRY");
    update(
        w,
        "update %s.freight_invoice set net_amount = 1000, vat_amount = 200,"
            + " withholding_amount = 40, net_tl = 1000, invoice_date = ? where id = ?",
        TODAY,
        invoice);
    // Diğer şirketin faturası fişe girmez.
    UUID other = freightInvoice(w, customer, w.b1(), w.companyB(), "999", "TRY");
    update(
        w,
        "update %s.freight_invoice set net_amount = 999, vat_amount = 0, withholding_amount = 0,"
            + " net_tl = 999, invoice_date = ? where id = ?",
        TODAY,
        other);
    purchaseInvoice(w, supplier, w.a1(), "500");
    String item = expenseItem(w, "KIRT");
    Map<String, Object> expense = new HashMap<>();
    expense.put("company_id", w.companyAId());
    expense.put("branch_id", UUID.fromString(w.a1()));
    expense.put("expense_item_id", UUID.fromString(item));
    expense.put("payment_method", "ACCOUNT");
    expense.put("supplier_account_id", supplier);
    expense.put("invoice_number", "KM-1");
    expense.put("invoice_date", TODAY);
    expense.put("document_type", "INVOICE");
    expense.put("department", "ADMIN");
    expense.put("currency", "TRY");
    expense.put("exchange_rate", BigDecimal.ONE);
    expense.put("rate_date", TODAY);
    expense.put("sub_total", new BigDecimal("100"));
    expense.put("net_amount", new BigDecimal("100"));
    expense.put("vat_amount", new BigDecimal("20"));
    expense.put("withholding_amount", BigDecimal.ZERO);
    expense.put("other_tax_amount", BigDecimal.ZERO);
    expense.put("discount_amount", BigDecimal.ZERO);
    expense.put("total_amount", new BigDecimal("120"));
    expense.put("tl_amount", new BigDecimal("120"));
    expense.put("status", "POSTED");
    insert(w, "expense", expense);
    collect(w, null, body("BANK", customer, w.a1(), bank, "300"), null)
        .andExpect(status().isCreated());
    pay(w, null, body("CASH", supplier, w.a1(), w.fundA1(), "200"), null)
        .andExpect(status().isCreated());

    for (String[] m :
        new String[][] {
          {"SALES_INVOICE", "600"}, {"CUSTOMER_ACCOUNT", "120"}, {"VAT_OUT", "391"}, {"BANK", "102"}
        }) {
      id(sendJson(w.t(), null, post(MAPPINGS), mapping(w.companyA(), m[0], m[1])));
    }

    JsonNode summary =
        body(
            send(
                    w.t(),
                    null,
                    get(ACCOUNTING + "/journal/summary")
                        .param("companyId", w.companyA())
                        .param("from", TODAY.toString())
                        .param("to", TODAY.toString()))
                .andExpect(status().isOk()));
    assertThat(summary.get("voucherCount").asInt()).isEqualTo(5);
    assertThat(summary.get("debitTotal").decimalValue()).isEqualByComparingTo("2280");
    assertThat(summary.get("creditTotal").decimalValue()).isEqualByComparingTo("2280");
    assertThat(summary.get("balanced").asBoolean()).isTrue();
    List<String> missing = new ArrayList<>();
    summary.get("missingKinds").forEach(k -> missing.add(k.asText()));
    assertThat(missing)
        .containsExactly("CASH", "EXPENSE_KIRT", "PURCHASE_INVOICE", "SUPPLIER_ACCOUNT", "VAT_IN");
    assertThat(summary.get("warnings")).isEmpty();

    var file =
        send(
                w.t(),
                null,
                get(ACCOUNTING + "/journal/export")
                    .param("companyId", w.companyA())
                    .param("from", TODAY.toString())
                    .param("to", TODAY.toString())
                    .param("format", "csv"))
            .andExpect(status().isOk())
            .andExpect(header().string("X-Missing-Mappings", containsString("EXPENSE_KIRT")))
            .andReturn()
            .getResponse();
    String csv = new String(file.getContentAsByteArray(), StandardCharsets.UTF_8);
    assertThat(csv).contains("YF-00001").contains("EŞLEME YOK").contains(";120;").contains(";391;");
    send(
            w.t(),
            null,
            get(ACCOUNTING + "/journal/export")
                .param("companyId", w.companyA())
                .param("from", TODAY.toString())
                .param("to", TODAY.toString()))
        .andExpect(status().isOk())
        .andExpect(header().string("Content-Type", containsString("spreadsheetml")));

    // Doğrulama: dönem ve biçim.
    expect(
        send(
            w.t(),
            null,
            get(ACCOUNTING + "/journal/summary")
                .param("companyId", w.companyA())
                .param("from", TODAY.toString())
                .param("to", TODAY.minusDays(1).toString())),
        400,
        "PERIOD_INVALID");
    expect(
        send(
            w.t(),
            null,
            get(ACCOUNTING + "/journal/summary")
                .param("companyId", w.companyA())
                .param("from", TODAY.minusDays(400).toString())
                .param("to", TODAY.toString())),
        400,
        "PERIOD_TOO_LONG");
    expect(
        send(
            w.t(),
            null,
            get(ACCOUNTING + "/journal/export")
                .param("companyId", w.companyA())
                .param("from", TODAY.toString())
                .param("to", TODAY.toString())
                .param("format", "pdf")),
        400,
        "EXPORT_FORMAT_INVALID");
    expect(
        send(
            w.t(),
            null,
            get(ACCOUNTING + "/journal/export")
                .param("companyId", w.companyA())
                .param("from", TODAY.toString())
                .param("to", TODAY.toString())
                .param("program", "LUCA")),
        400,
        "JOURNAL_PROGRAM_INVALID");
  }

  // --- yardımcılar

  private static Map<String, Object> mapping(String company, String kind, String code) {
    Map<String, Object> body = new HashMap<>();
    body.put("companyId", company);
    body.put("sourceKind", kind);
    body.put("accountCode", code);
    return body;
  }

  private String roleWith(World w, String code, Set<String> permissions) throws Exception {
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
    return code;
  }

  private String userWith(World w, String name, Set<String> permissions) throws Exception {
    return userWithRole(
        w, name, roleWith(w, "R_" + name.toUpperCase(java.util.Locale.ROOT), permissions));
  }
}
