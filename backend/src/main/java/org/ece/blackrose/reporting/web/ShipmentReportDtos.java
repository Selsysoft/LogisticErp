package org.ece.blackrose.reporting.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.fleet.domain.FleetTypes.OperationStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;

/**
 * Sefer ve müşteri raporları (P8-B6; R.10, R.12, R.14, R.21, R.75, R.76, R.77, R.78, R.81). Mali
 * alanlar (gelir, gider, kâr, tahsilat tutarları) {@code FINANCIAL_VIEW} yoksa null'dır.
 */
public final class ShipmentReportDtos {

  private ShipmentReportDtos() {}

  /** Dışa aktarılabilen rapor türü. */
  @Schema(name = "TripReportKind")
  public enum TripReportKind {
    TRIPS,
    PROFIT_TONNAGE,
    PUNCTUALITY,
    QUOTE_CONVERSION,
    CUSTOMER_PROFITABILITY,
    TRANSIT_QUOTA,
    VEHICLE_DAILY,
    EXCEPTIONS,
    ORG_PROFITABILITY
  }

  /** R.12 kırılım ekseni. */
  @Schema(name = "TonnageGroup")
  public enum TonnageGroup {
    CUSTOMER,
    ROUTE,
    MONTH,
    VEHICLE,
    DRIVER,
    /** P9-B9: sefer tonajına göre sınıf (0-5, 5-10, 10-20, 20+ ton). */
    TONNAGE_CLASS,
    /** P9-B9: yükleme noktası (seferin çıkış yeri). */
    PICKUP_POINT,
    /** P9-B9: teslim noktası (seferin varış yeri). */
    DELIVERY_POINT
  }

  /** R.81 kırılım ekseni: şirket, şube (ZTO Şube) ya da iş yeri. */
  @Schema(name = "OrgProfitGroup")
  public enum OrgProfitGroup {
    COMPANY,
    BRANCH_GROUP,
    BRANCH
  }

  /** R.78 satır türü. */
  @Schema(name = "ExceptionKind")
  public enum ExceptionKind {
    UNPLANNED,
    CANCELLED
  }

  /** R.21 teklifin sonucu. */
  @Schema(name = "QuoteOutcome")
  public enum QuoteOutcome {
    CONVERTED,
    ACCEPTED,
    REJECTED,
    EXPIRED,
    OPEN
  }

  // --- R.10 sefer dökümü ---

  @Schema(name = "TripDumpRow")
  public record TripDumpRow(
      UUID shipmentId,
      String number,
      ShipmentStatus status,
      Instant plannedPickup,
      String customer,
      String vehicle,
      String trailer,
      String driver,
      String route,
      String cargo,
      BigDecimal tonnage,
      BigDecimal revenueTl,
      BigDecimal costTl,
      BigDecimal marginTl,
      /** R.15 (P9-B2): bekleme saati (mali değil). */
      BigDecimal waitingHours,
      /** Saat ücreti, bekleme tutarı, durak masrafları: {@code FINANCIAL_VIEW} yoksa boş. */
      BigDecimal waitingHourlyRate,
      BigDecimal waitingAmount,
      BigDecimal stopCharges,
      /** Bekleme ve durak masrafının para birimi (seferinki). */
      String currency) {}

  @Schema(name = "TripDumpReport")
  public record TripDumpReport(
      List<TripDumpRow> rows,
      BigDecimal tonnage,
      BigDecimal revenueTl,
      BigDecimal costTl,
      BigDecimal marginTl) {}

  // --- R.12 kırılımlı kârlılık ve tonaj ---

  @Schema(name = "ProfitTonnageRow")
  public record ProfitTonnageRow(
      String key,
      String label,
      long shipments,
      BigDecimal tonnage,
      BigDecimal revenueTl,
      BigDecimal costTl,
      BigDecimal marginTl,
      BigDecimal marginPercent,
      BigDecimal revenuePerTonTl,
      /** P9-B9: kırılımın etaplarına düşen yakıt (litre; mali değil), payın km'si ve L/km. */
      BigDecimal fuelLiters,
      BigDecimal fuelKm,
      BigDecimal fuelLitersPerKm) {}

  @Schema(name = "ProfitTonnageReport")
  public record ProfitTonnageReport(
      List<ProfitTonnageRow> rows,
      BigDecimal tonnage,
      BigDecimal revenueTl,
      BigDecimal costTl,
      BigDecimal marginTl,
      BigDecimal marginPercent,
      BigDecimal fuelLiters,
      BigDecimal fuelKm,
      BigDecimal fuelLitersPerKm) {}

  // --- P9-B9 müşteri sefer icmali ---

  /**
   * İcmal satırı: tutar faturalıda faturalı gelir, faturasızda tahmini gelir (TL); maskede null.
   */
  @Schema(name = "CustomerStatementRow")
  public record CustomerStatementRow(
      UUID shipmentId,
      String number,
      LocalDate date,
      String route,
      String plates,
      BigDecimal amountTl,
      boolean invoiced) {}

