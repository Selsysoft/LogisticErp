package org.ece.blackrose.finance.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.AllExpenseRowResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.AllExpensesResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.CollectionPerformanceResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.CollectionPerformanceRowResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.ConsistencyReportResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.ConsistencyRuleResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.ConsistencySampleResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.ExpenseDistributionResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.ExpenseDistributionRowResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.IntercompanyReconciliationResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.IntercompanyReconciliationRowResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.PositionSummaryResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.PositionSummaryRowResponse;
import org.ece.blackrose.finance.web.FinanceReportDtos.BalanceSheetCurrencyResponse;
import org.ece.blackrose.finance.web.FinanceReportDtos.BalanceSheetResponse;
import org.ece.blackrose.finance.web.FinanceReportDtos.BalanceSheetWorkplaceResponse;
import org.ece.blackrose.finance.web.FinanceReportDtos.FxDifferenceReportResponse;
import org.ece.blackrose.finance.web.FinanceReportDtos.FxDifferenceRowResponse;
import org.ece.blackrose.finance.web.FinanceReportDtos.TreasuryFundResponse;
import org.ece.blackrose.finance.web.FinanceReportDtos.TreasuryInstrumentResponse;
import org.ece.blackrose.finance.web.FinanceReportDtos.TreasuryResponse;
import org.ece.blackrose.reporting.service.TableExporter.Table;

/**
 * P11-B7 raporlarının dışa aktarım tabloları. Tablo, ekranın yanıt nesnesinden kurulur; maskeli
 * alanlar (null) dosyada boş kalır.
 */
public final class FinanceAnalysisTables {

  private FinanceAnalysisTables() {}

  public static Table collectionPerformance(CollectionPerformanceResponse report) {
    List<List<Object>> rows = new ArrayList<>();
    for (CollectionPerformanceRowResponse r : report.rows()) {
      rows.add(
          row(
              r.accountCode(),
              r.accountName(),
              r.currency(),
              r.invoiced(),
              r.collected(),
              r.closingBalance(),
              r.avgTermDays(),
              r.avgCollectionDays(),
              r.avgDelayDays(),
              r.lateCount(),
              r.onTimePercent(),
              r.dso()));
    }
    return new Table(
        "Tahsilat performansı (DSO)",
        report.from() + " - " + report.to(),
        List.of(
            "Cari kodu",
            "Cari",
            "Para birimi",
            "Fatura",
            "Tahsilat",
            "Açık alacak",
            "Ort. vade (gün)",
            "Ort. tahsil (gün)",
            "Ort. gecikme (gün)",
            "Geciken",
            "Vadeye uyum %",
            "DSO"),
        rows);
  }

  public static Table position(PositionSummaryResponse report) {
    List<List<Object>> rows = new ArrayList<>();
    for (PositionSummaryRowResponse r : report.rows()) {
      rows.add(
          row(r.currency(), r.cash(), r.receivable(), r.payable(), r.net(), r.rate(), r.netTl()));
    }
    return new Table(
            "Döviz pozisyonu ve bakiye özeti",
            report.asOf().toString(),
            List.of("Para birimi", "Banka/kasa", "Alacak", "Borç", "Net", "Kur", "TL karşılığı"),
            rows)
        .withTotals(row("Toplam (TL)", null, null, null, null, null, report.netTlTotal()));
  }

  public static Table expenseDistribution(ExpenseDistributionResponse report) {
    List<List<Object>> rows = new ArrayList<>();
    for (ExpenseDistributionRowResponse r : report.rows()) {
      rows.add(
          row(
              r.itemCode(),
              r.itemName(),
              r.expenseTypeName(),
              r.companyName(),
              r.branchName(),
              r.netTl(),
              r.vatTl(),
              r.totalTl(),
              r.previousNetTl(),
              r.differenceTl(),
              r.revenueRatioPercent()));
    }
    return new Table(
        "Genel gider dağılımı",
        report.from() + " - " + report.to(),
        List.of(
            "Kalem kodu",
            "Kalem",
            "Gider türü",
            "Şirket",
            "Şube",
            "Net (TL)",
            "KDV (TL)",
            "Toplam (TL)",
            "Önceki dönem net",
            "Fark",
            "Ciroya oran %"),
        rows);
  }

