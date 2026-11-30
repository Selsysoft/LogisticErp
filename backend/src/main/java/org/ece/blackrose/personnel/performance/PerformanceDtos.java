package org.ece.blackrose.personnel.performance;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Maaş performansı raporu (P11-B3, R.41, 9.5). */
public final class PerformanceDtos {

  private PerformanceDtos() {}

  /**
   * Sürücü satırı. Sefer/km/ciro/kâr ProfitBasis tabanıdır (etap payı km oranında; harcırah giderin
   * içindedir). {@code salaryTl} resmi + elden tahakkuk, {@code bonusTl} prim, {@code perDiemTl}
   * harcırah (dönemde cariye yazılanlar, TL karşılığı dönem sonu kuruyla). Ciro/kâr FINANCIAL_VIEW,
   * ücret alanları PAYROLL_VIEW yoksa null; oranlar ilgili iki taraf da görünürse dolu. {@code
   * revenueIncomplete}: en az bir seferin kuru yok (ciro eksik); {@code payIncomplete}: en az bir
   * ücret satırının kuru yok.
   */
  @Schema(name = "PersonnelPerformanceRow")
  public record PerformanceRow(
      UUID driverId,
      UUID personnelId,
      String fullName,
      long trips,
      BigDecimal km,
      BigDecimal revenueTl,
      BigDecimal marginTl,
      BigDecimal salaryTl,
      BigDecimal bonusTl,
      BigDecimal perDiemTl,
      BigDecimal totalPayTl,
      BigDecimal payPerTripTl,
      BigDecimal payPerKmTl,
      BigDecimal payPercentOfRevenue,
      boolean revenueIncomplete,
      boolean payIncomplete) {}

  /** Toplam satırı (aynı maske kuralları). */
  @Schema(name = "PersonnelPerformanceTotals")
  public record PerformanceTotals(
      long trips,
      BigDecimal km,
      BigDecimal revenueTl,
      BigDecimal marginTl,
      BigDecimal salaryTl,
      BigDecimal bonusTl,
      BigDecimal perDiemTl,
      BigDecimal totalPayTl,
      BigDecimal payPercentOfRevenue) {}

  @Schema(name = "PersonnelPerformanceReport")
  public record PerformanceReport(
      LocalDate from, LocalDate to, List<PerformanceRow> rows, PerformanceTotals totals) {}
}
