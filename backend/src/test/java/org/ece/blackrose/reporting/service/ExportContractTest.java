package org.ece.blackrose.reporting.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lowagie.text.pdf.PdfDictionary;
import com.lowagie.text.pdf.PdfName;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.organization.CompanyIdentityService.CompanyIdentity;
import org.ece.blackrose.organization.TaxIdType;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Sort;

/** Dışa aktarım sözleşmesi (P11-B4): ortak başlık, süzgeç özeti, alt toplam, sayfa toplama. */
class ExportContractTest {

  private static CompanyIdentity company(byte[] logo) {
    return new CompanyIdentity(
        UUID.randomUUID(),
        "Gamma Nakliyat AS",
        "Gamma",
        TaxIdType.VKN,
        "1234567890",
        "Kadıköy",
        null,
        "Örnek Cd. 1",
        "İstanbul",
        null,
        null,
        null,
        null,
        logo);
  }

  private static byte[] png() throws Exception {
    BufferedImage image = new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(image, "png", out);
    return out.toByteArray();
  }

  private static Table table() {
    return new Table(
            "Test listesi",
            "Süzgeçli tüm satırlar",
            List.of("Ad", "Tutar"),
            List.of(
                Arrays.asList("a", new BigDecimal("10.50")),
                Arrays.asList("b", new BigDecimal("4.50"))))
        .withTotals(Arrays.asList("Toplam", new BigDecimal("15.00")));
  }

  @Test
  void pdfBasligiLogoUnvanSuzgecOzetiVeAltToplamiTasir() throws Exception {
    Table branded =
        table().withBranding(ExportBranding.summary("Arama", "xyz", "Durum", null), company(png()));
    PdfReader reader = new PdfReader(TableExporter.pdf(branded));
    String text = new PdfTextExtractor(reader).getTextFromPage(1);
    assertThat(text)
        .contains("Gamma Nakliyat AS", "Test listesi", "Arama: xyz", "Toplam", "15,00")
        .doesNotContain("Durum:");
    PdfDictionary page = reader.getPageN(1);
    PdfDictionary xobjects = page.getAsDict(PdfName.RESOURCES).getAsDict(PdfName.XOBJECT);
    assertThat(xobjects).as("logo görüntüsü").isNotNull();
    reader.close();
  }

  @Test
  void logosuzSirketBasligiYineCizilir() throws Exception {
    byte[] pdf = TableExporter.pdf(table().withBranding("Süzgeç: yok", company(null)));
    PdfReader reader = new PdfReader(pdf);
    assertThat(new PdfTextExtractor(reader).getTextFromPage(1)).contains("Gamma Nakliyat AS");
    reader.close();
  }

  @Test
  void excelFiltreOzetiVeKalinAltToplamSatiriYazar() throws Exception {
    byte[] xlsx = TableExporter.excel(table().withBranding("Arama: xyz", company(null)));
    try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
      XSSFSheet sheet = workbook.getSheetAt(0);
      assertThat(sheet.getRow(1).getCell(0).getStringCellValue()).startsWith("Gamma Nakliyat AS");
      assertThat(sheet.getRow(2).getCell(0).getStringCellValue()).isEqualTo("Arama: xyz");
      assertThat(sheet.getLastRowNum()).isEqualTo(6);
      assertThat(sheet.getRow(6).getCell(0).getStringCellValue()).isEqualTo("Toplam");
      assertThat(sheet.getRow(6).getCell(1).getNumericCellValue()).isEqualTo(15.0);
    }
  }

  @Test
  void csvAltToplamEklemez() {
    String csv = new String(TableExporter.csv(table()), java.nio.charset.StandardCharsets.UTF_8);
    assertThat(csv.split("\r\n")).hasSize(3);
  }

  @Test
  void ozetBosDegerleriAtlarHicBirSeyYoksaYokDer() {
    assertThat(ExportBranding.summary("A", "1", "B", "", "C", null, "D", 4))
        .isEqualTo("A: 1 · D: 4");
    assertThat(ExportBranding.summary("A", null)).isEqualTo("Süzgeç: yok");
  }

  @Test
  void sayfaToplayiciTumSayfalariGezerVeUstSinirdaReddeder() {
    List<Integer> all = new ArrayList<>();
    for (int i = 0; i < 2500; i++) {
      all.add(i);
    }
    List<Integer> collected =
        ExportPaging.collect(
            Sort.by("x"),
            page -> {
              int from = (int) page.getOffset();
              int to = Math.min(from + page.getPageSize(), all.size());
              return new PageImpl<>(all.subList(from, to), page, all.size());
            });
    assertThat(collected).hasSize(2500).containsExactlyElementsOf(all);

    assertThatThrownBy(
            () ->
                ExportPaging.collect(
                    Sort.unsorted(),
                    page -> new PageImpl<>(List.of(1), page, TableDownload.MAX_ROWS + 1L)))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("süz");
  }
}
