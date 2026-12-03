package org.ece.blackrose.fleet.tour;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.fleet.tour.TourTypes.TourStatus;

/**
 * "Sefer Hesabı" yanıtı (K12; 14 §5.8). Tüm {@code amount} alanları turun görüntü para birimindedir
 * ({@code displayCurrency}); {@code originalAmount}/{@code originalCurrency} kalemin kendi
 * tutarıdır. Mali izni olmayana tutarlar boş döner; litre alanları görünür.
 */
public final class TourSheetDtos {

  private TourSheetDtos() {}

  @Schema(name = "TourSheetResponse")
  public record TourSheetResponse(
      UUID tourId,
      String tourNo,
      TourStatus status,
      String displayCurrency,
      LocalDate startDate,
      LocalDate endDate,
      String tractorPlate,
      String trailerPlate,
      String driverName,
      List<TourSheetIncome> inputs,
      BigDecimal inputsTotal,
      List<TourSheetOutput> outputs,
      BigDecimal outputsTotal,
      BigDecimal outputsRecovered,
      List<TourSheetFuelLine> fuelCard,
      BigDecimal fuelCardLiters,
      BigDecimal fuelCardTotal,
      TourSheetTank tank,
      TourSheetFuelCheck fuelCheck,
      List<TourSheetFixedShare> fixedShares,
      BigDecimal fixedTotal,
      List<TourSheetPayableLine> payable,
      BigDecimal payableTotal,
      BigDecimal net,
      List<TourSheetWarning> warnings,
      /** Sabit pay yöntemi (TOUR_MONTHLY, DAILY_PRORATA); anlık görüntüden okunduysa boş. */
      String fixedAllocation,
      /** DAILY_PRORATA'da dinlenme günleri dahil tur günü. */
      Integer allocationDays,
      /** Kapalı turun sabit payları kapanış anlık görüntüsünden. */
      boolean fixedFromSnapshot) {}

  /** Girdi: turun seferinin geliri (ProfitBasis faturalı + tahmini, TL'den çevrilmiş). */
  @Schema(name = "TourSheetIncome")
  public record TourSheetIncome(
      UUID shipmentId,
      String number,
      String route,
      String customerName,
      LocalDate date,
      BigDecimal originalAmount,
      String originalCurrency,
      boolean invoiced,
      BigDecimal amount) {}

  /**
   * Çıktı (şoför hak edişi). {@code source}: DRIVER_EXPENSE, PER_DIEM ya da ENTITLEMENT. Müşteri ve
   * şoför (taşeron) payı kârdan düşmez; {@code paidByCompany} kalem şoföre ödenecekten düşer.
   */
  @Schema(name = "TourSheetOutput")
  public record TourSheetOutput(
      String source,
      UUID sourceId,
      String kind,
      String description,
      LocalDate date,
      BigDecimal originalAmount,
      String originalCurrency,
      BigDecimal amount,
      BigDecimal customerShare,
      BigDecimal driverShare,
      boolean paidByCompany) {}

  /** Mazot kartı satırı; {@code kind}: FUEL, ADBLUE ya da SHIP. Yurt dışı = TL dışı para birimi. */
  @Schema(name = "TourSheetFuelLine")
  public record TourSheetFuelLine(
      UUID sourceId,
      String kind,
      LocalDate date,
      String station,
      boolean abroad,
      BigDecimal liters,
      BigDecimal originalAmount,
      String originalCurrency,
      BigDecimal amount,
      BigDecimal unitPrice,
      boolean paidByDriver) {}

  /** {@code priceSource}: MANUAL, WEIGHTED_ABROAD, LAST_ABROAD ya da null (fiyat yok). */
  @Schema(name = "TourSheetTank")
  public record TourSheetTank(
      BigDecimal startLiters,
      BigDecimal endLiters,
      BigDecimal price,
      String priceSource,
      BigDecimal adjustment) {}

  /**
   * {@code shortageLiters}/{@code shortagePrice}: sistemin hesapladığı açık (öneri; fiyat turdaki
   * en yüksek yurt dışı litre fiyatı, yoksa depo fiyatı) ve {@code suggestedAmount} tutarı. Elle
   * değer varsa ({@code manual}) {@code shortageAmount} elle litre × elle fiyat (eksik olan
   * öneriden; fiyat tur bitiş kuruyla görüntü para birimine, {@code manualPriceDisplay}). Tolerans
   * yalnız bilgidir.
   */
  @Schema(name = "TourSheetFuelCheck")
  public record TourSheetFuelCheck(
      BigDecimal purchased,
      BigDecimal consumed,
      BigDecimal telemetryLiters,
      BigDecimal reeferLiters,
      BigDecimal heaterLiters,
      BigDecimal expected,
      BigDecimal toleranceLiters,
      BigDecimal shortageLiters,
      BigDecimal shortagePrice,
      BigDecimal shortageAmount,
      BigDecimal litersPer100Km,
      UUID chargedDeductionId,
      BigDecimal chargedAmount,
      BigDecimal suggestedAmount,
      boolean manual,
      BigDecimal manualLiters,
      BigDecimal manualPrice,
      String manualPriceCurrency,
      BigDecimal manualPriceDisplay) {}

  /**
   * {@code definitionId} boşsa varsayılan amortisman (alış ÷ 60). {@code days}: DAILY_PRORATA'da
   * tanımın pay aldığı gün; aylık payda boş.
   */
  @Schema(name = "TourSheetFixedShare")
  public record TourSheetFixedShare(
      UUID definitionId,
      String kind,
      String label,
      String period,
      BigDecimal originalAmount,
      String originalCurrency,
      BigDecimal amount,
      Integer days) {}

  /**
   * Şoför ödenecek satırı: {@code direction} ENTITLEMENT (hak ediş, +) ya da DEDUCTION (kesinti,
   * −); {@code kind}: DRIVER_EXPENSE, PER_DIEM, ENTITLEMENT türü, DRIVER_PAID_FUEL, ADVANCE,
   * INSTALLMENT, PAYMENT, DEDUCTION, PER_DIEM_PAID, FUEL_SHORTAGE (öneri ise {@code proposed}).
   */
  @Schema(name = "TourSheetPayableLine")
  public record TourSheetPayableLine(
      String direction,
      String kind,
      UUID sourceId,
      String description,
      LocalDate date,
      BigDecimal originalAmount,
      String originalCurrency,
      BigDecimal amount,
      boolean proposed) {}

  @Schema(name = "TourSheetWarning")
  public record TourSheetWarning(String code, String message) {}
}
