package org.ece.blackrose.reporting.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

/** Süzgeçli tam dışa aktarım (P6-B7): CSV, formül kaçışı, biçim ve üst sınır. */
class TableDownloadTest {

  private static final Table TABLE =
      new Table(
          "Başlık",
          "Alt",
          List.of("Ad", "Tutar", "Adet"),
          List.of(
              Arrays.asList("=1+1", new BigDecimal("12.50"), 3L),
              Arrays.asList("+90 555", null, 4L),
              Arrays.asList("-x", new BigDecimal("-5.00"), 5L),
              Arrays.asList("@SUM(A1)", new BigDecimal("1"), 6L),
              Arrays.asList("\tgizli", new BigDecimal("1"), 7L),
              Arrays.asList("\rgizli", new BigDecimal("1"), 8L),
              Arrays.asList("normal; \"tırnaklı\"", new BigDecimal("1"), 9L)));

  @Test
  void formulBaslayanHucreBasinaTekTirnakAlir() {
    assertThat(TableExporter.safe("=1+1")).isEqualTo("'=1+1");
    assertThat(TableExporter.safe("+1")).isEqualTo("'+1");
    assertThat(TableExporter.safe("-1")).isEqualTo("'-1");
    assertThat(TableExporter.safe("@a")).isEqualTo("'@a");
    assertThat(TableExporter.safe("\ta")).isEqualTo("'\ta");
    assertThat(TableExporter.safe("\ra")).isEqualTo("'\ra");
    assertThat(TableExporter.safe("düz")).isEqualTo("düz");
    assertThat(TableExporter.safe("")).isEmpty();
    assertThat(TableExporter.safe(null)).isEmpty();
  }

  @Test
  void csvBomluNoktaliVirgulluVeKacislidir() {
    String csv = new String(TableExporter.csv(TABLE), StandardCharsets.UTF_8);
    assertThat(csv).startsWith("﻿Ad;Tutar;Adet\r\n");
    assertThat(csv).contains("'=1+1;12,50;3\r\n");
    assertThat(csv).contains("'+90 555;;4\r\n");
    // Sayı hücresi (negatif dahil) kaçışsızdır; metin hücresi kaçışlıdır.
    assertThat(csv).contains("'-x;-5,00;5\r\n");
    assertThat(csv).contains("'@SUM(A1);1,00;6\r\n");
    assertThat(csv).contains("\"normal; \"\"tırnaklı\"\"\";1,00;9\r\n");
    assertThat(csv.split("\r\n")).hasSize(1 + 7);
  }

  @Test
  void csvOndalikVirgulluVeOlcekKirpmaz() {
    Table rates =
        new Table(
            "Kur",
            null,
            List.of("Tutar", "Kur", "Oran"),
            List.of(
                Arrays.<Object>asList(new BigDecimal("1234.5"), new BigDecimal("34.123456"), 2.5)));
    String csv = new String(TableExporter.csv(rates), StandardCharsets.UTF_8);
    // Türkçe Excel: ayraç ";" ile tutarlı ondalık virgül; kur 6 hanesini korur.
    assertThat(csv).contains("1234,50;34,123456;2,5\r\n");
  }

  @Test
  void excelMetinHucreleriKacislidir() throws Exception {
    try (XSSFWorkbook workbook =
        new XSSFWorkbook(new ByteArrayInputStream(TableExporter.excel(TABLE)))) {
      Sheet sheet = workbook.getSheetAt(0);
      assertThat(sheet.getRow(4).getCell(0).getStringCellValue()).isEqualTo("'=1+1");
      assertThat(sheet.getRow(6).getCell(0).getStringCellValue()).isEqualTo("'-x");
      assertThat(sheet.getRow(4).getCell(1).getNumericCellValue()).isEqualTo(12.5);
    }
  }

  @Test
  void biciKucukBuyukHarfDuyarsizGecersizseBadRequest() {
    ResponseEntity<byte[]> xlsx = TableDownload.respond(TABLE, "XLSX", "dosya");
    assertThat(xlsx.getHeaders().getContentDisposition().getFilename()).isEqualTo("dosya.xlsx");
    ResponseEntity<byte[]> csv = TableDownload.respond(TABLE, "csv", "dosya");
    assertThat(csv.getHeaders().getContentDisposition().getFilename()).isEqualTo("dosya.csv");
    ResponseEntity<byte[]> pdf = TableDownload.respond(TABLE, "pdf", "dosya");
    assertThat(pdf.getBody()).startsWith("%PDF".getBytes(StandardCharsets.US_ASCII));
    assertThatThrownBy(() -> TableDownload.respond(TABLE, "doc", "dosya"))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("xlsx");
    assertThatThrownBy(() -> TableDownload.respond(TABLE, null, "dosya"))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void ellibinSatiriAsincaUnprocessable() {
    TableDownload.requireWithinLimit(TableDownload.MAX_ROWS);
    assertThatThrownBy(() -> TableDownload.requireWithinLimit(TableDownload.MAX_ROWS + 1))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("daraltın");
  }
}