  @Schema(name = "CustomerStatement")
  public record CustomerStatement(
      UUID companyId,
      UUID accountId,
      String customer,
      LocalDate from,
      LocalDate to,
      List<CustomerStatementRow> rows,
      long invoicedCount,
      long uninvoicedCount,
      BigDecimal invoicedTl,
      BigDecimal uninvoicedTl,
      BigDecimal totalTl) {}

  // --- R.14 zamanında yükleme / teslim ---

  /** Gecikme dakikası: pozitif geç, negatif erken; ölçüm yoksa (henüz yüklenmedi) null. */
  @Schema(name = "PunctualityRow")
  public record PunctualityRow(
      UUID shipmentId,
      String number,
      ShipmentStatus status,
      String customer,
      String route,
      Instant plannedPickup,
      Instant actualPickup,
      Long pickupDelayMinutes,
      Instant plannedDelivery,
      Instant actualDelivery,
      Long deliveryDelayMinutes) {}

  @Schema(name = "PunctualityReport")
  public record PunctualityReport(
      List<PunctualityRow> rows,
      long pickupMeasured,
      long pickupOnTime,
      BigDecimal pickupOnTimePercent,
      long deliveryMeasured,
      long deliveryOnTime,
      BigDecimal deliveryOnTimePercent,
      BigDecimal averageDeliveryDelayMinutes) {}

  // --- R.21 teklif dönüşüm ---

  @Schema(name = "QuoteConversionRow")
  public record QuoteConversionRow(
      UUID quoteId,
      String number,
      int version,
      String customer,
      QuoteOutcome outcome,
      LocalDate validUntil,
      Instant createdAt,
      String currency,
      BigDecimal netAmount,
      String shipmentNumber) {}

  @Schema(name = "QuoteConversionReport")
  public record QuoteConversionReport(
      List<QuoteConversionRow> rows,
      long total,
      long converted,
      long accepted,
      long rejected,
      long expired,
      long open,
      BigDecimal conversionPercent) {}

  // --- R.75 müşteri kârlılığı ve tahsil davranışı ---

  @Schema(name = "CustomerProfitRow")
  public record CustomerProfitRow(
      UUID accountId,
      String customer,
      long shipments,
      BigDecimal revenueTl,
      BigDecimal costTl,
      BigDecimal marginTl,
      BigDecimal marginPercent,
      long invoices,
      BigDecimal invoicedTl,
      BigDecimal collectedTl,
      BigDecimal averageCollectionDays,
      BigDecimal averageDelayDays,
      long overdueInvoices,
      BigDecimal overdueTl) {}

  @Schema(name = "CustomerProfitReport")
  public record CustomerProfitReport(
      List<CustomerProfitRow> rows,
      BigDecimal revenueTl,
      BigDecimal costTl,
      BigDecimal marginTl,
      BigDecimal invoicedTl,
      BigDecimal overdueTl) {}

  // --- R.76 geçiş belgesi kotası ---

  @Schema(name = "TransitQuotaRow")
  public record TransitQuotaRow(
      UUID permitId,
      String number,
      String kind,
      String country,
      LocalDate validFrom,
      LocalDate validTo,
      int quota,
      long used,
      long remaining) {}

  /** {@code note}: satır yoksa açıklama. */
  @Schema(name = "TransitQuotaReport")
  public record TransitQuotaReport(List<TransitQuotaRow> rows, String note) {}

  // --- R.77 günlük araç durumu ---

  @Schema(name = "VehicleDailyRow")
  public record VehicleDailyRow(
      UUID vehicleId,
      String plate,
      OperationStatus status,
      String location,
      String note,
      Instant since,
      Instant expectedAt,
      String expectedPlace) {}

  @Schema(name = "VehicleDailyStatusCount")
  public record VehicleDailyStatusCount(OperationStatus status, long vehicles) {}

  @Schema(name = "VehicleDailyReport")
  public record VehicleDailyReport(
      List<VehicleDailyRow> rows, List<VehicleDailyStatusCount> counts, LocalDate date) {}

  // --- R.78 planlanmamış yük ve iptaller ---

  @Schema(name = "ShipmentExceptionRow")
  public record ShipmentExceptionRow(
      UUID shipmentId,
      String number,
      ExceptionKind kind,
      ShipmentStatus status,
      String customer,
      String route,
      Instant plannedPickup,
      String note,
      BigDecimal cancellationFeeTl,
      BigDecimal costTl) {}

  @Schema(name = "ShipmentExceptionReport")
  public record ShipmentExceptionReport(
      List<ShipmentExceptionRow> rows,
      long unplanned,
      long cancelled,
      BigDecimal cancellationFeeTl,
      BigDecimal costTl) {}

  // --- R.81 şirket / şube / iş yeri kârlılığı ---

  @Schema(name = "OrgProfitRow")
  public record OrgProfitRow(
      String key,
      String label,
      long shipments,
      BigDecimal tonnage,
      BigDecimal revenueTl,
      BigDecimal costTl,
      BigDecimal marginTl,
      BigDecimal marginPercent) {}

  @Schema(name = "OrgProfitReport")
  public record OrgProfitReport(
      List<OrgProfitRow> rows,
      BigDecimal revenueTl,
      BigDecimal costTl,
      BigDecimal marginTl,
      BigDecimal marginPercent) {}
}
