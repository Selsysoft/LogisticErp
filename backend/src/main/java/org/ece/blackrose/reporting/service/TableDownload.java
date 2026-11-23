package org.ece.blackrose.reporting.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * Süzgeçli tüm satırların sunucu dışa aktarımı (P6-B7): {@code ?format=xlsx|csv|pdf} → dosya
 * yanıtı. Sayfalama yoktur; satır sayısı {@value #MAX_ROWS} üst sınırını aşarsa 422 {@code
 * RESULT_TOO_LARGE}. Hücre kaçışı {@link TableExporter#safe} ile yapılır.
 */
public final class TableDownload {

  /** Tek dosyadaki en çok veri satırı. */
  public static final int MAX_ROWS = 50_000;

  private static final MediaType XLSX =
      MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
  private static final MediaType CSV = MediaType.parseMediaType("text/csv;charset=UTF-8");

  private TableDownload() {}

  /** Sorgu {@code MAX_ROWS + 1} satır isteyip dönenin sayısını buraya verir. */
  public static void requireWithinLimit(int rowCount) {
    if (rowCount > MAX_ROWS) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "RESULT_TOO_LARGE",
          "Sonuç en çok " + MAX_ROWS + " satır olabilir; süzgeci daraltın.");
    }
  }

  /** Biçim {@code xlsx}, {@code csv} ya da {@code pdf} (büyük/küçük harf fark etmez). */
  public static ResponseEntity<byte[]> respond(Table table, String format, String baseName) {
    String normalized = format == null ? "" : format.trim().toLowerCase(Locale.ROOT);
    byte[] content;
    MediaType type;
    switch (normalized) {
      case "xlsx" -> {
        content = TableExporter.excel(table);
        type = XLSX;
      }
      case "csv" -> {
        content = TableExporter.csv(table);
        type = CSV;
      }
      case "pdf" -> {
        content = TableExporter.pdf(table);
        type = MediaType.APPLICATION_PDF;
      }
      default ->
          throw new BusinessException(
              HttpStatus.BAD_REQUEST,
              "EXPORT_FORMAT_INVALID",
              "Biçim xlsx, csv ya da pdf olmalıdır.");
    }
    return ResponseEntity.ok()
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(baseName + "." + normalized, StandardCharsets.UTF_8)
                .build()
                .toString())
        .contentType(type)
        .body(content);
  }

  /** Doğrulama: biçimi dosya üretmeden denetler (sorgudan önce hızlı 400). */
  public static void requireFormat(String format) {
    String normalized = format == null ? "" : format.trim().toLowerCase(Locale.ROOT);
    if (!normalized.equals("xlsx") && !normalized.equals("csv") && !normalized.equals("pdf")) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "EXPORT_FORMAT_INVALID", "Biçim xlsx, csv ya da pdf olmalıdır.");
    }
  }
}
