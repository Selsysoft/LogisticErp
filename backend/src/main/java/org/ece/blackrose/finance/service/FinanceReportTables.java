package org.ece.blackrose.finance.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.ece.blackrose.finance.domain.FinanceTypes.AgingType;
import org.ece.blackrose.finance.domain.FinanceTypes.DocumentPaymentMethod;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementStatus;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementType;
import org.ece.blackrose.finance.web.FinanceDtos.AgingResponse;
import org.ece.blackrose.finance.web.FinanceDtos.DailyReportResponse;
import org.ece.blackrose.finance.web.FinanceDtos.DailyTotal;
import org.ece.blackrose.finance.web.FinanceDtos.SettlementListItemResponse;
import org.ece.blackrose.finance.web.FinanceReportDtos.CashFlowResponse;
import org.ece.blackrose.finance.web.FinanceReportDtos.CashFlowWeekResponse;
import org.ece.blackrose.finance.web.FinanceReportDtos.LedgerAccountRowResponse;
import org.ece.blackrose.finance.web.FinanceReportDtos.LedgerAccountsResponse;
import org.ece.blackrose.reporting.service.TableExporter.Table;

/**
 * Finans raporlarının (R.50 yaşlandırma ve ödeme takvimi, R.53 cari listesi, R.54 günlük rapor)
 * dışa aktarım tabloları. Tablo, ekranın kullandığı yanıt nesnesinden kurulur; rakamlar ekranla
 * aynıdır. Para birimleri birbirine eklenmez: her para birimi için ayrı "Genel toplam" satırı.
 */
public final class FinanceReportTables {

  private static final String GRAND = "Genel toplam";

  private FinanceReportTables() {}

  /** Yaşlandırma: cari başına kova tutarları; sonda para birimi başına genel toplam. */
  public static Table aging(List<AgingResponse> rows, AgingType type, LocalDate asOf) {
    List<List<Object>> table = new ArrayList<>();
    Map<String, BigDecimal[]> totals = new TreeMap<>(FinanceReportService.CURRENCY_ORDER);
    for (AgingResponse r : rows) {
      table.add(
          row(
              r.accountCode(),
              r.accountName(),
              r.subGroupName(),
              r.phone(),
              r.currency(),
              r.notDue(),
              r.days0To30(),
              r.days31To60(),
              r.days61To90(),
              r.daysOver90(),
              r.total(),
              r.tlTotal()));
      BigDecimal[] sums = totals.computeIfAbsent(r.currency(), k -> zeros(7));
      add(
          sums,
          r.notDue(),
          r.days0To30(),
          r.days31To60(),
          r.days61To90(),
          r.daysOver90(),
          r.total(),
          r.tlTotal());
    }
    totals.forEach(
        (currency, sums) ->
            table.add(
                row(
                    GRAND + " (" + currency + ")",
                    "",
                    "",
                    "",
                    currency,
                    sums[0],
                    sums[1],
                    sums[2],
                    sums[3],
                    sums[4],
                    sums[5],
                    sums[6])));
    return new Table(
        type == AgingType.RECEIVABLE ? "Alacak yaşlandırması" : "Borç yaşlandırması",
        asOf.toString(),
        List.of(
            "Cari kodu",
            "Cari",
            "Grup",
            "Telefon",
            "Para birimi",
            "Vadesi gelmemiş",
            "0-30 gün",
            "31-60 gün",
            "61-90 gün",
            "90+ gün",
            "Toplam",
            "TL karşılığı"),
        table);
  }

  /** Ödeme takvimi (haftalık nakit akışı): hafta satırları ve sütun toplamları. */
  public static Table cashFlow(CashFlowResponse flow) {
    List<List<Object>> table = new ArrayList<>();
    BigDecimal[] sums = zeros(6);
    for (CashFlowWeekResponse w : flow.rows()) {
      table.add(
          row(
              Long.valueOf(w.index()),
              w.weekStart().toString(),
              w.weekEnd().toString(),
              w.receivableDue(),
              w.receivedChecks(),
              w.issuedChecks(),
              w.notesInfo(),
              w.payableDue(),
              w.net(),
              w.cumulative()));
      add(
          sums,
          w.receivableDue(),
          w.receivedChecks(),
          w.issuedChecks(),
          w.notesInfo(),
          w.payableDue(),
          w.net());
    }
    table.add(row(GRAND, "", "", sums[0], sums[1], sums[2], sums[3], sums[4], sums[5], null));
    String currency = flow.currency() == null ? "TL karşılığı" : flow.currency();
    return new Table(
        "Ödeme takvimi",
        flow.today() + " · " + flow.weeks() + " hafta · " + currency,
        List.of(
            "Hafta",
            "Başlangıç",
            "Bitiş",
            "Alacak vadesi",
            "Alınan çek",
            "Verilen çek",
            "Senet",
            "Borç vadesi",
            "Net",
            "Kümülatif"),
        table);
  }

