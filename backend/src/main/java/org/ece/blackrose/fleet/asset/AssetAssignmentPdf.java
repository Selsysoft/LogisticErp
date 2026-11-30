package org.ece.blackrose.fleet.asset;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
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
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.fleet.asset.AssetDtos.AssignmentResponse;
import org.ece.blackrose.fleet.asset.AssetTypes.AssignmentStatus;
import org.ece.blackrose.organization.CompanyIdentityService.CompanyIdentity;
import org.ece.blackrose.organization.CompanyPdfHeader;

/**
 * Zimmet ve devir tutanağı (P11-B2, 8.5): logolu şirket başlığı, kalem ve taraf bilgisi, açık
 * zimmette "teslim eden / teslim alan" imza alanları, kapanmış zimmette kapanış sonucu (iade,
 * kayıp, hurda), varsa kesinti tutarı ve "teslim alan / teslim eden" imzaları. Kesinti tutarı mali
 * izin yoksa yanıtta null olduğundan hiç çizilmez. Türkçe karakterler için Windows-1254.
 */
final class AssetAssignmentPdf {

  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
  private static final String ENCODING = "Cp1254";
  private static final int TITLE_SIZE = 14;
  private static final int BODY_SIZE = 10;
  private static final float SPACING = 12f;
  private static final float SIGN_HEIGHT = 70f;

  private AssetAssignmentPdf() {}

  static byte[] render(AssignmentResponse x, CompanyIdentity company) {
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
      Paragraph title = new Paragraph(title(x.status()), new Font(bold, TITLE_SIZE));
      title.setSpacingBefore(SPACING);
      document.add(title);

      PdfPTable facts = new PdfPTable(new float[] {2, 5});
      facts.setWidthPercentage(100);
      facts.setSpacingBefore(SPACING);
      facts.setSpacingAfter(SPACING);
      row(facts, "Demirbaş", x.assetName(), strong, body);
      row(facts, "Kategori", x.assetCategory(), strong, body);
      row(facts, "Seri no", x.serialNo(), strong, body);
      row(facts, "Adet", String.valueOf(x.quantity()), strong, body);
      row(facts, "Araç / dorse", x.plate(), strong, body);
      row(facts, "Sürücü", x.driverName(), strong, body);
      row(facts, "Zimmet tarihi", x.assignedOn().format(DATE), strong, body);
      row(facts, "Açıklama", x.notes(), strong, body);
      if (x.status() != AssignmentStatus.ACTIVE) {
        row(facts, "Kapanış", x.status().label(), strong, body);
        row(
            facts,
            "Kapanış tarihi",
            x.closedOn() == null ? null : x.closedOn().format(DATE),
            strong,
            body);
        row(facts, "Kapanış notu", x.closureNote(), strong, body);
        row(facts, "Kesinti tutarı", money(x.deduction()), strong, body);
        row(
            facts,
            "Sürücü carisine borç",
            x.deduction() == null ? null : x.chargeDriver() ? "Yazıldı" : "Yazılmadı",
            strong,
            body);
      }
      document.add(facts);
      document.add(
          new Paragraph(
              "Yukarıda belirtilen demirbaşı eksiksiz ve çalışır durumda teslim aldığımı, "
                  + "kullanımından sorumlu olduğumu ve iade ya da kayıp hâlinde bu tutanağa göre "
                  + "işlem yapılacağını kabul ederim.",
              body));
      document.add(signatures(x.status(), strong, body));
      document.close();
      return out.toByteArray();
    } catch (DocumentException | IOException ex) {
      throw new IllegalStateException("Zimmet tutanağı oluşturulamadı", ex);
    }
  }

  static String title(AssignmentStatus status) {
    return switch (status) {
      case ACTIVE -> "Zimmet Tutanağı";
      case RETURNED -> "Zimmet İade (Devir) Tutanağı";
      case LOST -> "Zimmet Kayıp Tutanağı";
      case SCRAPPED -> "Zimmet Hurda Tutanağı";
    };
  }

  private static PdfPTable signatures(AssignmentStatus status, Font strong, Font body) {
    boolean open = status == AssignmentStatus.ACTIVE;
    PdfPTable table = new PdfPTable(2);
    table.setWidthPercentage(100);
    table.setSpacingBefore(SPACING * 2);
    table.addCell(signCell(open ? "Teslim eden" : "Teslim alan (kapanış)", strong, body));
    table.addCell(signCell(open ? "Teslim alan" : "Teslim eden", strong, body));
    return table;
  }

  private static PdfPCell signCell(String caption, Font strong, Font body) {
    PdfPCell cell = new PdfPCell();
    cell.setBorder(Rectangle.BOX);
    cell.setMinimumHeight(SIGN_HEIGHT);
    cell.setPadding(6f);
    cell.addElement(new Paragraph(caption, strong));
    cell.addElement(new Paragraph("Ad soyad / imza / tarih", body));
    return cell;
  }

  private static void row(PdfPTable table, String label, String value, Font strong, Font body) {
    if (value == null || value.isBlank()) {
      return;
    }
    PdfPCell key = new PdfPCell(new Phrase(label, strong));
    key.setBorder(Rectangle.BOTTOM);
    PdfPCell text = new PdfPCell(new Phrase(value, body));
    text.setBorder(Rectangle.BOTTOM);
    text.setHorizontalAlignment(Element.ALIGN_LEFT);
    table.addCell(key);
    table.addCell(text);
  }

  private static String money(Money value) {
    return value == null ? null : number(value.amount()) + " " + value.currency();
  }

  private static String number(BigDecimal value) {
    return new DecimalFormat(
            "#,##0.00", DecimalFormatSymbols.getInstance(Locale.forLanguageTag("tr")))
        .format(value);
  }
}
