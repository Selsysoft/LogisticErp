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

  private static List<Object> row(Object... values) {
    return new ArrayList<>(Arrays.asList(values));
  }
}
