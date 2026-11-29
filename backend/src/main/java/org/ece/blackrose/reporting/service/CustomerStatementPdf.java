package org.ece.blackrose.reporting.service;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.ece.blackrose.organization.CompanyIdentityService.CompanyIdentity;
import org.ece.blackrose.organization.CompanyPdfHeader;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.CustomerStatement;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.CustomerStatementRow;

/**
 * Müşteri sefer icmali / mutabakat belgesi (P9-B9): logolu şirket başlığı, müşteri ve dönem, sefer
 * satırları (tarih, güzergâh, plaka, tutar, faturalı/faturasız) ve toplamlar. Mali izin yoksa tutar
 * sütunu ve toplamlar hiç çizilmez. Türkçe karakterler için Windows-1254.
 */
public final class CustomerStatementPdf {

  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
  private static final String ENCODING = "Cp1254";
  private static final int TITLE_SIZE = 14;
  private static final int BODY_SIZE = 9;
  private static final float SPACING = 10f;
  private static final String INVOICED = "Faturalı";
  private static final String UNINVOICED = "Faturasız (tahmini)";

  private CustomerStatementPdf() {}

  public static byte[] render(CustomerStatement statement, CompanyIdentity company) {
    boolean money = statement.totalTl() != null;
    try {
      BaseFont base = BaseFont.createFont(BaseFont.HELVETICA, ENCODING, BaseFont.NOT_EMBEDDED);
      BaseFont bold = BaseFont.createFont(BaseFont.HELVETICA_BOLD, ENCODING, BaseFont.NOT_EMBEDDED);
      Font body = new Font(base, BODY_SIZE);
      Font strong = new Font(bold, BODY_SIZE);

      ByteArrayOutputStream out = new ByteArrayOutputStream();
      Document document = new Document(PageSize.A4);
      PdfWriter.getInstance(document, out);
      document.open();
      document.add(CompanyPdfHeader.render(company));
      document.add(new Paragraph("Müşteri Sefer İcmali", new Font(bold, TITLE_SIZE)));
      document.add(new Paragraph("Müşteri: " + statement.customer(), strong));
      document.add(
          new Paragraph(
              "Dönem: " + statement.from().format(DATE) + " - " + statement.to().format(DATE),
              body));

      List<String> headers = new ArrayList<>(List.of("Tarih", "Sefer no", "Güzergâh", "Plaka"));
      float[] widths = money ? new float[] {2, 3, 5, 3, 3, 2.5f} : new float[] {2, 3, 6, 3, 2.5f};
      if (money) {
        headers.add("Net (KDV hariç, TL)");
      }
      headers.add("Fatura");
      PdfPTable table = new PdfPTable(widths);
      table.setWidthPercentage(100);
      table.setSpacingBefore(SPACING);
      table.setSpacingAfter(SPACING);
      table.setHeaderRows(1);
      headers.forEach(header -> table.addCell(new Phrase(header, strong)));
      for (CustomerStatementRow row : statement.rows()) {
        table.addCell(new Phrase(row.date().format(DATE), body));
        table.addCell(new Phrase(row.number(), body));
        table.addCell(new Phrase(text(row.route()), body));
        table.addCell(new Phrase(text(row.plates()), body));
        if (money) {
          table.addCell(amountCell(row.amountTl(), body));
        }
        table.addCell(new Phrase(row.invoiced() ? INVOICED : UNINVOICED, body));
      }
      document.add(table);
      document.add(
          new Paragraph(
              "Sefer sayısı: "
                  + statement.rows().size()
                  + " (faturalı: "
                  + statement.invoicedCount()
                  + ", faturasız: "
                  + statement.uninvoicedCount()
                  + ")",
              body));
      if (money) {
        document.add(
            new Paragraph("Faturalı toplam: " + number(statement.invoicedTl()) + " TL", body));
        document.add(
            new Paragraph("Faturasız toplam: " + number(statement.uninvoicedTl()) + " TL", body));
        document.add(new Paragraph("Genel toplam: " + number(statement.totalTl()) + " TL", strong));
        document.add(
            new Paragraph(
                "Tutarlar KDV hariç net TL karşılığıdır; faturalı seferde fatura neti, faturasız"
                    + " seferde tahmini gelirdir (navlun, ek alacak ve yansıtılacak giderler). Cari"
                    + " hesaba yazılan fatura toplamı KDV dahildir.",
                body));
      }
      document.close();
      return out.toByteArray();
    } catch (DocumentException | IOException ex) {
      throw new IllegalStateException("Müşteri icmali oluşturulamadı", ex);
    }
  }

  private static PdfPCell amountCell(BigDecimal value, Font font) {
    PdfPCell cell = new PdfPCell(new Phrase(number(value), font));
    cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
    return cell;
  }

  private static String number(BigDecimal value) {
    return new DecimalFormat(
            "#,##0.00", DecimalFormatSymbols.getInstance(Locale.forLanguageTag("tr")))
        .format(value);
  }

  private static String text(String value) {
    return value == null ? "" : value;
  }
}
