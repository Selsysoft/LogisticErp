package org.ece.blackrose.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.junit.jupiter.api.Test;

/**
 * P6-B7: (1) üç ödeme yolu aynı uyarı kodlarını döner, (2) kasa/banka alt toplamları genel toplama
 * eşit, (3) 500+ satırlık ekstre tek dosyada tam, (4) dışa aktarım formül enjeksiyonuna karşı
 * kaçışlı, yetkisiz 403.
 */
class PaymentWarningExportIT extends SettlementTestSupport {

  private static final String INBOX = FINANCE + "/approvals";
  private static final String LEDGER_EXPORT = FINANCE + "/account-transactions/export";
  private static final String FUND_EXPORT = FINANCE + "/funds/transactions/export";
  private static final String TRIP_EXPORT = "/api/v1/shipment/shipments/export";

  // --- (1) üç ödeme yolu aynı uyarı

  @Test
  void ucOdemeYoluAyniUyariKodlariniDoner() throws Exception {
    World w = world("pwe");
    List<String> expected = List.of("COMPANY_ALLOCATION_EXCEEDED", "INVOICE_MISSING");

    // Yol 1: normal ödeme (uyarı onaylı; engel değil).
    UUID s1 = supplierWithDebt(w, "100");
    JsonNode normal =
        body(pay(w, null, body("CASH", s1, w.a1(), w.fundA1(), "150"), null).andExpect(created()));
    assertThat(codes(normal.get("warnings"))).containsExactlyElementsOf(expected);
    assertThat(normal.get("warnings").get(0).get("message").asText()).contains("aşıyor");
    assertThat(normal.get("warnings").get(1).get("message").asText()).contains("fatura");

    // Yol 2: ödeme planı ödemesi.
    UUID s2 = supplierWithDebt(w, "100");
    UUID plan = manualPlan(w, s2, w.a1(), "150");
    approve(w, plan);
    JsonNode planned =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(FINANCE + "/payment-plans/" + plan + "/pay"),
                    Map.of("method", "CASH", "fundAccountId", w.fundA1(), "date", TODAY.toString()))
                .andExpect(status().isOk()));
    assertThat(codes(planned.get("warnings"))).containsExactlyElementsOf(expected);

    // Yol 3: onay kutusundan ödeme.
    UUID s3 = supplierWithDebt(w, "100");
    UUID request = manualPlan(w, s3, w.a1(), "150");
    JsonNode inbox =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(INBOX + "/PAYMENT_REQUEST/" + request + "/pay"),
                    Map.of("fundAccountId", w.fundA1(), "date", TODAY.toString()))
                .andExpect(status().isOk()));
    assertThat(inbox.get("status").asText()).isEqualTo("COMPLETED");
    assertThat(codes(inbox.get("warnings"))).containsExactlyElementsOf(expected);

    // Borç yeterli ve faturalı: uyarı yok (boş liste).
    UUID s4 = account(w, AccountType.SUPPLIER, null);
    purchaseInvoice(w, s4, w.a1(), "200");
    JsonNode clean =
        body(pay(w, null, body("CASH", s4, w.a1(), w.fundA1(), "100"), null).andExpect(created()));
    assertThat(clean.get("warnings")).isEmpty();
  }

  // --- (2) alt toplamlar genel toplama eşit

  @Test
  void hesapBazliAltToplamlarGenelToplamaEsit() throws Exception {
    World w = world("pws");
    UUID supplier = supplierWithDebt(w, "1000");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    manual(w, customer, w.a1(), Direction.DEBIT, "500", "TRY");
    id(pay(w, null, body("CASH", supplier, w.a1(), w.fundA1(), "100"), null));
    id(pay(w, null, body("CASH", supplier, w.a2(), w.fundA2(), "250"), null));
    id(pay(w, null, body("CASH", supplier, w.a1(), w.fundA1(), "30"), null));
    id(collect(w, null, body("CASH", customer, w.a1(), w.fundA1(), "75"), null));
    id(collect(w, null, body("CASH", customer, w.a2(), w.fundA2(), "20"), null));

    String range = "from=" + TODAY.minusDays(1) + "&to=" + TODAY;
    JsonNode page =
        body(
            send(w.t(), null, get(FINANCE + "/funds/transactions?" + range + "&summary=true"))
                .andExpect(status().isOk()));
    JsonNode summary = page.get("summary");
    JsonNode accounts = summary.get("accounts");
    assertThat(accounts).hasSizeGreaterThanOrEqualTo(2);
    BigDecimal in = BigDecimal.ZERO;
    BigDecimal out = BigDecimal.ZERO;
    long count = 0;
    for (JsonNode account : accounts) {
      in = in.add(account.get("totalIn").decimalValue());
      out = out.add(account.get("totalOut").decimalValue());
      count += account.get("count").asLong();
      assertThat(account.get("net").decimalValue())
          .isEqualByComparingTo(
              account
                  .get("totalIn")
                  .decimalValue()
                  .subtract(account.get("totalOut").decimalValue()));
    }
    JsonNode general = summary.get("currencies").get(0);
    assertThat(in).isEqualByComparingTo(general.get("totalIn").decimalValue());
    assertThat(out).isEqualByComparingTo(general.get("totalOut").decimalValue());
    assertThat(count).isEqualTo(general.get("count").asLong());
    assertThat(in).isEqualByComparingTo("95");
    assertThat(out).isEqualByComparingTo("380");

    // Excel: Ara toplam satırlarının toplamı Genel toplam satırına eşit.
    byte[] xlsx = download(w, null, FUND_EXPORT + "?format=xlsx&" + range);
    List<List<String>> rows = sheet(xlsx);
    BigDecimal subIn = BigDecimal.ZERO;
    BigDecimal subOut = BigDecimal.ZERO;
    int subtotals = 0;
    List<String> grand = null;
    for (List<String> row : rows) {
      if (row.get(0).startsWith("Ara toplam")) {
        subtotals++;
        subIn = subIn.add(new BigDecimal(row.get(3)));
        subOut = subOut.add(new BigDecimal(row.get(4)));
      } else if (row.get(0).startsWith("Genel toplam")) {
        grand = row;
      }
    }
    assertThat(subtotals).isGreaterThanOrEqualTo(2);
    assertThat(grand).isNotNull();
    assertThat(subIn).isEqualByComparingTo(new BigDecimal(grand.get(3)));
    assertThat(subOut).isEqualByComparingTo(new BigDecimal(grand.get(4)));
    assertThat(new BigDecimal(grand.get(3))).isEqualByComparingTo("95");
    assertThat(new BigDecimal(grand.get(4))).isEqualByComparingTo("380");

    // PDF çıktısı da üretilir; CSV'de aynı toplam satırı vardır.
    byte[] pdf = download(w, null, FUND_EXPORT + "?format=pdf&" + range);
    assertThat(new String(pdf, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
    String csv =
        new String(download(w, null, FUND_EXPORT + "?format=csv&" + range), StandardCharsets.UTF_8);
    assertThat(csv).contains("Genel toplam");

    // Biçim geçersiz: 400. Eski JSON ucu (format yok) çalışmayı sürdürür.
    expect(
        send(w.t(), null, get(FUND_EXPORT + "?format=doc&" + range)), 400, "EXPORT_FORMAT_INVALID");
    JsonNode legacy =
        body(send(w.t(), null, get(FUND_EXPORT + "?" + range)).andExpect(status().isOk()));
    assertThat(legacy.isArray()).isTrue();
  }

  // --- (3) 500+ satırlık ekstre tek dosyada tam; (4) formül kaçışı

  @Test
  void ekstreBesYuzdenFazlaSatiriTekDosyadaVeFormulKacisli() throws Exception {
    World w = world("pwl");
    UUID account = account(w, AccountType.SUPPLIER, null);
    int total = 520;
    for (int i = 0; i < total - 1; i++) {
      manual(w, account, w.a1(), i % 2 == 0 ? Direction.CREDIT : Direction.DEBIT, "10", "TRY");
    }
    Map<String, Object> evil = new HashMap<>();
    evil.put("branchId", w.a1());
    evil.put("direction", "CREDIT");
    evil.put("money", Map.of("amount", "7", "currency", "TRY"));
    evil.put("date", TODAY.toString());
    evil.put("description", "=HYPERLINK(\"http://kotu.example\",\"tikla\")");
    sendJson(w.t(), null, post(FINANCE + "/accounts/" + account + "/transactions"), evil)
        .andExpect(created());

    byte[] xlsx = download(w, null, LEDGER_EXPORT + "?format=xlsx&accountId=" + account);
    List<List<String>> rows = sheet(xlsx);
    assertThat(rows).hasSize(total);
    List<String> hit =
        rows.stream().filter(row -> String.join("|", row).contains("HYPERLINK")).findFirst().get();
    assertThat(hit.get(10)).startsWith("'=HYPERLINK");
    try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
      for (Row row : workbook.getSheetAt(0)) {
        for (Cell cell : row) {
          assertThat(cell.getCellType()).isNotEqualTo(CellType.FORMULA);
        }
      }
    }

    String csv =
        new String(
            download(w, null, LEDGER_EXPORT + "?format=csv&accountId=" + account),
            StandardCharsets.UTF_8);
    assertThat(csv.split("\r\n")).hasSize(1 + total);
    assertThat(csv).contains("'=HYPERLINK").doesNotContain(";=HYPERLINK");

    // Sayfalı liste yalnız 500; dışa aktarım hepsi.
    JsonNode page =
        body(
            send(
                    w.t(),
                    null,
                    get(FINANCE + "/account-transactions")
                        .param("accountId", account.toString())
                        .param("size", "500"))
                .andExpect(status().isOk()));
    assertThat(page.get("content")).hasSize(500);
    assertThat(page.get("totalElements").asInt()).isEqualTo(total);
  }

  // --- sefer listesi, mali maske, yetki

  @Test
  void seferDisaAktarimiMaskeliYetkisizIse403() throws Exception {
    World w = world("pwt");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    trip(w, customer, "Isparta", "@SUM(1)");
    trip(w, customer, "Ankara", "İzmir");
    trip(w, customer, "Bursa", "Konya");

    String csv = new String(download(w, null, TRIP_EXPORT + "?format=csv"), StandardCharsets.UTF_8);
    assertThat(csv.split("\r\n")).hasSize(1 + 3);
    assertThat(csv).contains("'@SUM(1)").contains("1000,00");
    // Süzgeç: arama yalnız eşleşen seferi taşır.
    String filtered =
        new String(
            download(w, null, TRIP_EXPORT + "?format=csv&search=Ankara"), StandardCharsets.UTF_8);
    assertThat(filtered.split("\r\n")).hasSize(2);

    role("SEVK_MASKELI", List.of("SHIPMENT_VIEW", "BRANCH_VIEW"), w);
    String masked = userWithRole(w, "maskeli", "SEVK_MASKELI");
    String maskedCsv =
        new String(download(w, masked, TRIP_EXPORT + "?format=csv"), StandardCharsets.UTF_8);
    assertThat(maskedCsv.split("\r\n")).hasSize(1 + 3);
    assertThat(maskedCsv).doesNotContain("1000.00");

    // Yetkisiz (depo): üç dışa aktarım da 403.
    String warehouse = userWithRole(w, "depo", "WAREHOUSE");
    send(w.t(), warehouse, get(TRIP_EXPORT + "?format=csv")).andExpect(status().isForbidden());
    send(w.t(), warehouse, get(LEDGER_EXPORT + "?format=csv&accountId=" + customer))
        .andExpect(status().isForbidden());
    send(w.t(), warehouse, get(FUND_EXPORT + "?format=csv&from=" + TODAY + "&to=" + TODAY))
        .andExpect(status().isForbidden());
  }

  // --- yardımcılar

  private static org.springframework.test.web.servlet.ResultMatcher created() {
    return status().isCreated();
  }

  private static List<String> codes(JsonNode warnings) {
    List<String> codes = new ArrayList<>();
    warnings.forEach(warning -> codes.add(warning.get("code").asText()));
    return codes;
  }

  /** Faturasız {@code amount} borç (CREDIT) taşıyan tedarikçi, ödemenin şirketinde (A). */
  private UUID supplierWithDebt(World w, String amount) throws Exception {
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    manual(w, supplier, w.a1(), Direction.CREDIT, amount, "TRY");
    return supplier;
  }

  private void approve(World w, UUID plan) throws Exception {
    send(
            w.t(),
            null,
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                    FINANCE + "/settings")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{\"allowSelfApproval\":true}"))
        .andExpect(status().isOk());
    send(w.t(), null, post(FINANCE + "/payment-plans/" + plan + "/submit"))
        .andExpect(status().isOk());
    sendJson(w.t(), null, post(FINANCE + "/payment-plans/" + plan + "/approve"), Map.of())
        .andExpect(status().isOk());
  }

  private byte[] download(World w, String token, String url) throws Exception {
    return send(w.t(), token, get(url))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsByteArray();
  }

  /** İlk sayfanın başlık satırından sonraki satırları metin hücreleri olarak döner. */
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

  private void trip(World w, UUID customer, String origin, String destination) throws Exception {
    Instant start = Instant.now().plus(1, ChronoUnit.DAYS);
    Map<String, Object> trip = new HashMap<>();
    trip.put("accountId", customer.toString());
    trip.put("branchId", w.a1());
    trip.put("origin", origin);
    trip.put("destination", destination);
    trip.put("plannedPickup", start.toString());
    trip.put("plannedDelivery", start.plus(2, ChronoUnit.DAYS).toString());
    trip.put("manualNet", "1000");
    trip.put("currency", "TRY");
    trip.put("cargo", List.of(Map.of("description", "Kumaş", "weightKg", "500")));
    sendJson(w.t(), null, post("/api/v1/shipment/shipments"), trip).andExpect(created());
  }

  private void role(String code, List<String> permissions, World w) throws Exception {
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
                permissions))
        .andExpect(created());
  }
}
