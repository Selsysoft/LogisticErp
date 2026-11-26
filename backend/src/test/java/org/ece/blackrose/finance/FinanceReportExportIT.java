package org.ece.blackrose.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.junit.jupiter.api.Test;

/**
 * P8-B8 · R.50 yaşlandırma ve ödeme takvimi (nakit akışı), R.53 cari ekstre listesi, R.54 günlük
 * ödeme/tahsilat raporlarının dışa aktarımı: bilinen veri → beklenen toplam, süzgeçli tüm satırlar,
 * formül kaçışı, izinler (FINANCE_VIEW) ve personel carisi (FINANCE_EMPLOYEE_VIEW).
 */
class FinanceReportExportIT extends SettlementTestSupport {

  private static final String REPORTS = FINANCE + "/reports";

  // --- R.50 yaşlandırma

  @Test
  void yaslandirmaDisaAktarimiGenelToplamVeFormulKacisi() throws Exception {
    World w = world("fre1");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID second = account(w, AccountType.CUSTOMER, null);
    document(w, customer, w.a1(), "RECEIVABLE", "1000", TODAY.minusDays(10), TODAY.plusDays(20));
    document(w, customer, w.a1(), "RECEIVABLE", "500", TODAY.minusDays(100), TODAY.minusDays(45));
    document(w, second, w.a1(), "RECEIVABLE", "250", TODAY.minusDays(40), TODAY.minusDays(10));
    update(w, "update %s.account set name = ? where id = ?", "=CMD()", second);

    String query = "type=RECEIVABLE&asOf=" + TODAY + "&basis=DUE";
    List<List<String>> rows =
        sheet(download(w, null, REPORTS + "/aging/export?format=xlsx&" + query));
    List<String> grand = grand(rows);
    // Başlık: ... Vadesi gelmemiş | 0-30 | 31-60 | 61-90 | 90+ | Toplam | TL karşılığı
    assertThat(rows).hasSize(3); // iki cari + TRY genel toplamı
    int total = column(w, REPORTS + "/aging/export?format=csv&" + query, "Toplam");
    assertThat(new BigDecimal(grand.get(total))).isEqualByComparingTo("1750");
    List<String> first = rowOf(rows, "C");
    assertThat(first).isNotNull();

    String csv =
        new String(
            download(w, null, REPORTS + "/aging/export?format=csv&" + query),
            StandardCharsets.UTF_8);
    assertThat(csv.split("\r\n")).hasSize(4);
    assertThat(csv).contains("'=CMD()").contains("1750,00");

    // Süzgeç: tek cari → tek satır + toplam; dışa aktarım ekran uç ucuyla aynı satırlar.
    String one = query + "&accountId=" + customer;
    assertThat(sheet(download(w, null, REPORTS + "/aging/export?format=xlsx&" + one))).hasSize(2);
    JsonNode screen =
        body(send(w.t(), null, get(REPORTS + "/aging?" + one)).andExpect(status().isOk()));
    assertThat(screen).hasSize(1);
    byte[] pdf = download(w, null, REPORTS + "/aging/export?format=pdf&" + query);
    assertThat(new String(pdf, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
  }

  // --- R.50 ödeme takvimi

  @Test
  void odemeTakvimiDisaAktarimiHaftaSatirlari() throws Exception {
    World w = world("fre2");
    UUID overdue = account(w, AccountType.CUSTOMER, null);
    document(w, overdue, w.a1(), "RECEIVABLE", "400", TODAY.minusDays(20), TODAY.minusDays(3));
    UUID later = account(w, AccountType.CUSTOMER, null);
    document(w, later, w.a1(), "RECEIVABLE", "300", TODAY.minusDays(5), TODAY.plusDays(10));
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    document(w, supplier, w.a1(), "PAYABLE", "250", TODAY.minusDays(2), TODAY.plusDays(2));

    List<List<String>> rows =
        sheet(download(w, null, REPORTS + "/cash-flow/export?format=xlsx&weeks=4"));
    // 4 hafta + genel toplam
    assertThat(rows).hasSize(5);
    List<String> grand = grand(rows);
    // Hafta | Başlangıç | Bitiş | Alacak vadesi | Alınan çek | Verilen çek | Senet | Borç vadesi |
    // Net
    assertThat(new BigDecimal(grand.get(3))).isEqualByComparingTo("700");
    assertThat(new BigDecimal(grand.get(7))).isEqualByComparingTo("250");
    assertThat(new BigDecimal(grand.get(8))).isEqualByComparingTo("700");
    expect(
        send(w.t(), null, get(REPORTS + "/cash-flow/export?format=csv&weeks=0")),
        400,
        "WEEKS_INVALID");
  }

  // --- R.53 cari ekstre listesi

  @Test
  void cariListesiDisaAktarimiToplamVePersonelIzni() throws Exception {
    World w = world("fre3");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    tx(w, customer, w.a1(), "DEBIT", "1000", TODAY.minusDays(10));
    tx(w, customer, w.b1(), "CREDIT", "300", TODAY.minusDays(10));
    UUID employee = account(w, AccountType.EMPLOYEE, null);
    tx(w, employee, w.a1(), "DEBIT", "50", TODAY.minusDays(10));

    String sales = REPORTS + "/ledger-accounts/export?reportType=SALES&format=xlsx";
    List<List<String>> rows = sheet(download(w, null, sales));
    // Cari × şirket satırları şirketler arası netleşmez: iki satır + genel toplam.
    assertThat(rows).hasSize(3);
    List<String> grand = grand(rows);
    // Kod | Cari | Grup | Şirket | PB | Açılış | Borç | Ödeme | Alacak | Ceza | Tahsilat | Kapanış
    assertThat(new BigDecimal(grand.get(5 + 6))).isEqualByComparingTo("700");

    String personnel = REPORTS + "/ledger-accounts/export?reportType=PERSONNEL&format=xlsx";
    assertThat(sheet(download(w, null, personnel))).hasSize(2);
    String plain = role(w, List.of("FINANCE_VIEW", "BRANCH_VIEW"), null);
    expect(send(w.t(), plain, get(personnel)), 404, "REPORT_TYPE_NOT_FOUND");
    send(w.t(), plain, get(sales)).andExpect(status().isOk());
    expect(
        send(w.t(), null, get(REPORTS + "/ledger-accounts/export?reportType=YOK&format=csv")),
        404,
        "REPORT_TYPE_NOT_FOUND");
    String csv =
        new String(download(w, null, sales.replace("xlsx", "csv")), StandardCharsets.UTF_8);
    assertThat(csv.split("\r\n")).hasSize(4);
  }

  // --- R.54 günlük ödeme / tahsilat

  @Test
  void gunlukRaporDisaAktarimiTumSatirlarVeToplam() throws Exception {
    World w = world("fre4");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    collect(w, null, dated(body("CASH", customer, w.a1(), w.fundA1(), "10")), null)
        .andExpect(status().isCreated());
    collect(w, null, dated(body("CASH", customer, w.a2(), w.fundA2(), "20")), null)
        .andExpect(status().isCreated());
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    manual(w, supplier, w.a1(), "CREDIT", "100");
    pay(w, null, dated(body("CASH", supplier, w.a1(), w.fundA1(), "40")), null)
        .andExpect(status().isCreated());

    String url = REPORTS + "/daily/export?type=COLLECTION&date=" + TODAY + "&format=xlsx";
    List<List<String>> rows = sheet(download(w, null, url));
    assertThat(rows).hasSize(3);
    List<String> grand = grand(rows);
    // Tarih | Cari | İş yeri | Yöntem | Hesap | Belge no | Tutar | PB ...
    assertThat(new BigDecimal(grand.get(6))).isEqualByComparingTo("30");
    List<List<String>> payments = sheet(download(w, null, url.replace("COLLECTION", "PAYMENT")));
    assertThat(payments).hasSize(2);
    assertThat(new BigDecimal(grand(payments).get(6))).isEqualByComparingTo("40");
    // İş yeri süzgeci ekranla aynı.
    assertThat(sheet(download(w, null, url + "&branchIds=" + w.a2()))).hasSize(2);
    String csv = new String(download(w, null, url.replace("xlsx", "csv")), StandardCharsets.UTF_8);
    assertThat(csv.split("\r\n")).hasSize(4);
    assertThat(csv).contains("30,00");
    expect(
        send(
            w.t(),
            null,
            get(REPORTS + "/daily/export?type=COLLECTION&date=" + TODAY + "&format=doc")),
        400,
        "EXPORT_FORMAT_INVALID");
  }

  // --- izinler

  @Test
  void disaAktarimUclariFinanceViewIster() throws Exception {
    World w = world("fre5");
    String denied = role(w, List.of("SHIPMENT_VIEW"), null);
    for (String url :
        List.of(
            "/aging/export?type=RECEIVABLE&asOf=" + TODAY + "&format=csv",
            "/cash-flow/export?format=csv",
            "/ledger-accounts/export?reportType=SALES&format=csv",
            "/daily/export?type=COLLECTION&date=" + TODAY + "&format=csv")) {
      send(w.t(), denied, get(REPORTS + url)).andExpect(status().isForbidden());
    }
    String driver = userWithRole(w, "drv", "DRIVER");
    send(w.t(), driver, get(REPORTS + "/cash-flow/export?format=csv"))
        .andExpect(status().isForbidden());
    String viewer = role(w, List.of("FINANCE_VIEW", "BRANCH_VIEW"), null);
    send(w.t(), viewer, get(REPORTS + "/cash-flow/export?format=csv")).andExpect(status().isOk());
  }

  // --- yardımcılar

  private static Map<String, Object> dated(Map<String, Object> body) {
    body.put("date", TODAY.toString());
    return body;
  }

  private void manual(World w, UUID account, String branch, String direction, String amount)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("branchId", branch);
    body.put("direction", direction);
    body.put("money", Map.of("amount", amount, "currency", "TRY"));
    body.put("date", TODAY.minusDays(1).toString());
    sendJson(w.t(), null, post(FINANCE + "/accounts/" + account + "/transactions"), body)
        .andExpect(status().isCreated());
  }

  private String companyOf(World w, String branch) {
    return w.b1().equals(branch) ? w.companyB() : w.companyA();
  }

  private void tx(
      World w, UUID account, String branch, String direction, String amount, LocalDate date) {
    Map<String, Object> values = new HashMap<>();
    values.put("account_id", account);
    values.put("branch_id", UUID.fromString(branch));
    values.put("company_id", UUID.fromString(companyOf(w, branch)));
    values.put("direction", direction);
    values.put("amount", new BigDecimal(amount));
    values.put("currency", "TRY");
    values.put("exchange_rate", BigDecimal.ONE);
    values.put("rate_date", date);
    values.put("tl_amount", new BigDecimal(amount));
    values.put("transaction_date", date);
    values.put("source_type", "MANUAL");
    values.put("source_id", UUID.randomUUID());
    insert(w, "account_transaction", values);
  }

  /** Vadeli cari belgesi ve deftere yansıyan hareketi. */
  private void document(
      World w,
      UUID account,
      String branch,
      String side,
      String amount,
      LocalDate date,
      LocalDate due) {
    UUID doc = accountDocument(w, account, branch, companyOf(w, branch), side, "DIGER", amount);
    update(
        w,
        "update %s.account_document set document_date = ?, due_date = ? where id = ?",
        date,
        due,
        doc);
    Map<String, Object> values = new HashMap<>();
    values.put("account_id", account);
    values.put("branch_id", UUID.fromString(branch));
    values.put("company_id", UUID.fromString(companyOf(w, branch)));
    values.put("direction", "RECEIVABLE".equals(side) ? "DEBIT" : "CREDIT");
    values.put("amount", new BigDecimal(amount));
    values.put("currency", "TRY");
    values.put("exchange_rate", BigDecimal.ONE);
    values.put("rate_date", date);
    values.put("tl_amount", new BigDecimal(amount));
    values.put("transaction_date", date);
    values.put("source_type", "ACCOUNT_DOCUMENT");
    values.put("source_id", doc);
    insert(w, "account_transaction", values);
  }

  private byte[] download(World w, String token, String url) throws Exception {
    return send(w.t(), token, get(url))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsByteArray();
  }

  /** "Genel toplam" ile başlayan ilk satır. */
  private static List<String> grand(List<List<String>> rows) {
    return rows.stream()
        .filter(row -> row.get(0).startsWith("Genel toplam"))
        .findFirst()
        .orElseThrow(() -> new AssertionError("Genel toplam satırı yok"));
  }

  private static List<String> rowOf(List<List<String>> rows, String prefix) {
    return rows.stream().filter(row -> row.get(0).startsWith(prefix)).findFirst().orElse(null);
  }

  /** CSV başlık satırında kolonun sırası. */
  private int column(World w, String url, String header) throws Exception {
    String csv = new String(download(w, null, url), StandardCharsets.UTF_8).replace("﻿", "");
    List<String> headers = List.of(csv.split("\r\n")[0].split(";"));
    assertThat(headers).contains(header);
    return headers.indexOf(header);
  }

  /** Başlık satırından sonraki satırlar metin hücreleri olarak. */
  private static List<List<String>> sheet(byte[] xlsx) throws Exception {
    try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
      Sheet sheet = workbook.getSheetAt(0);
      List<List<String>> rows = new ArrayList<>();
      for (int i = 4; i <= sheet.getLastRowNum(); i++) {
        Row row = sheet.getRow(i);
        if (row == null) {
          continue;
        }
        List<String> cells = new ArrayList<>();
        for (int c = 0; c < row.getLastCellNum(); c++) {
          Cell cell = row.getCell(c);
          if (cell == null) {
            cells.add("");
          } else if (cell.getCellType() == CellType.NUMERIC) {
            cells.add(BigDecimal.valueOf(cell.getNumericCellValue()).toPlainString());
          } else {
            cells.add(cell.getStringCellValue());
          }
        }
        rows.add(cells);
      }
      return rows;
    }
  }

  private String role(World w, List<String> permissions, String branch) throws Exception {
    String code = "R" + System.nanoTime();
    String roleId =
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
                    "/finance",
                    "permissions",
                    permissions)));
    String email = code.toLowerCase() + "@" + w.t() + ".test";
    sendJson(
            w.t(),
            null,
            post("/api/v1/identity/users"),
            Map.of("email", email, "fullName", "Rapor", "roleIds", List.of(roleId)))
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
}
