package org.ece.blackrose.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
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
 * P11-B4: liste ve rapor dışa aktarım sözleşmesi. Aynı süzgeçte liste ve xlsx satır sayısı eşit,
 * PDF başlığında şirket ünvanı ve süzgeç özeti var, mali izin yoksa mali sütun ve alt toplam
 * dosyada yok, iş yeri kapsamı dosyaya da uygulanır, yetkisiz çağrı 403.
 */
class ExportContractIT extends SettlementTestSupport {

  private static final String FLEET = "/api/v1/fleet";
  private static final String SHIPMENT = "/api/v1/shipment";

  @Test
  void aracListesiVeXlsxAyniSuzgecteEsitPdfBasligiLogoluSirketliDir() throws Exception {
    World w = world("exv");
    for (String plate : List.of("34EXP01", "34EXP02", "06ABC03")) {
      sendJson(
              w.t(),
              null,
              post(FLEET + "/vehicles"),
              Map.of("plate", plate, "kind", "TRUCK", "ownership", "OWNED", "status", "ACTIVE"))
          .andExpect(status().isCreated());
    }
    assertThat(dataRows(download(w, null, FLEET + "/vehicles/export?format=xlsx"))).hasSize(3);
    assertThat(listTotal(w, null, FLEET + "/vehicles")).isEqualTo(3);

    String filter = "?search=34EXP";
    assertThat(listTotal(w, null, FLEET + "/vehicles" + filter)).isEqualTo(2);
    byte[] xlsx = download(w, null, FLEET + "/vehicles/export" + filter + "&format=xlsx");
    assertThat(dataRows(xlsx)).hasSize(2);
    assertThat(cell(xlsx, 2, 0)).contains("Arama: 34EXP");

    byte[] pdf = download(w, null, FLEET + "/vehicles/export" + filter + "&format=pdf");
    String text = pdfText(pdf);
    String company =
        jdbc.queryForObject(
            "select title from \"%s\".company where is_default".formatted(w.schema()),
            String.class);
    // Kiracıda iki şirket var ve şirket süzgeci yok: satırlar tek tüzel kişiye ait olmadığından
    // başlık logosuz "Tüm şirketler" olur (P10–11 inceleme bulgusu 9).
    assertThat(text).contains("Tüm şirketler").doesNotContain(company);
    assertThat(text).contains("Araç listesi").contains("Arama: 34EXP");
    assertThat(text).contains("34EXP01").doesNotContain("06ABC03");
  }

  @Test
  void surucuDisaAktarimiIsYeriKapsaminaUyar() throws Exception {
    World w = world("exd");
    driver(w, "D-A1", w.a1());
    driver(w, "D-B1", w.b1());
    role("FILO_GORUR", List.of("FLEET_VIEW", "BRANCH_VIEW"), w);
    String limited = limitedUser(w, "kapsamli", "FILO_GORUR", List.of(w.a1()));

    assertThat(dataRows(download(w, null, FLEET + "/drivers/export?format=xlsx"))).hasSize(2);
    byte[] scoped = download(w, limited, FLEET + "/drivers/export?format=xlsx");
    assertThat(dataRows(scoped)).hasSize(1);
    assertThat(listTotal(w, limited, FLEET + "/drivers")).isEqualTo(1);
  }

  @Test
  void ekrandaSuzulenSatirlarKimlikleDisaAktarilirKapsamGenislemez() throws Exception {
    World w = world("exi");
    List<String> ids = new ArrayList<>();
    for (String plate : List.of("34SEC01", "34SEC02", "34SEC03")) {
      ids.add(
          body(sendJson(
                      w.t(),
                      null,
                      post(FLEET + "/vehicles"),
                      Map.of(
                          "plate",
                          plate,
                          "kind",
                          "TRUCK",
                          "ownership",
                          "OWNED",
                          "status",
                          "ACTIVE"))
                  .andExpect(status().isCreated()))
              .get("id")
              .asText());
    }
    byte[] picked =
        sendJson(
                w.t(),
                null,
                post(FLEET + "/vehicles/export?format=xlsx"),
                Map.of("ids", List.of(ids.get(0), ids.get(2))))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(dataRows(picked)).extracting(r -> r.get(0)).containsExactly("34SEC01", "34SEC03");
    assertThat(cell(picked, 2, 0)).contains("Ekrandaki satırlar: 2");
    sendJson(w.t(), null, post(FLEET + "/vehicles/export?format=xlsx"), Map.of("ids", List.of("x")))
        .andExpect(status().isBadRequest());

    driver(w, "D-A1", w.a1());
    driver(w, "D-B1", w.b1());
    List<String> drivers = new ArrayList<>();
    body(send(w.t(), null, get(FLEET + "/drivers")).andExpect(status().isOk()))
        .get("content")
        .forEach(d -> drivers.add(d.get("id").asText()));
    role("FILO_SECER", List.of("FLEET_VIEW", "BRANCH_VIEW"), w);
    String limited = limitedUser(w, "secer", "FILO_SECER", List.of(w.a1()));
    // Başka iş yerinin kimliği gönderilse de kapsam dışı satır dosyaya girmez.
    byte[] scoped =
        sendJson(
                w.t(), limited, post(FLEET + "/drivers/export?format=xlsx"), Map.of("ids", drivers))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(dataRows(scoped)).extracting(r -> r.get(0)).containsExactly("D-A1");
  }

