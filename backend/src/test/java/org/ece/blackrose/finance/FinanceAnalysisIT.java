package org.ece.blackrose.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * P11-B7 finans raporları: R.51 tahsilat performansı/DSO, R.56 döviz pozisyonu özeti, R.58 gider
 * dağılımı, R.59 şirketler arası mutabakat, R.88 tutarlılık denetimi ve birleşik "Tüm masraflar".
 * Rakamlar defterden; maske, yetki (403), iş yeri kapsamı ve dışa aktarım.
 */
class FinanceAnalysisIT extends SettlementTestSupport {

  private static final String REPORTS = FINANCE + "/reports";

  // ------------------------------------------------------------------ R.51

  @Test
  void tahsilatPerformansiBilinenVeriyleDsoMaskeVeKapsam() throws Exception {
    World w = world("fan");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID i1 = invoice(w, customer, w.a1(), TODAY.minusDays(50), TODAY.minusDays(20), "1000");
    UUID i2 = invoice(w, customer, w.a1(), TODAY.minusDays(30), TODAY, "500");
    invoice(w, customer, w.a1(), TODAY.minusDays(10), TODAY.plusDays(20), "300");
    collectOn(w, customer, i1, "1000", TODAY.minusDays(10));
    collectOn(w, customer, i2, "500", TODAY.minusDays(5));

    JsonNode report = ok(w, null, collectionPerformance(TODAY.minusDays(59), TODAY));
    assertThat(report.get("days").asInt()).isEqualTo(60);
    JsonNode row = only(report.get("rows"), "accountId", customer.toString());
    assertThat(row.get("currency").asText()).isEqualTo("TRY");
    assertDecimal(row, "invoiced", "1800");
    assertDecimal(row, "collected", "1500");
    assertDecimal(row, "closingBalance", "300");
    assertDecimal(row, "avgCollectionDays", "35.0");
    assertDecimal(row, "avgTermDays", "30.0");
    assertDecimal(row, "avgDelayDays", "6.7");
    assertDecimal(row, "onTimePercent", "33.3");
    assertDecimal(row, "dso", "10.0");
    assertThat(row.get("lateCount").asLong()).isEqualTo(1);

    // Mali alan izni yoksa tutarlar sunucuda boş; gün ölçüleri kalır.
    String viewer = userWith(w, "fgoren", List.of("FINANCE_VIEW"));
    JsonNode masked =
        only(
            ok(w, viewer, collectionPerformance(TODAY.minusDays(59), TODAY)).get("rows"),
            "accountId",
            customer.toString());
    assertThat(masked.get("invoiced").isNull()).isTrue();
    assertThat(masked.get("closingBalance").isNull()).isTrue();
    assertDecimal(masked, "avgCollectionDays", "35.0");

    // FINANCE_VIEW yok: 403.
    String outsider = userWith(w, "fdisari", List.of("CRM_VIEW", "FINANCIAL_VIEW"));
    send(w.t(), outsider, collectionPerformance(TODAY.minusDays(59), TODAY))
        .andExpect(status().isForbidden());

    // LIMITED (yalnız A2): A1'deki hareketler görünmez.
    String limitedRole = role(w, "fsinirli", List.of("FINANCE_VIEW", "FINANCIAL_VIEW"));
    String limited = limitedUser(w, "fsinirli", limitedRole, List.of(w.a2()));
    assertThat(ok(w, limited, collectionPerformance(TODAY.minusDays(59), TODAY)).get("rows"))
        .isEmpty();

    // Dönem doğrulaması ve dışa aktarım.
    expect(
        send(w.t(), null, collectionPerformance(TODAY, TODAY.minusDays(1))), 400, "PERIOD_INVALID");
    expect(
        send(w.t(), null, collectionPerformance(TODAY.minusYears(6), TODAY)),
        400,
        "PERIOD_TOO_LONG");
    send(
            w.t(),
            null,
            get(REPORTS + "/analysis/export")
                .param("report", "COLLECTION_PERFORMANCE")
                .param("format", "xlsx")
                .param("from", TODAY.minusDays(59).toString())
                .param("to", TODAY.toString()))
        .andExpect(status().isOk())
        .andExpect(
            header()
                .string(
                    "Content-Type",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
    expect(
        send(
            w.t(),
            null,
            get(REPORTS + "/analysis/export")
                .param("report", "COLLECTION_PERFORMANCE")
                .param("format", "doc")),
        400,
        "EXPORT_FORMAT_INVALID");
  }

  // ------------------------------------------------------------------ R.88

  @Test
  void tutarlilikDenetimiTemizdeSifirBozukVeriyiSayar() throws Exception {
    World w = world("ftd");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    UUID i1 = invoice(w, customer, w.a1(), TODAY.minusDays(20), TODAY.minusDays(5), "400");
    UUID i2 = invoice(w, customer, w.a1(), TODAY.minusDays(15), TODAY, "250");
    String collection = collectOn(w, customer, i1, "400", TODAY.minusDays(2));
    UUID second =
        UUID.fromString(
            id(collect(w, null, body("CASH", customer, w.a1(), w.fundA1(), "20"), null)));
    reverse(w, null, second, TODAY, "Yanlış tahsilat").andExpect(status().isOk());
    payPlan(w, planOf(w, purchaseInvoice(w, supplier, w.a1(), "75")), w.fundA1(), "CASH");
    vehicleExpense(w, vehicle(w, "34 TD 01"), w.a1(), w.fundA1(), "90");
    assertThat(collection).isNotBlank();

    JsonNode clean = ok(w, null, get(REPORTS + "/consistency"));
    assertThat(clean.get("totalIssues").asLong()).isZero();
    assertThat(codes(clean))
        .contains(
            "ACCOUNT_SOURCE_MISSING",
            "ACCOUNT_REVERSAL_MISSING",
            "FUND_SOURCE_MISSING",
            "FUND_REVERSAL_MISSING",
            "PLAN_PAID_WITHOUT_PAYMENT",
            "PLAN_PAYMENT_MISMATCH",
            "COMPANY_BRANCH_MISMATCH",
            "LEDGER_SOURCE_COMPANY_MISMATCH");

    // Ham SQL ile bozulma: kaynağı hiç olmayan hareket, kaynağı silinen fatura, iptal edilip
    // ters kaydı yazılmamış fatura ve ödemesiz "ödendi" planı.
    UUID orphanSource = UUID.randomUUID();
    ledgerRow(w, customer, w.a1(), w.companyA(), "FREIGHT_INVOICE", orphanSource, "10", TODAY);
    update(w, "update %s.freight_invoice set deleted = true where id = ?", i1);
    UUID i3 = invoice(w, customer, w.a1(), TODAY.minusDays(3), TODAY.plusDays(30), "60");
    update(w, "update %s.freight_invoice set status = 'CANCELLED' where id = ?", i3);
    Map<String, Object> plan = new HashMap<>();
    plan.put("account_id", supplier);
    plan.put("branch_id", UUID.fromString(w.a1()));
    plan.put("company_id", w.companyAId());
    plan.put("amount", new BigDecimal("33"));
    plan.put("currency", "TRY");
    plan.put("due_date", TODAY);
    plan.put("status", "PAID");
    UUID paidPlan = insert(w, "payment_plan", plan);
    fundRow(w, w.fundA1(), w.companyA(), UUID.randomUUID());
    assertThat(i2).isNotNull();

    JsonNode broken = ok(w, null, get(REPORTS + "/consistency"));
    assertThat(rule(broken, "ACCOUNT_SOURCE_MISSING").get("count").asLong()).isEqualTo(2);
    assertThat(sampleSources(rule(broken, "ACCOUNT_SOURCE_MISSING")))
        .contains(orphanSource.toString(), i1.toString());
    assertThat(rule(broken, "ACCOUNT_REVERSAL_MISSING").get("count").asLong()).isEqualTo(1);
    assertThat(sampleSources(rule(broken, "ACCOUNT_REVERSAL_MISSING")))
        .containsExactly(i3.toString());
    assertThat(rule(broken, "FUND_SOURCE_MISSING").get("count").asLong()).isEqualTo(1);
    assertThat(rule(broken, "PLAN_PAID_WITHOUT_PAYMENT").get("count").asLong()).isEqualTo(1);
    assertThat(rule(broken, "PLAN_PAID_WITHOUT_PAYMENT").get("samples").get(0).get("id").asText())
        .isEqualTo(paidPlan.toString());
    assertThat(rule(broken, "COMPANY_BRANCH_MISMATCH").get("count").asLong()).isZero();
    assertThat(broken.get("totalIssues").asLong()).isEqualTo(5);

    // Salt okuma: denetim hiçbir şeyi düzeltmez.
    assertThat(ok(w, null, get(REPORTS + "/consistency")).get("totalIssues").asLong()).isEqualTo(5);

    // Yönetici izni (FINANCE_MANAGE) ve tüm iş yerleri gerekir.
    String viewer = userWith(w, "tgoren", List.of("FINANCE_VIEW", "FINANCIAL_VIEW"));
    send(w.t(), viewer, get(REPORTS + "/consistency")).andExpect(status().isForbidden());
    expect(
        send(
            w.t(),
            viewer,
            get(REPORTS + "/analysis/export")
                .param("report", "CONSISTENCY")
                .param("format", "csv")),
        403,
        "FORBIDDEN");
    String managerRole = role(w, "tsinirli", List.of("FINANCE_VIEW", "FINANCE_MANAGE"));
    String limited = limitedUser(w, "tsinirli", managerRole, List.of(w.a1()));
    expect(send(w.t(), limited, get(REPORTS + "/consistency")), 403, "BRANCH_SCOPE_ALL_REQUIRED");
    // Mali alan izni olmayan yönetici sayıları görür, örnek tutarlarını görmez.
    String manager = userWith(w, "tyonetici", List.of("FINANCE_VIEW", "FINANCE_MANAGE"));
    JsonNode maskedSample =
        rule(ok(w, manager, get(REPORTS + "/consistency")), "ACCOUNT_SOURCE_MISSING")
            .get("samples")
            .get(0);
    assertThat(maskedSample.get("amount").isNull()).isTrue();
    send(
            w.t(),
            null,
            get(REPORTS + "/analysis/export").param("report", "CONSISTENCY").param("format", "pdf"))
        .andExpect(status().isOk());
  }

  // ------------------------------------------------------------------ R.59

  @Test
  void sirketlerArasiMutabakatIkiSirketle() throws Exception {
    World w = world("fic");
    UUID groupA = groupAccount(w, w.companyA());
    UUID groupB = groupAccount(w, w.companyB());
    LocalDate day = TODAY.minusDays(1);
    // A'nın defterinde B'den 100 TL alacak, B'nin defterinde A'ya 100 TL borç: mutabık.
    ledgerRow(w, groupB, w.a1(), w.companyA(), "MANUAL", UUID.randomUUID(), "100", day);
    ledgerCredit(w, groupA, w.b1(), w.companyB(), "100", "TRY", day);
    // USD: yalnız A yazmış; fark 50.
    ledgerRowCurrency(w, groupB, w.a1(), w.companyA(), "50", "USD", day);

    JsonNode report = ok(w, null, get(REPORTS + "/intercompany").param("asOf", TODAY.toString()));
    JsonNode tl = only(report.get("rows"), "currency", "TRY");
    assertThat(List.of(tl.get("companyId").asText(), tl.get("counterpartyId").asText()))
        .containsExactlyInAnyOrder(w.companyA(), w.companyB());
    assertDecimal(tl, "difference", "0");
    assertThat(tl.get("reconciled").asBoolean()).isTrue();
    JsonNode usd = only(report.get("rows"), "currency", "USD");
    assertDecimal(usd, "difference", "50");
    assertThat(usd.get("reconciled").asBoolean()).isFalse();
    BigDecimal sum =
        usd.get("companyBalance").decimalValue().add(usd.get("counterpartyBalance").decimalValue());
    assertThat(sum).isEqualByComparingTo("50");

    // asOf hareketlerden önceyse satır yok.
    assertThat(
            ok(w, null, get(REPORTS + "/intercompany").param("asOf", day.minusDays(1).toString()))
                .get("rows"))
        .isEmpty();

    // Maske ve kapsam.
    String viewer = userWith(w, "igoren", List.of("FINANCE_VIEW"));
    JsonNode masked =
        only(ok(w, viewer, get(REPORTS + "/intercompany")).get("rows"), "currency", "USD");
    assertThat(masked.get("difference").isNull()).isTrue();
    assertThat(masked.get("reconciled").asBoolean()).isFalse();
    String limitedRole = role(w, "isinirli", List.of("FINANCE_VIEW"));
    String limited = limitedUser(w, "isinirli", limitedRole, List.of(w.a1()));
    expect(send(w.t(), limited, get(REPORTS + "/intercompany")), 403, "BRANCH_SCOPE_ALL_REQUIRED");
    send(
            w.t(),
            null,
            get(REPORTS + "/analysis/export")
                .param("report", "INTERCOMPANY")
                .param("format", "csv"))
        .andExpect(status().isOk());
  }

  // ------------------------------------------------------------------ R.58 + Tüm masraflar

  @Test
  void giderDagilimiVeTumMasraflar() throws Exception {
    World w = world("fgd");
    UUID item = UUID.fromString(expenseItem(w, "K" + System.nanoTime() % 100000));
    expenseRow(w, item, w.a1(), w.companyA(), TODAY.minusDays(3), "1000", "200");
    expenseRow(w, item, w.a1(), w.companyA(), TODAY.minusDays(40), "400", "80");
    UUID reversed = expenseRow(w, item, w.a1(), w.companyA(), TODAY.minusDays(2), "999", "0");
    update(
        w,
        "update %s.expense set status = 'REVERSED', reversed_on = ? where id = ?",
        TODAY,
        reversed);
    revenue(w, w.a1(), w.companyA(), TODAY.minusDays(5), "10000");

    LocalDate from = TODAY.minusDays(29);
    JsonNode report =
        ok(
            w,
            null,
            get(REPORTS + "/expense-distribution")
                .param("from", from.toString())
                .param("to", TODAY.toString()));
    assertThat(report.get("previousTo").asText()).isEqualTo(from.minusDays(1).toString());
    assertDecimal(report, "revenueTl", "10000");
    JsonNode row = only(report.get("rows"), "expenseItemId", item.toString());
    assertThat(row.get("companyId").asText()).isEqualTo(w.companyA());
    assertThat(row.get("branchId").asText()).isEqualTo(w.a1());
    assertDecimal(row, "netTl", "1000");
    assertDecimal(row, "vatTl", "200");
    assertDecimal(row, "totalTl", "1200");
    assertDecimal(row, "previousNetTl", "400");
    assertDecimal(row, "differenceTl", "600");
    assertDecimal(row, "revenueRatioPercent", "10.00");

    String viewer = userWith(w, "ggoren", List.of("FINANCE_VIEW"));
    JsonNode masked =
        ok(
            w,
            viewer,
            get(REPORTS + "/expense-distribution")
                .param("from", from.toString())
                .param("to", TODAY.toString()));
    assertThat(masked.get("revenueTl").isNull()).isTrue();
    assertThat(masked.get("rows").get(0).get("netTl").isNull()).isTrue();

    // Tüm masraflar: genel gider + sefer gideri + araç gideri + poliçe payı tek listede.
    UUID shipment = tripCost(w, w.a1(), TODAY.minusDays(4), "250", "50");
    String vehicle = vehicle(w, "34 GD 58");
    vehicleExpense(w, vehicle, w.a1(), w.fundA1(), "300");
    YearMonth month = YearMonth.from(TODAY);
    Map<String, Object> policy = new HashMap<>();
    policy.put("type", "TRAFFIC_INSURANCE");
    policy.put("insurerName", "Test Sigorta");
    policy.put("startDate", month.atDay(1).toString());
    policy.put("endDate", month.atDay(1).plusYears(1).minusDays(1).toString());
    policy.put("money", Map.of("amount", "3650", "currency", "TRY"));
    policy.put("paymentDate", TODAY.toString());
    policy.put("branchId", w.a1());
    policy.put("fundAccountId", w.fundA1());
    id(sendJson(w.t(), null, post("/api/v1/fleet/vehicles/" + vehicle + "/policies"), policy));

    JsonNode all =
        ok(
            w,
            null,
            get(REPORTS + "/all-expenses")
                .param("from", from.toString())
                .param("to", TODAY.toString()));
    Map<String, Integer> bySource = new HashMap<>();
    all.get("rows").forEach(r -> bySource.merge(r.get("source").asText(), 1, Integer::sum));
    assertThat(bySource)
        .containsEntry("EXPENSE", 1)
        .containsEntry("TRIP_COST", 1)
        .containsEntry("VEHICLE_EXPENSE", 1);
    assertThat(bySource.get("POLICY_SHARE")).isPositive();
    JsonNode trip = only(all.get("rows"), "source", "TRIP_COST");
    assertThat(trip.get("link").asText()).isEqualTo("/operations/shipments/" + shipment);
    assertDecimal(trip, "netTl", "250");
    assertDecimal(trip, "vatTl", "50");
    JsonNode repair = only(all.get("rows"), "source", "VEHICLE_EXPENSE");
    assertThat(repair.get("link").asText()).isEqualTo("/fleet/vehicles/" + vehicle);
    assertDecimal(repair, "totalTl", "300");
    JsonNode share = only(all.get("rows"), "source", "POLICY_SHARE");
    assertThat(share.get("reference").asText()).isEqualTo("34GD58");
    assertThat(share.get("netTl").decimalValue()).isPositive();
    JsonNode general = only(all.get("rows"), "source", "EXPENSE");
    assertThat(general.get("link").asText())
        .startsWith("/zto-finans/genel-masraflar/kalem/")
        .doesNotContain("null");
    assertThat(all.get("totalTl").decimalValue()).isPositive();

    JsonNode onlyTrips =
        ok(
            w,
            null,
            get(REPORTS + "/all-expenses")
                .param("from", from.toString())
                .param("to", TODAY.toString())
                .param("source", "TRIP_COST"));
    assertThat(onlyTrips.get("rows")).hasSize(1);
    send(
            w.t(),
            null,
            get(REPORTS + "/all-expenses").param("source", "NOPE").param("to", TODAY.toString()))
        .andExpect(status().isBadRequest());

    // LIMITED (A2): A1 kayıtları görünmez.
    String limitedRole = role(w, "gsinirli", List.of("FINANCE_VIEW", "FINANCIAL_VIEW"));
    String limited = limitedUser(w, "gsinirli", limitedRole, List.of(w.a2()));
    assertThat(
            ok(
                    w,
                    limited,
                    get(REPORTS + "/all-expenses")
                        .param("from", from.toString())
                        .param("to", TODAY.toString()))
                .get("rows"))
        .isEmpty();
    assertThat(
            ok(
                    w,
                    limited,
                    get(REPORTS + "/expense-distribution")
                        .param("from", from.toString())
                        .param("to", TODAY.toString()))
                .get("rows"))
        .isEmpty();

    for (String kind : List.of("EXPENSE_DISTRIBUTION", "ALL_EXPENSES")) {
      send(
              w.t(),
              null,
              get(REPORTS + "/analysis/export")
                  .param("report", kind)
                  .param("format", "xlsx")
                  .param("from", from.toString())
                  .param("to", TODAY.toString()))
          .andExpect(status().isOk());
    }
  }

  // ------------------------------------------------------------------ R.56

  @Test
  void dovizPozisyonuVeHizliBakiyeOzeti() throws Exception {
    World w = world("fdp");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    manual(w, customer, w.a1(), Direction.DEBIT, "100", "USD");
    manual(w, customer, w.a1(), Direction.DEBIT, "500", "TRY");
    collect(w, null, body("CASH", customer, w.a1(), w.fundA1(), "200"), null)
        .andExpect(status().isCreated());

    JsonNode report = ok(w, null, get(REPORTS + "/position-summary"));
    JsonNode usd = only(report.get("rows"), "currency", "USD");
    assertDecimal(usd, "receivable", "100");
    assertDecimal(usd, "net", "100");
    JsonNode tl = only(report.get("rows"), "currency", "TRY");
    assertDecimal(tl, "cash", "200");
    assertDecimal(tl, "receivable", "300");
    assertDecimal(tl, "rate", "1");
    assertDecimal(tl, "netTl", "500");

    String viewer = userWith(w, "dgoren", List.of("FINANCE_VIEW"));
    JsonNode masked =
        only(ok(w, viewer, get(REPORTS + "/position-summary")).get("rows"), "currency", "TRY");
    assertThat(masked.get("net").isNull()).isTrue();
    String outsider = userWith(w, "ddisari", List.of("CRM_VIEW"));
    send(w.t(), outsider, get(REPORTS + "/position-summary")).andExpect(status().isForbidden());
    send(
            w.t(),
            outsider,
            get(REPORTS + "/analysis/export").param("report", "POSITION").param("format", "csv"))
        .andExpect(status().isForbidden());
    String limitedRole = role(w, "dsinirli", List.of("FINANCE_VIEW", "FINANCIAL_VIEW"));
    String limited = limitedUser(w, "dsinirli", limitedRole, List.of(w.a2()));
    JsonNode scoped = ok(w, limited, get(REPORTS + "/position-summary"));
    for (JsonNode row : scoped.get("rows")) {
      assertThat(row.get("receivable").decimalValue()).isZero();
    }
    send(
            w.t(),
            null,
            get(REPORTS + "/analysis/export").param("report", "POSITION").param("format", "csv"))
        .andExpect(status().isOk());
  }

  // ------------------------------------------------------------------ D27-D

  @Test
  void bilancoKurFarkiVeHazineDisaAktarilirSirketKapsamiDisinaKapali() throws Exception {
    World w = world("fbx");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    manual(w, customer, w.a1(), Direction.DEBIT, "100", "USD");
    collect(w, null, body("CASH", customer, w.a1(), w.fundA1(), "50"), null)
        .andExpect(status().isCreated());

    for (String report : List.of("BALANCE_SHEET", "FX_DIFFERENCES", "TREASURY")) {
      for (String format : List.of("xlsx", "pdf", "csv")) {
        var response =
            send(
                    w.t(),
                    null,
                    get(REPORTS + "/analysis/export")
                        .param("report", report)
                        .param("format", format)
                        .param("asOf", TODAY.toString())
                        .param("from", TODAY.minusDays(30).toString())
                        .param("to", TODAY.toString()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse();
        assertThat(response.getContentAsByteArray()).as(report + " " + format).isNotEmpty();
        assertThat(response.getHeader("Content-Disposition")).contains("attachment");
      }
    }
    // Bilanço Excel'inde şirket ve iş yeri satırları var.
    byte[] xlsx =
        send(
                w.t(),
                null,
                get(REPORTS + "/analysis/export")
                    .param("report", "BALANCE_SHEET")
                    .param("format", "xlsx"))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    try (org.apache.poi.xssf.usermodel.XSSFWorkbook book =
        new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(xlsx))) {
      assertThat(book.getSheetAt(0).getPhysicalNumberOfRows()).isGreaterThanOrEqualTo(5);
      assertThat(book.getSheetAt(0).getRow(0).getCell(0).getStringCellValue()).contains("bilanço");
    }

    // Yetki: FINANCE_VIEW yok 403; mali izin yok tutarlar boş (satır sayısı aynı).
    String outsider = userWith(w, "bxdisari", List.of("CRM_VIEW"));
    for (String report : List.of("BALANCE_SHEET", "FX_DIFFERENCES", "TREASURY")) {
      send(
              w.t(),
              outsider,
              get(REPORTS + "/analysis/export").param("report", report).param("format", "csv"))
          .andExpect(status().isForbidden());
    }

    // Şirket kapsamı: LIMITED kullanıcı kapsam dışı şirketi isterse 403; rapor uçları da.
    String limitedRole = role(w, "bxsinirli", List.of("FINANCE_VIEW", "FINANCIAL_VIEW"));
    String limited = limitedUser(w, "bxsinirli", limitedRole, List.of(w.a2()));
    for (String report :
        List.of(
            "BALANCE_SHEET",
            "FX_DIFFERENCES",
            "TREASURY",
            "POSITION",
            "COLLECTION_PERFORMANCE",
            "EXPENSE_DISTRIBUTION",
            "ALL_EXPENSES")) {
      expect(
          send(
              w.t(),
              limited,
              get(REPORTS + "/analysis/export")
                  .param("report", report)
                  .param("format", "csv")
                  .param("companyId", w.companyB())),
          403,
          "COMPANY_OUT_OF_SCOPE");
    }
    expect(
        send(w.t(), limited, get(REPORTS + "/position-summary").param("companyId", w.companyB())),
        403,
        "COMPANY_OUT_OF_SCOPE");
    expect(
        send(w.t(), limited, get(REPORTS + "/all-expenses").param("companyId", w.companyB())),
        403,
        "COMPANY_OUT_OF_SCOPE");
    // Kendi şirketi serbest ve kapsam dışı iş yeri 403.
    send(
            w.t(),
            limited,
            get(REPORTS + "/analysis/export")
                .param("report", "BALANCE_SHEET")
                .param("format", "csv")
                .param("companyId", w.companyA()))
        .andExpect(status().isOk());
    send(
            w.t(),
            limited,
            get(REPORTS + "/analysis/export")
                .param("report", "TREASURY")
                .param("format", "csv")
                .param("branchIds", w.a1()))
        .andExpect(status().isForbidden());
    // ALL kullanıcıda şirket süzgeci: B şirketi bilançosunda A'nın cari bakiyesi yok.
    JsonNode other =
        ok(w, null, get(REPORTS + "/position-summary").param("companyId", w.companyB()));
    for (JsonNode row : other.get("rows")) {
      assertThat(row.get("receivable").decimalValue()).isZero();
    }
  }

  @Test
  void tutarlilikDenetimiDenetlenmeyenKaynakTurunuSayar() throws Exception {
    World w = world("fus");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    assertThat(
            rule(ok(w, null, get(REPORTS + "/consistency")), "UNAUDITED_SOURCE_TYPE")
                .get("count")
                .asLong())
        .isZero();
    ledgerRow(w, customer, w.a1(), w.companyA(), "MANUAL", UUID.randomUUID(), "10", TODAY);
    ledgerRow(w, customer, w.a1(), w.companyA(), "MANUAL", UUID.randomUUID(), "20", TODAY);
    JsonNode report = ok(w, null, get(REPORTS + "/consistency"));
    JsonNode rule = rule(report, "UNAUDITED_SOURCE_TYPE");
    assertThat(rule.get("count").asLong()).isEqualTo(2);
    assertThat(rule.get("samples")).hasSize(2);
    assertThat(rule.get("samples").get(0).get("sourceType").asText()).isEqualTo("MANUAL");
    // Bilgi kuralıdır: meşru hareketler (harcırah, açılış, MANUAL…) toplam soruna girmez.
    assertThat(report.get("totalIssues").asLong()).isZero();
  }

  // ------------------------------------------------------------------ yardımcılar

  private MockHttpServletRequestBuilder collectionPerformance(LocalDate from, LocalDate to) {
    return get(REPORTS + "/collection-performance")
        .param("from", from.toString())
        .param("to", to.toString());
  }

  private JsonNode ok(World w, String token, MockHttpServletRequestBuilder request)
      throws Exception {
    return body(send(w.t(), token, request).andExpect(status().isOk()));
  }

  private static JsonNode only(JsonNode rows, String field, String value) {
    List<JsonNode> matches = new ArrayList<>();
    rows.forEach(
        row -> {
          if (value.equals(row.get(field).asText())) {
            matches.add(row);
          }
        });
    assertThat(matches).as(field + "=" + value).hasSize(1);
    return matches.get(0);
  }

  private static void assertDecimal(JsonNode node, String field, String expected) {
    assertThat(node.get(field).isNull()).as(field).isFalse();
    assertThat(node.get(field).decimalValue()).as(field).isEqualByComparingTo(expected);
  }

  private static List<String> codes(JsonNode report) {
    List<String> codes = new ArrayList<>();
    report.get("rules").forEach(r -> codes.add(r.get("code").asText()));
    return codes;
  }

  private static JsonNode rule(JsonNode report, String code) {
    return only(report.get("rules"), "code", code);
  }

  private static List<String> sampleSources(JsonNode rule) {
    List<String> ids = new ArrayList<>();
    rule.get("samples").forEach(s -> ids.add(s.get("sourceId").asText()));
    return ids;
  }

  /** Yalnız verilen izinlerle rol açar; rol kodu döner. */
  private String role(World w, String name, List<String> permissions) throws Exception {
    String code = "R_" + name.toUpperCase(Locale.ROOT);
    sendJson(
            w.t(),
            null,
            post("/api/v1/identity/roles"),
            Map.of(
                "code",
                code,
                "name",
                "Rol " + name,
                "priority",
                5,
                "landingPath",
                "/operations",
                "permissions",
                permissions))
        .andExpect(status().isCreated());
    return code;
  }

  private String userWith(World w, String name, List<String> permissions) throws Exception {
    return userWithRole(w, name, role(w, name, permissions));
  }

  private UUID groupAccount(World w, String companyId) {
    return jdbc.queryForObject(
        "select id from \"%s\".account where represents_company_id = ?::uuid and deleted = false"
            .formatted(w.schema()),
        UUID.class,
        companyId);
  }

  /** Navlun faturası + cari borç satırı (deftere yazılmış haliyle). */
  private UUID invoice(
      World w, UUID customer, String branch, LocalDate date, LocalDate due, String total) {
    UUID shipment =
        insert(
            w,
            "shipment",
            Map.of(
                "number",
                "SEV-" + UUID.randomUUID().toString().substring(0, 8),
                "account_id",
                customer,
                "branch_id",
                UUID.fromString(branch)));
    Map<String, Object> values = new HashMap<>();
    values.put("number", "NF-" + UUID.randomUUID().toString().substring(0, 8));
    values.put("shipment_id", shipment);
    values.put("account_id", customer);
    values.put("branch_id", UUID.fromString(branch));
    values.put("company_id", w.companyAId());
    values.put("invoice_date", date);
    values.put("due_date", due);
    values.put("total_amount", new BigDecimal(total));
    values.put("net_amount", new BigDecimal(total));
    values.put("net_tl", new BigDecimal(total));
    values.put("vat_amount", BigDecimal.ZERO);
    values.put("withholding_amount", BigDecimal.ZERO);
    values.put("currency", "TRY");
    values.put("status", "ISSUED");
    UUID invoice = insert(w, "freight_invoice", values);
    ledgerRow(w, customer, branch, w.companyA(), "FREIGHT_INVOICE", invoice, total, date);
    return invoice;
  }

  /** Ciro: KDV'siz TL tutarı verilen navlun faturası (deftere yazılmaz; yalnız ciro tabanı). */
  private void revenue(World w, String branch, String company, LocalDate date, String netTl)
      throws Exception {
    UUID customer = UUID.fromString(id(sendAccount(w)));
    UUID shipment =
        insert(
            w,
            "shipment",
            Map.of(
                "number",
                "SEV-" + UUID.randomUUID().toString().substring(0, 8),
                "account_id",
                customer,
                "branch_id",
                UUID.fromString(branch)));
    Map<String, Object> values = new HashMap<>();
    values.put("number", "NF-" + UUID.randomUUID().toString().substring(0, 8));
    values.put("shipment_id", shipment);
    values.put("account_id", customer);
    values.put("branch_id", UUID.fromString(branch));
    values.put("company_id", UUID.fromString(company));
    values.put("invoice_date", date);
    values.put("due_date", date);
    values.put("net_tl", new BigDecimal(netTl));
    values.put("currency", "TRY");
    values.put("status", "ISSUED");
    insert(w, "freight_invoice", values);
  }

  private org.springframework.test.web.servlet.ResultActions sendAccount(World w) throws Exception {
    String code = "CR" + System.nanoTime() % 1_000_000;
    return sendJson(
        w.t(),
        null,
        post(FINANCE + "/accounts"),
        Map.of("code", code, "name", "Cari " + code, "type", "CUSTOMER"));
  }

  private void ledgerRow(
      World w,
      UUID account,
      String branch,
      String company,
      String sourceType,
      UUID sourceId,
      String amount,
      LocalDate date) {
    Map<String, Object> values = new HashMap<>();
    values.put("account_id", account);
    values.put("branch_id", UUID.fromString(branch));
    values.put("company_id", UUID.fromString(company));
    values.put("direction", "DEBIT");
    values.put("amount", new BigDecimal(amount));
    values.put("currency", "TRY");
    values.put("exchange_rate", BigDecimal.ONE);
    values.put("rate_date", date);
    values.put("tl_amount", new BigDecimal(amount));
    values.put("transaction_date", date);
    values.put("source_type", sourceType);
    values.put("source_id", sourceId);
    insert(w, "account_transaction", values);
  }

  private void ledgerRowCurrency(
      World w,
      UUID account,
      String branch,
      String company,
      String amount,
      String currency,
      LocalDate date) {
    Map<String, Object> values = new HashMap<>();
    values.put("account_id", account);
    values.put("branch_id", UUID.fromString(branch));
    values.put("company_id", UUID.fromString(company));
    values.put("direction", "DEBIT");
    values.put("amount", new BigDecimal(amount));
    values.put("currency", currency);
    values.put("exchange_rate", new BigDecimal("30"));
    values.put("rate_date", date);
    values.put("tl_amount", new BigDecimal(amount).multiply(new BigDecimal("30")));
    values.put("transaction_date", date);
    values.put("source_type", "MANUAL");
    values.put("source_id", UUID.randomUUID());
    insert(w, "account_transaction", values);
  }

  private void ledgerCredit(
      World w,
      UUID account,
      String branch,
      String company,
      String amount,
      String currency,
      LocalDate date) {
    Map<String, Object> values = new HashMap<>();
    values.put("account_id", account);
    values.put("branch_id", UUID.fromString(branch));
    values.put("company_id", UUID.fromString(company));
    values.put("direction", "CREDIT");
    values.put("amount", new BigDecimal(amount));
    values.put("currency", currency);
    values.put("exchange_rate", BigDecimal.ONE);
    values.put("rate_date", date);
    values.put("tl_amount", new BigDecimal(amount));
    values.put("transaction_date", date);
    values.put("source_type", "MANUAL");
    values.put("source_id", UUID.randomUUID());
    insert(w, "account_transaction", values);
  }

  /** Kaynağı (settlement) olmayan kasa hareketi. */
  private void fundRow(World w, String fund, String company, UUID sourceId) {
    Map<String, Object> values = new HashMap<>();
    values.put("fund_account_id", UUID.fromString(fund));
    values.put("company_id", UUID.fromString(company));
    values.put("direction", "IN");
    values.put("amount", new BigDecimal("5"));
    values.put("currency", "TRY");
    values.put("transaction_date", TODAY);
    values.put("source_type", "SETTLEMENT");
    values.put("source_id", sourceId);
    insert(w, "fund_transaction", values);
  }

  /** Tarihli, faturaya eşleşmiş nakit tahsilat; kayıt kimliği döner. */
  private String collectOn(World w, UUID customer, UUID invoice, String amount, LocalDate date)
      throws Exception {
    Map<String, Object> body =
        withAllocations(
            body("CASH", customer, w.a1(), w.fundA1(), amount),
            List.of(allocation("FREIGHT_INVOICE", invoice, amount)));
    body.put("date", date.toString());
    return id(collect(w, null, body, null));
  }

  private UUID expenseRow(
      World w, UUID item, String branch, String company, LocalDate date, String net, String vat)
      throws Exception {
    BigDecimal total = new BigDecimal(net).add(new BigDecimal(vat));
    Map<String, Object> values = new HashMap<>();
    values.put("company_id", UUID.fromString(company));
    values.put("branch_id", UUID.fromString(branch));
    values.put("expense_item_id", item);
    values.put("context_type", "GENERAL");
    values.put("payment_method", "ACCOUNT");
    values.put("supplier_account_id", account(w, AccountType.SUPPLIER, null));
    values.put("invoice_date", date);
    values.put("document_type", "FATURA");
    values.put("department", "ADMIN");
    values.put("currency", "TRY");
    values.put("exchange_rate", BigDecimal.ONE);
    values.put("rate_date", date);
    values.put("sub_total", new BigDecimal(net));
    values.put("net_amount", new BigDecimal(net));
    values.put("vat_amount", new BigDecimal(vat));
    values.put("total_amount", total);
    values.put("tl_amount", total);
    values.put("status", "POSTED");
    return insert(w, "expense", values);
  }

  /** Onaylı (POSTED) sefer gideri; sefer kimliği döner. */
  private UUID tripCost(World w, String branch, LocalDate date, String net, String vat)
      throws Exception {
    UUID customer = UUID.fromString(id(sendAccount(w)));
    UUID shipment =
        insert(
            w,
            "shipment",
            Map.of(
                "number",
                "SEV-" + UUID.randomUUID().toString().substring(0, 8),
                "account_id",
                customer,
                "branch_id",
                UUID.fromString(branch)));
    Map<String, Object> values = new HashMap<>();
    values.put("shipment_id", shipment);
    values.put("kind", "TOLL");
    values.put("amount", new BigDecimal(net));
    values.put("currency", "TRY");
    values.put("tl_amount", new BigDecimal(net));
    values.put("vat_amount", new BigDecimal(vat));
    values.put("exchange_rate", BigDecimal.ONE);
    values.put("status", "POSTED");
    values.put("posted_at", java.sql.Timestamp.from(java.time.Instant.now()));
    values.put("cost_date", date);
    values.put("description", "Otoyol");
    insert(w, "trip_cost", values);
    return shipment;
  }
}