  /** Cari × şirket × para birimi listesi ve para birimi başına genel toplam. */
  public static Table ledgerAccounts(LedgerAccountsResponse report, String title) {
    List<List<Object>> table = new ArrayList<>();
    Map<String, BigDecimal[]> totals = new TreeMap<>(FinanceReportService.CURRENCY_ORDER);
    for (LedgerAccountRowResponse r : report.rows()) {
      table.add(
          row(
              r.accountCode(),
              r.accountName(),
              r.subGroupName(),
              r.companyName(),
              r.currency(),
              r.opening(),
              r.debt(),
              r.payment(),
              r.receivable(),
              r.penalty(),
              r.collection(),
              r.closing(),
              r.lastMovementDate() == null ? "" : r.lastMovementDate().toString(),
              r.lastSettlementDate() == null ? "" : r.lastSettlementDate().toString(),
              r.lastSettlementAmount()));
      add(
          totals.computeIfAbsent(r.currency(), k -> zeros(7)),
          r.opening(),
          r.debt(),
          r.payment(),
          r.receivable(),
          r.penalty(),
          r.collection(),
          r.closing());
    }
    totals.forEach(
        (currency, s) ->
            table.add(
                row(
                    GRAND + " (" + currency + ")",
                    "",
                    "",
                    "",
                    currency,
                    s[0],
                    s[1],
                    s[2],
                    s[3],
                    s[4],
                    s[5],
                    s[6],
                    "",
                    "",
                    null)));
    return new Table(
        title,
        (report.from() == null ? "başlangıçsız" : report.from().toString()) + " - " + report.to(),
        List.of(
            "Cari kodu",
            "Cari",
            "Grup",
            "Şirket",
            "Para birimi",
            "Açılış",
            "Borç",
            "Ödeme",
            "Alacak",
            "Ceza",
            "Tahsilat",
            "Kapanış",
            "Son hareket",
            "Son ödeme/tahsilat",
            "Son ödeme/tahsilat tutarı"),
        table);
  }

  /** Günlük ödeme/tahsilat: satırlar ve ekrandaki toplamlardan para birimi başına genel toplam. */
  public static Table daily(DailyReportResponse report) {
    List<List<Object>> table = new ArrayList<>();
    for (SettlementListItemResponse r : report.rows()) {
      table.add(
          row(
              r.settlementDate().toString(),
              r.accountName() == null ? "" : r.accountName(),
              r.branchName(),
              methodText(r.displayMethod()),
              r.fundName() == null ? "" : r.fundName(),
              r.documentNo() == null ? "" : r.documentNo(),
              r.money().amount(),
              r.money().currency(),
              r.tlAmount(),
              r.status() == SettlementStatus.REVERSED ? "İptal" : "Geçerli",
              r.description() == null ? "" : r.description()));
    }
    Map<String, BigDecimal> totals = new TreeMap<>(FinanceReportService.CURRENCY_ORDER);
    for (DailyTotal t : report.totals()) {
      totals.merge(t.currency(), t.total(), BigDecimal::add);
    }
    totals.forEach(
        (currency, total) ->
            table.add(
                row(
                    GRAND + " (" + currency + ")",
                    "",
                    "",
                    "",
                    "",
                    "",
                    total,
                    currency,
                    null,
                    "",
                    "")));
    return new Table(
        report.type() == SettlementType.COLLECTION
            ? "Günlük tahsilat raporu"
            : "Günlük ödeme raporu",
        report.date().toString(),
        List.of(
            "Tarih",
            "Cari",
            "İş yeri",
            "Yöntem",
            "Hesap",
            "Belge no",
            "Tutar",
            "Para birimi",
            "TL karşılığı",
            "Durum",
            "Açıklama"),
        table);
  }

  static String methodText(DocumentPaymentMethod method) {
    return switch (method) {
      case CASH -> "Nakit";
      case BANK -> "Banka";
      case CHECK -> "Çek";
      case NOTE -> "Senet";
      case CREDIT_CARD -> "Kredi kartı";
      case OTHER -> "Diğer";
    };
  }

  private static List<Object> row(Object... values) {
    List<Object> row = new ArrayList<>(values.length);
    for (Object value : values) {
      row.add(value);
    }
    return row;
  }

  private static BigDecimal[] zeros(int size) {
    BigDecimal[] sums = new BigDecimal[size];
    java.util.Arrays.fill(sums, BigDecimal.ZERO);
    return sums;
  }

  private static void add(BigDecimal[] sums, BigDecimal... values) {
    for (int i = 0; i < values.length; i++) {
      if (values[i] != null) {
        sums[i] = sums[i].add(values[i]);
      }
    }
  }
}
