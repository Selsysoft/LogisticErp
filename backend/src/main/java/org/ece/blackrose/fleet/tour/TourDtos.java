package org.ece.blackrose.fleet.tour;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.fleet.tour.TourTypes.EntitlementKind;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostAllocation;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostKind;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostPeriod;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostScope;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostSource;
import org.ece.blackrose.fleet.tour.TourTypes.TourStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;

/** Tur kartı ve sabit gider tanımı uçlarının istek/yanıtları (K12). */
public final class TourDtos {

  private TourDtos() {}

  static final String CURRENCY = "^[A-Z]{3}$";

  /**
   * Tur oluşturma/güncelleme. {@code displayCurrency} boşsa USD; {@code tankPrice} boşsa turdaki
   * yurt dışı yakıt alımlarının ağırlıklı fiyatı kullanılır ({@code tankPriceCurrency} boşsa
   * görüntü para birimi).
   */
  @Schema(name = "VehicleTourRequest")
  public record TourRequest(
      @NotNull UUID branchId,
      @NotNull UUID tractorId,
      UUID trailerId,
      UUID driverId,
      @NotNull LocalDate startDate,
      @NotNull LocalDate endDate,
      @Pattern(regexp = CURRENCY) String displayCurrency,
      @PositiveOrZero BigDecimal startTankLiters,
      @PositiveOrZero BigDecimal endTankLiters,
      @Positive BigDecimal tankPrice,
      @Pattern(regexp = CURRENCY) String tankPriceCurrency,
      @PositiveOrZero BigDecimal telemetryLiters,
      @PositiveOrZero BigDecimal telemetryKm,
      @PositiveOrZero BigDecimal reeferHours,
      @PositiveOrZero BigDecimal reeferDays,
      @PositiveOrZero BigDecimal reeferLitersPerUnit,
      @PositiveOrZero BigDecimal heaterLiters,
      @PositiveOrZero BigDecimal shortageToleranceLiters,
      @Size(max = 1000) String note,
      /** DA-22: seferden açılan turda aynı işlemde bağlanacak sefer (yalnız oluşturmada). */
      UUID shipmentId) {}

  /**
   * DA-22 seferden tur taslağı: tura bağlı olmayan seferin çekici/dorse/şoför ve tarihleri (araçlı
   * ilk etaptan; tarih etapların planından, yoksa seferin planından, İstanbul günü). Kalkış/varış
   * salt okunurdur (tura yazılmaz; tur güzergâhı seferlerinden okunur).
   */
  @Schema(name = "TourShipmentDraft")
  public record TourShipmentDraft(
      UUID shipmentId,
      String number,
      String origin,
      String destination,
      String customerName,
      ShipmentStatus status,
      UUID branchId,
      UUID tractorId,
      String tractorPlate,
      UUID trailerId,
      String trailerPlate,
      UUID driverId,
      String driverName,
      LocalDate startDate,
      LocalDate endDate) {}

  /**
   * Mali izni olmayana depo fiyatı, elle açık fiyatı ve {@code net} boş döner. {@code net} (K12b):
   * kapalı turda kapanış anlık görüntüsü, açık turda anlık hesap; {@code displayCurrency}
   * biriminde.
   */
  @Schema(name = "VehicleTourResponse")
  public record TourResponse(
      UUID id,
      String tourNo,
      UUID companyId,
      UUID branchId,
      UUID tractorId,
      String tractorPlate,
      UUID trailerId,
      String trailerPlate,
      UUID driverId,
      String driverName,
      LocalDate startDate,
      LocalDate endDate,
      String displayCurrency,
      BigDecimal startTankLiters,
      BigDecimal endTankLiters,
      BigDecimal tankPrice,
      String tankPriceCurrency,
      BigDecimal telemetryLiters,
      BigDecimal telemetryKm,
      BigDecimal reeferHours,
      BigDecimal reeferDays,
      BigDecimal reeferLitersPerUnit,
      BigDecimal heaterLiters,
      BigDecimal shortageToleranceLiters,
      BigDecimal shortageLitersManual,
      BigDecimal shortagePriceManual,
      String shortagePriceCurrency,
      TourStatus status,
      String note,
      UUID fuelDeductionId,
      int shipmentCount,
      BigDecimal net,
      Instant closedAt,
      String closedBy,
      String createdBy,
      Instant createdAt,
      String updatedBy,
      Instant updatedAt) {}

  @Schema(name = "VehicleTourShipmentsRequest")
  public record TourShipmentsRequest(@NotEmpty @Size(max = 20) List<@NotNull UUID> shipmentIds) {}

  /**
   * Bağlı ya da aday sefer; {@code tourId} seferin bağlı olduğu tur (aday listesinde başka tur).
   */
  @Schema(name = "VehicleTourShipmentResponse")
  public record TourShipmentResponse(
      UUID shipmentId,
      String number,
      String origin,
      String destination,
      UUID customerId,
      String customerName,
      LocalDate pickupDate,
      ShipmentStatus status,
      UUID tourId,
      String tourNo) {}

  @Schema(name = "VehicleTourEntitlementRequest")
  public record EntitlementRequest(
      @NotNull EntitlementKind kind,
      @NotNull @Valid Money money,
      LocalDate date,
      Boolean paidByCompany,
      @Size(max = 500) String note) {}

