package org.ece.blackrose.reporting.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Ana pano grafik verisi (D-27): tek uç, üç grafik. */
public final class DashboardChartsDtos {

  private DashboardChartsDtos() {}

  /** Aylık kâr-zarar noktası; {@code hasData} dönemde sefer olup olmadığını söyler. */
  @Schema(name = "DashboardChartsMonth")
  public record Month(String key, boolean hasData, BigDecimal revenueTl, BigDecimal marginTl) {}

  /** Müşteri gelir dilimi; {@code other} "Diğer" toplamıdır (etiket ön yüzde çevrilir). */
  @Schema(name = "DashboardChartsSlice")
  public record Slice(String label, BigDecimal revenueTl, boolean other) {}

  /**
   * Mali kısımlar ({@code months}, {@code customers}, {@code marginPercent}) {@code FINANCIAL_VIEW}
   * yoksa null; {@code fillPercent} mali değildir.
   */
  @Schema(name = "DashboardChartsResponse")
  public record DashboardChartsResponse(
      LocalDate from,
      LocalDate to,
      List<Month> months,
      List<Slice> customers,
      BigDecimal marginPercent,
      BigDecimal fillPercent) {}
}