  public static Table intercompany(IntercompanyReconciliationResponse report) {
    List<List<Object>> rows = new ArrayList<>();
    for (IntercompanyReconciliationRowResponse r : report.rows()) {
      rows.add(
          row(
              r.companyName(),
              r.counterpartyName(),
              r.currency(),
              r.companyBalance(),
              r.counterpartyBalance(),
              r.difference(),
              r.reconciled() ? "Mutabık" : "Fark var"));
    }
    return new Table(
        "Şirketler arası mutabakat",
        report.asOf().toString(),
        List.of(
            "Şirket",
            "Karşı şirket",
            "Para birimi",
            "Şirket bakiyesi",
            "Karşı şirket bakiyesi",
            "Fark",
            "Durum"),
        rows);
  }

  public static Table consistency(ConsistencyReportResponse report) {
    List<List<Object>> rows = new ArrayList<>();
    for (ConsistencyRuleResponse rule : report.rules()) {
      if (rule.samples().isEmpty()) {
        rows.add(row(rule.code(), rule.title(), rule.count(), null, null, null, null, null, null));
      }
      for (ConsistencySampleResponse s : rule.samples()) {
        rows.add(
            row(
                rule.code(),
                rule.title(),
                rule.count(),
                s.table(),
                s.id() == null ? null : s.id().toString(),
                s.sourceType(),
                s.sourceId() == null ? null : s.sourceId().toString(),
                s.date() == null ? null : s.date().toString(),
                s.amount()));
      }
    }
    return new Table(
            "Tutarlılık denetimi",
            "Toplam sorun: " + report.totalIssues(),
            List.of(
                "Kural",
                "Açıklama",
                "Adet",
                "Tablo",
                "Kayıt",
                "Kaynak türü",
                "Kaynak",
                "Tarih",
                "Tutar"),
            rows)
        .withTotals(row("Toplam", null, report.totalIssues(), null, null, null, null, null, null));
  }

  public static Table allExpenses(AllExpensesResponse report) {
    List<List<Object>> rows = new ArrayList<>();
    for (AllExpenseRowResponse r : report.rows()) {
      rows.add(
          row(
              r.date().toString(),
              r.source(),
              r.branchName(),
              r.category(),
              r.reference(),
              r.description(),
              r.currency(),
              r.netTl(),
              r.vatTl(),
              r.totalTl()));
    }
    return new Table(
            "Tüm masraflar",
            report.from() + " - " + report.to(),
            List.of(
                "Tarih",
                "Kaynak",
                "Şube",
                "Tür",
                "Referans",
                "Açıklama",
                "Para birimi",
                "Net (TL)",
                "KDV (TL)",
                "Toplam (TL)"),
            rows)
        .withTotals(
            row("Toplam", null, null, null, null, null, null, null, null, report.totalTl()));
  }

  /**
   * Finansal bilanço (R.56): iş yeri x para birimi satırı; TL karşılığı toplamları toplam
   * satırında. Para birimleri birbirine eklenmez; TL toplam yalnız kuru olandır.
   */
  public static Table balanceSheet(BalanceSheetResponse report) {
    List<List<Object>> rows = new ArrayList<>();
    for (BalanceSheetWorkplaceResponse w : report.workplaces()) {
      for (BalanceSheetCurrencyResponse c : w.currencies()) {
        rows.add(
            row(
                w.companyName(),
                w.branchName(),
                c.currency(),
                c.debt(),
                c.payment(),
                c.receivable(),
                c.collection(),
                c.bank(),
                c.cash(),
                c.receivedChecks(),
                c.receivedNotes(),
                c.issuedChecks(),
                c.issuedNotes(),
                c.accountReceivable(),
                c.accountPayable(),
                c.bankOverdraft(),
                c.fxAdjustment(),
                c.net(),
                c.tlAssets(),
                c.tlLiabilities()));
      }
    }
    String missing =
        report.missingRates().isEmpty()
            ? ""
            : " · Kuru olmayan: " + String.join(", ", report.missingRates());
    List<Object> totals = row("Toplam (TL)");
    while (totals.size() < 18) {
      totals.add(null);
    }
    totals.add(report.assetsTl());
    totals.add(report.liabilitiesTl());
    return new Table(
            "Finansal bilanço",
            report.asOf() + missing,
            List.of(
                "Şirket",
                "İş yeri",
                "Para birimi",
                "Borç",
                "Ödeme",
                "Alacak",
                "Tahsilat",
                "Banka",
                "Kasa",
                "Alınan çek",
                "Alınan senet",
                "Verilen çek",
                "Verilen senet",
                "Cari alacak",
                "Cari borç",
                "Banka eksi bakiye",
                "Kur farkı",
                "Net",
                "Varlık (TL)",
                "Yükümlülük (TL)"),
            rows)
        .withTotals(totals);
  }