  /** {@code label}: türün ekran adı (T1 → "Sınır geçiş ücreti (T1)"). */
  @Schema(name = "VehicleTourEntitlementResponse")
  public record EntitlementResponse(
      UUID id,
      EntitlementKind kind,
      String label,
      BigDecimal amount,
      String currency,
      LocalDate date,
      boolean paidByCompany,
      String note) {}

  /**
   * Yakıt açığını şoföre kes (K12b). {@code liters}/{@code unitPrice}/{@code currency} elle açık
   * değerleridir, verilenler turda saklanır ({@code currency} boşsa görüntü para birimi). {@code
   * amount} verilirse o tutar (görüntü para biriminde) kesilir; verilmezse elle litre × elle fiyat
   * (eksik olan öneriden), elle değer yoksa hesaplanan açık.
   */
  @Schema(name = "VehicleTourFuelChargeRequest")
  public record FuelChargeRequest(
      @PositiveOrZero BigDecimal liters,
      @Positive BigDecimal unitPrice,
      @Pattern(regexp = CURRENCY) String currency,
      @Positive BigDecimal amount,
      @NotNull LocalDate date) {}

  @Schema(name = "VehicleTourFuelReverseRequest")
  public record FuelReverseRequest(@NotNull LocalDate date, @Size(max = 500) String reason) {}

  @Schema(name = "VehicleTourFuelChargeResponse")
  public record FuelChargeResponse(
      UUID tourId,
      UUID deductionId,
      BigDecimal amount,
      String currency,
      LocalDate date,
      String status) {}

  // --- sabit gider tanımı

  @Schema(name = "FixedCostRequest")
  public record FixedCostRequest(
      @NotNull FixedCostScope scope,
      UUID vehicleId,
      UUID driverId,
      UUID companyId,
      @NotNull FixedCostKind kind,
      @NotBlank @Size(max = 150) String label,
      @NotNull @Valid Money money,
      @NotNull FixedCostPeriod period,
      @NotNull LocalDate validFrom,
      LocalDate validTo) {}

  @Schema(name = "FixedCostResponse")
  public record FixedCostResponse(
      UUID id,
      FixedCostScope scope,
      UUID vehicleId,
      String vehiclePlate,
      UUID driverId,
      String driverName,
      UUID companyId,
      FixedCostKind kind,
      String label,
      BigDecimal amount,
      String currency,
      FixedCostPeriod period,
      LocalDate validFrom,
      LocalDate validTo,
      String updatedBy,
      Instant updatedAt,
      /** MANUAL ya da POLICY (poliçeden; salt okunur, DA-20b P1). */
      FixedCostSource source,
      UUID vehiclePolicyId) {}

  // --- araç-ay sabit gider mutabakatı (K12b)

  /**
   * Araç-ay sabit gider mutabakatı (14 §7). F: ayın sabit gideri (tanımın aylık karşılığı × ayda
   * geçerli gün ÷ ayın günü; TUR dönemli tanımda turlara yazılan), Y: turlara yazılan (pay ×
   * gün(tur ∩ ay) ÷ gün(tur)), fark = F − Y. Yalnız çekicinin araç tanımları, kiracı geneli
   * tanımlar (araç başına) ve varsayılan amortisman; dorse ve sürücü tanımları çekiciye
   * bağlanamadığı için dışarıda. Tutarlar {@code currency} biriminde; kur yoksa satır tutarı boş ve
   * uyarı.
   */
  @Schema(name = "FixedCostReconciliationResponse")
  public record FixedCostReconciliationResponse(
      String month,
      String currency,
      int monthDays,
      FixedCostAllocation allocation,
      List<FixedCostReconciliationRow> rows,
      BigDecimal fixedTotal,
      BigDecimal allocatedTotal,
      /** DA-22: tursuz seferlere dağıtılan ay kalanı toplamı. */
      BigDecimal shipmentAllocatedTotal,
      BigDecimal differenceTotal,
      List<String> warnings) {}

  @Schema(name = "FixedCostReconciliationRow")
  public record FixedCostReconciliationRow(
      UUID vehicleId,
      String plate,
      UUID companyId,
      int tourCount,
      int tourDays,
      int idleDays,
      BigDecimal utilizationPct,
      BigDecimal fixedCost,
      BigDecimal allocated,
      /** DA-22: ay kalanının tursuz seferlere gelir ağırlığıyla dağıtılan kısmı (sefer kârında). */
      BigDecimal shipmentAllocated,
      /** DA-22: ayın tursuz sefer sayısı. */
      int idleShipments,
      /** F − Y − tursuz seferlere; tursuz sefer yoksa boşta maliyet. */
      BigDecimal difference) {}

  /** Araç alış bilgisi (07 9.6 amortisman tabanı); üçü birlikte boşaltılabilir. */
  @Schema(name = "VehiclePurchaseRequest")
  public record VehiclePurchaseRequest(@Valid Money price, LocalDate purchaseDate) {}

  @Schema(name = "VehiclePurchaseResponse")
  public record VehiclePurchaseResponse(
      UUID vehicleId,
      BigDecimal price,
      String currency,
      LocalDate purchaseDate,
      BigDecimal monthlyDepreciation) {}
}
