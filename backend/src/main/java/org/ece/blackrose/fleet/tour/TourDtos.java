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
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostKind;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostPeriod;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostScope;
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
      @Size(max = 1000) String note) {}

  /** Mali izni olmayana depo fiyatı boş döner. */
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
      TourStatus status,
      String note,
      UUID fuelDeductionId,
      int shipmentCount,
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

  @Schema(name = "VehicleTourEntitlementResponse")
  public record EntitlementResponse(
      UUID id,
      EntitlementKind kind,
      BigDecimal amount,
      String currency,
      LocalDate date,
      boolean paidByCompany,
      String note) {}

  /** Yakıt açığını şoföre kes; tutar boşsa hesaplanan açık tutarı (görüntü para biriminde). */
  @Schema(name = "VehicleTourFuelChargeRequest")
  public record FuelChargeRequest(@Positive BigDecimal amount, @NotNull LocalDate date) {}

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
      Instant updatedAt) {}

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