  /** Kur farkı raporu satırları (ekranla aynı); para birimleri karışık olduğundan toplam yok. */
  public static Table fxDifferences(
      FxDifferenceReportResponse report, List<FxDifferenceRowResponse> rows) {
    List<List<Object>> table = new ArrayList<>();
    for (FxDifferenceRowResponse r : rows) {
      table.add(
          row(
              r.accountCode(),
              r.accountName(),
              r.documentNo(),
              r.transactionDate().toString(),
              r.currency(),
              r.amount(),
              r.transactionRate(),
              r.tlAmount(),
              r.currentRate(),
              r.currentTl(),
              r.difference(),
              r.effect() == null ? null : r.effect().name(),
              r.cut() == null ? null : r.cut().documentNo()));
    }
    return new Table(
        "Kur farkı",
        "Değerleme tarihi: " + report.valuationDate(),
        List.of(
            "Cari kodu",
            "Cari",
            "Belge no",
            "İşlem tarihi",
            "Para birimi",
            "Tutar",
            "İşlem kuru",
            "TL tutar",
            "Güncel kur",
            "Güncel TL",
            "Kur farkı (TL)",
            "Etki",
            "Kesim belgesi"),
        table);
  }

  /** Hızlı bakiye özeti (hazine): banka/kasa hesapları ve bekleyen çek/senetler tek tabloda. */
  public static Table treasury(TreasuryResponse report) {
    List<List<Object>> rows = new ArrayList<>();
    for (TreasuryFundResponse f : report.banks()) {
      rows.add(fundRow("Banka", f));
    }
    for (TreasuryFundResponse f : report.cashes()) {
      rows.add(fundRow("Kasa", f));
    }
    for (TreasuryInstrumentResponse i : report.pendingChecks()) {
      rows.add(instrumentRow("Çek", i));
    }
    for (TreasuryInstrumentResponse i : report.pendingBills()) {
      rows.add(instrumentRow("Senet", i));
    }
    return new Table(
            "Hızlı bakiye özeti",
            report.generatedAt().toString(),
            List.of(
                "Tür",
                "Kod / numara",
                "Ad / keşideci",
                "İş yeri",
                "Para birimi",
                "Bakiye / tutar",
                "30 gün giriş",
                "30 gün çıkış",
                "Vade"),
            rows)
        .withTotals(row("Toplam (TL)", null, null, null, null, report.netTl(), null, null, null));
  }

  private static List<Object> fundRow(String kind, TreasuryFundResponse f) {
    return row(
        kind,
        f.code(),
        f.name(),
        f.branchName(),
        f.currency(),
        f.balance(),
        f.in30(),
        f.out30(),
        null);
  }

  private static List<Object> instrumentRow(String kind, TreasuryInstrumentResponse i) {
    return row(
        kind,
        i.number(),
        i.drawerName(),
        null,
        i.currency(),
        i.amount(),
        null,
        null,
        i.dueDate() == null ? null : i.dueDate().toString());
  }

  private static List<Object> row(Object... values) {
    return new ArrayList<>(Arrays.asList(values));
  }
}
