package org.ece.blackrose.shipment.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * D-28: sefer–fatura bağı iki ayrı alt sorgudur; {@code fi.shipment_id = s.id or exists (kalem)}
 * biçimi (indekssiz tam tarama) kaynakta yeniden görünmez.
 */
class ShipmentInvoiceSqlTest {

  /** Dize birleştirme, satır sonu ve satır yorumu. */
  private static final String GAP = "(?:[\\s\"+]|//[^\\n]*)*";

  /** Başlık bağının hemen ardından OR ile kalem alt sorgusu. */
  private static final Pattern OR_LINK =
      Pattern.compile(
          "shipment_id\\s*=\\s*\\w+\\.id"
              + GAP
              + "or"
              + GAP
              + "exists\\s*\\(\\s*select\\s+1\\s+from"
              + GAP
              + "freight_invoice_line");

  @Test
  void ikiBagAyriAltSorgudur() {
    String sql = ShipmentInvoiceSql.invoiceExists("fi", "s.id", "fi.status = 'ISSUED'");

    assertThat(sql)
        .isEqualTo(
            "(exists (select 1 from freight_invoice fi where fi.shipment_id = s.id and"
                + " fi.status = 'ISSUED') or exists (select 1 from freight_invoice_line fi_l join"
                + " freight_invoice fi on fi.id = fi_l.invoice_id where fi_l.shipment_id = s.id"
                + " and fi_l.deleted = false and fi.status = 'ISSUED'))");
    assertThat(OR_LINK.matcher(sql).find()).isFalse();
  }

  @Test
  void eskiOrBicimiKaynaktaYok() throws IOException {
    assertThat(
            OR_LINK
                .matcher(
                    "where (fi.shipment_id = s.id\"\n // yorum\n + \" or exists (select 1 from"
                        + " freight_invoice_line fl")
                .find())
        .isTrue();
    List<Path> offenders;
    try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
      offenders =
          files
              .filter(path -> path.toString().endsWith(".java"))
              .filter(path -> OR_LINK.matcher(read(path)).find())
              .toList();
    }
    assertThat(offenders).isEmpty();
  }

  private static String read(Path path) {
    try {
      return Files.readString(path);
    } catch (IOException ex) {
      throw new IllegalStateException(ex);
    }
  }
}