  @Test
  void seferDisaAktarimiFaturaDurumuSuzgeciniUygular() throws Exception {
    World w = world("exf");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    trip(w, customer, "Ankara", "İzmir");
    trip(w, customer, "Bursa", "Konya");
    String url = SHIPMENT + "/shipments/export?format=xlsx&invoiceState=";
    assertThat(dataRows(download(w, null, url + "PENDING"))).hasSize(2 + 1);
    assertThat(dataRows(download(w, null, url + "UNINVOICED"))).isEmpty();
    byte[] invoiced = download(w, null, url + "INVOICED");
    assertThat(dataRows(invoiced)).isEmpty();
    assertThat(cell(invoiced, 2, 0)).contains("Fatura durumu: INVOICED");
  }

  @Test
  void seferDisaAktarimindaMaliIzinYoksaSutunVeAltToplamYok() throws Exception {
    World w = world("exs");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    trip(w, customer, "Ankara", "İzmir");
    trip(w, customer, "Bursa", "Konya");
    trip(w, customer, "Adana", "Mersin");

    byte[] full = download(w, null, SHIPMENT + "/shipments/export?format=xlsx");
    assertThat(headers(full)).contains("Net tutar", "Toplam");
    List<List<String>> rows = dataRows(full);
    assertThat(rows).hasSize(3 + 1);
    List<String> totals = rows.get(rows.size() - 1);
    assertThat(totals.get(0)).isEqualTo("Toplam");
    assertThat(new BigDecimal(totals.get(7))).isEqualByComparingTo("3000");
    assertThat(pdfText(download(w, null, SHIPMENT + "/shipments/export?format=pdf")))
        .contains("Sefer listesi")
        .contains("3.000,00");

    role("SEVK_MASKELI", List.of("SHIPMENT_VIEW", "BRANCH_VIEW"), w);
    String masked = userWithRole(w, "maskeli", "SEVK_MASKELI");
    byte[] hidden = download(w, masked, SHIPMENT + "/shipments/export?format=xlsx");
    assertThat(headers(hidden)).doesNotContain("Net tutar", "Toplam", "Para birimi");
    assertThat(dataRows(hidden)).hasSize(3);
  }

  @Test
  void cariVeFaturaDisaAktarimiYetkiliMaskeliYetkisiz() throws Exception {
    World w = world("exc");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    manual(w, customer, w.a1(), Direction.DEBIT, "250", "TRY");

    byte[] full = download(w, null, FINANCE + "/accounts/export?format=xlsx");
    assertThat(headers(full)).contains("TL bakiye");
    assertThat(dataRows(full).size()).isEqualTo(listTotal(w, null, FINANCE + "/accounts") + 1);
    assertThat(pdfText(download(w, null, FINANCE + "/accounts/export?format=pdf")))
        .contains("Cari listesi");

    role("CARI_GORUR", List.of("FINANCE_VIEW", "BRANCH_VIEW"), w);
    String masked = userWithRole(w, "carimaskeli", "CARI_GORUR");
    byte[] hidden = download(w, masked, FINANCE + "/accounts/export?format=xlsx");
    assertThat(headers(hidden)).doesNotContain("TL bakiye");

    byte[] invoices = download(w, null, SHIPMENT + "/freight-invoices/export?format=xlsx");
    assertThat(headers(invoices)).contains("Fatura no", "Toplam");
    assertThat(dataRows(invoices)).isEmpty();
    byte[] expenses = download(w, null, FLEET + "/expenses/export?format=xlsx");
    assertThat(headers(expenses)).contains("Tarih", "TL karşılığı");

    String warehouse = userWithRole(w, "depo", "WAREHOUSE");
    for (String url :
        List.of(
            FLEET + "/vehicles/export",
            FLEET + "/drivers/export",
            FLEET + "/expenses/export",
            FINANCE + "/accounts/export",
            SHIPMENT + "/freight-invoices/export")) {
      send(w.t(), warehouse, get(url + "?format=xlsx")).andExpect(status().isForbidden());
    }
    expect(
        send(w.t(), null, get(FLEET + "/vehicles/export?format=doc")),
        400,
        "EXPORT_FORMAT_INVALID");
  }

  // --- yardımcılar

  private void driver(World w, String code, String branch) throws Exception {
    sendJson(
            w.t(),
            null,
            post(FLEET + "/drivers"),
            Map.of(
                "code", code, "fullName", "Sürücü " + code, "status", "ACTIVE", "branchId", branch))
        .andExpect(status().isCreated());
  }

  private long listTotal(World w, String token, String url) throws Exception {
    return body(send(w.t(), token, get(url)).andExpect(status().isOk()))
        .get("totalElements")
        .asLong();
  }

  private byte[] download(World w, String token, String url) throws Exception {
    return send(w.t(), token, get(url))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsByteArray();
  }

  private static String pdfText(byte[] pdf) throws Exception {
    PdfReader reader = new PdfReader(pdf);
    try {
      return new PdfTextExtractor(reader).getTextFromPage(1);
    } finally {
      reader.close();
    }
  }

  private static String cell(byte[] xlsx, int row, int column) throws Exception {
    try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
      Row r = workbook.getSheetAt(0).getRow(row);
      return r == null || r.getCell(column) == null ? "" : r.getCell(column).getStringCellValue();
    }
  }

  private static List<String> headers(byte[] xlsx) throws Exception {
    try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
      Row row = workbook.getSheetAt(0).getRow(3);
      List<String> headers = new ArrayList<>();
      for (Cell cell : row) {
        headers.add(cell.getStringCellValue());
      }
      return headers;
    }
  }

  /** Başlıktan sonraki tüm satırlar (alt toplam dahil). */
  private static List<List<String>> dataRows(byte[] xlsx) throws Exception {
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
    sendJson(w.t(), null, post(SHIPMENT + "/shipments"), trip).andExpect(status().isCreated());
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
        .andExpect(status().isCreated());
  }
}
