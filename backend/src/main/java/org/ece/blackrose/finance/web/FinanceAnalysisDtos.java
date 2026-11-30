package org.ece.blackrose.finance.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * P11-B7 finans analiz raporları (R.51, R.56, R.58, R.59, R.88, birleşik "Tüm masraflar"). Tüm
 * rakamlar defter ve kaynak belgelerden okunur (saklı bakiye yok); para alanları {@code
 * FINANCIAL_VIEW} yoksa sunucuda null'dur. Şema adları benzersizdir (SchemaNameUniquenessTest).
 */
public final class FinanceAnalysisDtos {

  private FinanceAnalysisDtos() {}

  /** Dışa aktarım ucunun rapor kimlikleri. */
  @Schema(name = "FinanceAnalysisReportKind")
  public enum FinanceAnalysisReport {
    COLLECTION_PERFORMANCE,
    POSITION,
    EXPENSE_DISTRIBUTION,
    INTERCOMPANY,
    CONSISTENCY,
    ALL_EXPENSES,
    BALANCE_SHEET,
    FX_DIFFERENCES,
    TREASURY
  }

  // --- R.51 tahsilat performansı / DSO

  /** {@code days} dönem gün sayısıdır (DSO çarpanı; uçlar dahil). */
  @Schema(name = "CollectionPerformanceResponse")
  public record CollectionPerformanceResponse(
      LocalDate from, LocalDate to, int days, List<CollectionPerformanceRowResponse> rows) {}

  /**
   * Müşteri × para birimi. Gün ölçüleri faturaya eşleşen tahsilat tutarıyla ağırlıklıdır
   * (eşleşmesiz tahsilat gün ölçüsüne girmez); {@code dso} = dönem sonu açık alacak ÷ dönem
   * faturası × gün.
   */
  @Schema(name = "CollectionPerformanceRowResponse")
  public record CollectionPerformanceRowResponse(
      UUID accountId,
      String accountCode,
      String accountName,
      String currency,
      BigDecimal invoiced,
      BigDecimal collected,
      BigDecimal closingBalance,
      BigDecimal matchedAmount,
      BigDecimal avgTermDays,
      BigDecimal avgCollectionDays,
      BigDecimal avgDelayDays,
      long lateCount,
      BigDecimal onTimePercent,
      BigDecimal dso) {}

  // --- R.56 döviz pozisyonu ve hızlı bakiye özeti

  @Schema(name = "PositionSummaryResponse")
  public record PositionSummaryResponse(
      LocalDate asOf,
      LocalDate rateDate,
      List<PositionSummaryRowResponse> rows,
      BigDecimal netTlTotal,
      boolean missingRate) {}

  /** Para birimi başına banka/kasa, brüt alacak/borç, net ve TL karşılığı (kur yoksa null). */
  @Schema(name = "PositionSummaryRowResponse")
  public record PositionSummaryRowResponse(
      String currency,
      BigDecimal cash,
      BigDecimal receivable,
      BigDecimal payable,
      BigDecimal net,
      BigDecimal rate,
      BigDecimal netTl) {}

  // --- R.58 genel gider dağılımı

  @Schema(name = "ExpenseDistributionResponse")
  public record ExpenseDistributionResponse(
      LocalDate from,
      LocalDate to,
      LocalDate previousFrom,
      LocalDate previousTo,
      BigDecimal revenueTl,
      List<ExpenseDistributionRowResponse> rows) {}

  /** Kalem × şirket × şube; tutarlar TL (KDV hariç net, KDV, toplam). */
  @Schema(name = "ExpenseDistributionRowResponse")
  public record ExpenseDistributionRowResponse(
      UUID expenseItemId,
      String itemCode,
      String itemName,
      String expenseTypeName,
      UUID companyId,
      String companyName,
      UUID branchId,
      String branchName,
      BigDecimal netTl,
      BigDecimal vatTl,
      BigDecimal totalTl,
      BigDecimal previousNetTl,
      BigDecimal differenceTl,
      BigDecimal revenueRatioPercent) {}

  // --- R.59 şirketler arası mutabakat

  @Schema(name = "IntercompanyReconciliationResponse")
  public record IntercompanyReconciliationResponse(
      LocalDate asOf, List<IntercompanyReconciliationRowResponse> rows) {}

  /**
   * Şirket çifti × para birimi. {@code companyBalance} şirketin defterindeki karşı şirket carisi
   * (borç − alacak; artı = alacaklı), {@code counterpartyBalance} karşı şirketin defterindeki
   * aynası; mutabakatta toplamları sıfırdır ({@code difference}).
   */
  @Schema(name = "IntercompanyReconciliationRowResponse")
  public record IntercompanyReconciliationRowResponse(
      UUID companyId,
      String companyName,
      UUID counterpartyId,
      String counterpartyName,
      String currency,
      BigDecimal companyBalance,
      BigDecimal counterpartyBalance,
      BigDecimal difference,
      boolean reconciled) {}

  // --- R.88 tutarlılık denetimi

  @Schema(name = "ConsistencyReportResponse")
  public record ConsistencyReportResponse(
      long totalIssues, int sampleLimit, List<ConsistencyRuleResponse> rules) {}

  @Schema(name = "ConsistencyRuleResponse")
  public record ConsistencyRuleResponse(
      String code, String title, long count, List<ConsistencySampleResponse> samples) {}

  /** Örnek satır: tablo ve kimlik, kaynak türü/kimliği, şirket, tarih, tutar. */
  @Schema(name = "ConsistencySampleResponse")
  public record ConsistencySampleResponse(
      String table,
      UUID id,
      String sourceType,
      UUID sourceId,
      UUID companyId,
      LocalDate date,
      BigDecimal amount,
      String currency) {}

  // --- birleşik "Tüm masraflar"

  @Schema(name = "AllExpensesResponse")
  public record AllExpensesResponse(
      LocalDate from, LocalDate to, List<AllExpenseRowResponse> rows, BigDecimal totalTl) {}

  /**
   * {@code source}: TRIP_COST, EXPENSE, VEHICLE_EXPENSE ya da POLICY_SHARE (poliçe ödemesinin dönem
   * ayına düşen payı; ödemenin araç gideri satırı yerine). {@code link} kaynağın ön yüz yolu.
   */
  @Schema(name = "AllExpenseRowResponse")
  public record AllExpenseRowResponse(
      String source,
      UUID id,
      LocalDate date,
      UUID companyId,
      UUID branchId,
      String branchName,
      String category,
      String reference,
      String description,
      String currency,
      BigDecimal netTl,
      BigDecimal vatTl,
      BigDecimal totalTl,
      String link) {}
}
