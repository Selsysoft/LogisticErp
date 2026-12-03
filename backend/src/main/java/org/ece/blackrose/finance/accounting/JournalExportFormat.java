package org.ece.blackrose.finance.accounting;

import java.util.ArrayList;
import java.util.List;
import org.ece.blackrose.finance.accounting.AccountingDtos.Journal;
import org.ece.blackrose.finance.accounting.AccountingDtos.JournalLine;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.springframework.stereotype.Component;

/**
 * Yevmiye fişi dosya biçimi (DA 13.1). Bugün yalnız nötr Excel/CSV ({@link Neutral}, {@code
 * NEUTRAL}); müşavirin programı (Luca, Zirve, Mikro, Logo) belli olunca o programın içe aktarma
 * biçimi yeni bir {@code @Component} gerçekleme olarak eklenir ve uçta {@code program} adıyla
 * seçilir.
 */
public interface JournalExportFormat {

  /** Uçtaki {@code program} değeri (büyük harf). */
  String id();

  Table table(Journal journal);

  /**
   * Bankadan/programdan bağımsız fiş listesi: fiş no, tarih, hesap kodu, açıklama, borç, alacak.
   */
  @Component
  class Neutral implements JournalExportFormat {

    public static final String ID = "NEUTRAL";
    static final String NO_MAPPING = "EŞLEME YOK";

    static final List<String> HEADERS =
        List.of(
            "Fiş no",
            "Tarih",
            "Hesap kodu",
            "Hesap adı",
            "Hareket türü",
            "Açıklama",
            "Borç",
            "Alacak",
            "Belge no");

    @Override
    public String id() {
      return ID;
    }

    @Override
    public Table table(Journal journal) {
      List<List<Object>> rows = new ArrayList<>();
      for (JournalLine line : journal.lines()) {
        List<Object> row = new ArrayList<>();
        row.add(line.voucherNo());
        row.add(line.date().toString());
        row.add(line.accountCode() == null ? NO_MAPPING : line.accountCode());
        row.add(line.accountName() == null ? "" : line.accountName());
        row.add(line.sourceKind());
        row.add(line.description());
        row.add(line.debit());
        row.add(line.credit());
        row.add(line.documentNo() == null ? "" : line.documentNo());
        rows.add(row);
      }
      List<Object> totals = new ArrayList<>(List.of("Toplam", "", "", "", "", ""));
      totals.add(journal.debitTotal());
      totals.add(journal.creditTotal());
      totals.add("");
      String subtitle =
          journal.from()
              + " – "
              + journal.to()
              + " · "
              + journal.voucherCount()
              + " fiş"
              + (journal.missingKinds().isEmpty()
                  ? ""
                  : " · Eşlemesi eksik türler: " + String.join(", ", journal.missingKinds()));
      return new Table("Yevmiye Fişi (nötr)", subtitle, HEADERS, rows).withTotals(totals);
    }
  }
}
