package org.ece.blackrose.reporting.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.finance.web.FinanceDtos.CurrencyTotal;

public final class ReportDtos {

  private ReportDtos() {}

  /** Kârlılığın gruplama eksenleri. */
  public enum ProfitGroup {
    SHIPMENT,
    CUSTOMER,
    ROUTE,
    VEHICLE,
    OWNERSHIP,
    /** P8-B5: etabın sürücüsü (taşeron etabı taşeron adıyla); km oranlı etap payı. */
    DRIVER
  }

  public enum ExportFormat {
    XLSX,
    PDF
  }

  public enum ExportReport {
    PROFITABILITY,
    DRIVERS,
    POSITION,
    FORECAST
  }

  public record ProfitRow(
      String key,
      String label,
      long shipments,
      BigDecimal revenueTl,
      BigDecimal costTl,
      BigDecimal marginTl,
      BigDecimal marginPercent,
      /** Gruptaki iptal edilmiş (iptal zararı) sefer sayısı (P4-B1a). */
      long cancelledShipments,
      /** P8-B5: kesilmiş faturalı gelir; {@code revenueTl} = faturalı + tahmini. */
      BigDecimal billedRevenueTl,
      /** P8-B5: faturası kesilmemiş seferlerin tahmini geliri. */
      BigDecimal estimatedRevenueTl,
      /**
       * P8-B5: araç kırılımında dönem aylarına düşen poliçe/MTV payı (P7-B6); kâra dahil. Diğer
       * kırılımlarda 0.
       */
      BigDecimal policyCostTl,
      /** P8-B5: araç kırılımında etaplarda kullanılan dorse plakaları (virgülle); yoksa boş. */
      String trailerPlates) {}

  public record ProfitReport(
      List<ProfitRow> rows,
      long totalElements,
      BigDecimal revenueTl,
      BigDecimal costTl,
      BigDecimal marginTl,
      BigDecimal marginPercent,
      BigDecimal billedRevenueTl,
      BigDecimal estimatedRevenueTl,
      BigDecimal policyCostTl) {}

  /**
   * Yalnız sistemin gerçekten ölçtüğü göstergeler. Boş km, bekleme süresi ve eksiksiz teslim için
   * veri tutulmadığından burada yoktur.
   */
  public record KpiReport(
      long shipments,
      long cancelled,
      long delivered,
      long onTime,
      BigDecimal onTimePercent,
      BigDecimal averageFreightTl,
      BigDecimal averageFillPercent) {}

  public record DriverRow(
      String driverId,
      String driverName,
      long shipments,
      long delivered,
      long onTime,
      BigDecimal onTimePercent) {}

  public record ForecastRow(
      LocalDate weekStart,
      boolean overdue,
      String currency,
      BigDecimal inflow,
      BigDecimal outflow,
      BigDecimal net) {}

  /**
   * Döviz pozisyonu satırı. 12.8: {@code companyId} şirket kırılımında ({@code byCompany}) satırın
   * şirketi, şirket seçiliyse o şirket; konsolide satırda boş.
   */
  public record PositionRow(
      String currency,
      UUID companyId,
      BigDecimal cash,
      BigDecimal receivable,
      BigDecimal payable,
      BigDecimal net) {}

  public record SettlementPerformanceRow(
      String currency, BigDecimal collected, BigDecimal paid, long collections, long payments) {}

  public record OperationsWidget(KpiReport lastThirtyDays, long inTransit, long waitingInvoice) {}

  public record FinanceWidget(
      List<CurrencyTotal> overdue,
      List<CurrencyTotal> dueThisWeek,
      long pendingApproval,
      List<PositionRow> position) {}

  public record FleetWidget(long overdueReminders, long upcomingReminders) {}

  public record CustomsWidget(long openTransits, long overdueTransits) {}

  /** Yetkisi olmayan bölüm boş döner; veri sunucudan hiç çıkmaz. */
  @Schema(name = "ReportDashboardResponse")
  public record DashboardResponse(
      OperationsWidget operations,
      FinanceWidget finance,
      FleetWidget fleet,
      CustomsWidget customs) {}
}
