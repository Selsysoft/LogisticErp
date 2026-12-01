package org.ece.blackrose.finance.service;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.ece.blackrose.organization.CompanyIdentityService.CompanyIdentity;
import org.ece.blackrose.organization.CompanyPdfHeader;

/**
 * Cari mutabakat mektubu (P3 K8, DA 11.11): logolu şirket başlığı, cari, tarih itibarıyla borç /
 * alacak bakiyesi, "mutabıkız / mutabık değiliz" işaret alanı ve imza-kaşe alanı. Tutar belge
 * oluşturulurken dondurulmuş anlık görüntüdür. Türkçe karakterler için Windows-1254.
 */
public final class AccountReconciliationPdf {

  /** Belgeye basılacak cari bilgisi. */
  public record Party(String code, String name, String taxNumber) {}

  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
  private static final String ENCODING = "Cp1254";
  private static final int TITLE_SIZE = 14;
  private static final int BODY_SIZE = 10;
  private static final float SPACING = 12f;
  private static final float SIGN_HEIGHT = 70f;

  private AccountReconciliationPdf() {}

  public static byte[] render(
      CompanyIdentity company, Party party, LocalDate asOf, String currency, BigDecimal balance) {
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
      Paragraph title = new Paragraph("Cari Hesap Mutabakat Mektubu", new Font(bold, TITLE_SIZE));
      title.setSpacingAfter(SPACING);
      document.add(title);
      document.add(new Paragraph("Sayın " + party.name() + (taxLine(party)), strong));
      Paragraph text = new Paragraph(sentence(company, asOf, currency, balance), body);
      text.setSpacingBefore(SPACING);
      text.setSpacingAfter(SPACING);
      document.add(text);
      document.add(summary(party, asOf, currency, balance, body, strong));
      Paragraph ask =
          new Paragraph(
              "Mutabık olup olmadığınızı aşağıdaki alanı işaretleyerek, imzalı ve kaşeli olarak"
                  + " bize bildirmenizi rica ederiz. Mutabık değilseniz farkın nedenini ve"
                  + " tutarını belirtiniz.",
              body);
      ask.setSpacingBefore(SPACING);
      ask.setSpacingAfter(SPACING);
      document.add(ask);
      document.add(new Paragraph("[   ] Mutabıkız        [   ] Mutabık değiliz", strong));
      document.add(signature(company, party, body, strong));
      document.close();
      return out.toByteArray();
    } catch (DocumentException | IOException ex) {
      throw new IllegalStateException("Mutabakat mektubu oluşturulamadı", ex);
    }
  }

  /** Metin cümlesi; tutar yönüne göre borç, alacak ya da sıfır bakiye. */
  static String sentence(
      CompanyIdentity company, LocalDate asOf, String currency, BigDecimal balance) {
    String head = asOf.format(DATE) + " tarihi itibarıyla şirketimiz (" + company.title() + ") ";
    if (balance.signum() == 0) {
      return head + "kayıtlarında hesabınız bakiye vermemektedir (0,00 " + currency + ").";
    }
    return head
        + "kayıtlarında hesabınız "
        + number(balance.abs())
        + " "
        + currency
        + (balance.signum() > 0 ? " borç" : " alacak")
        + " bakiyesi vermektedir.";
  }

  private static String taxLine(Party party) {
    return party.taxNumber() == null || party.taxNumber().isBlank()
        ? ""
        : " (Vergi no: " + party.taxNumber() + ")";
  }

  private static PdfPTable summary(
      Party party, LocalDate asOf, String currency, BigDecimal balance, Font body, Font strong) {
    PdfPTable table = new PdfPTable(new float[] {3, 3, 2, 3});
    table.setWidthPercentage(100);
    for (String header : new String[] {"Cari", "Tarih", "Para birimi", "Bakiye"}) {
      table.addCell(new Phrase(header, strong));
    }
    table.addCell(new Phrase(party.code() + " - " + party.name(), body));
    table.addCell(new Phrase(asOf.format(DATE), body));
    table.addCell(new Phrase(currency, body));
    String side = balance.signum() == 0 ? "" : balance.signum() > 0 ? " (Borç)" : " (Alacak)";
    table.addCell(new Phrase(number(balance.abs()) + side, strong));
    return table;
  }

  private static PdfPTable signature(CompanyIdentity company, Party party, Font body, Font strong) {
    PdfPTable table = new PdfPTable(2);
    table.setWidthPercentage(100);
    table.setSpacingBefore(SPACING * 2);
    for (String owner : new String[] {company.title(), party.name()}) {
      PdfPCell cell = new PdfPCell();
      cell.setBorder(Rectangle.BOX);
      cell.setFixedHeight(SIGN_HEIGHT);
      cell.addElement(new Paragraph(owner, strong));
      cell.addElement(new Paragraph("Tarih / Kaşe / İmza", body));
      table.addCell(cell);
    }
    return table;
  }

  private static String number(BigDecimal value) {
    return new DecimalFormat(
            "#,##0.00", DecimalFormatSymbols.getInstance(Locale.forLanguageTag("tr")))
        .format(value);
  }
}
