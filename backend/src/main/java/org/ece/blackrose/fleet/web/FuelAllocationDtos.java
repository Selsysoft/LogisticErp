package org.ece.blackrose.fleet.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * P7-B2 (7.2, 7.3, 7.4, 7.7): depo → sefer yakıt paylaştırması. Tutarlar KDV hariç TL'dir ve {@code
 * FINANCIAL_VIEW} izni yoksa null döner; litre ve km her zaman görünür.
 */
public final class FuelAllocationDtos {

  private FuelAllocationDtos() {}

  /** Aracın dönem içinde kapanan depoları, sefer satırları ve özet. */
  @Schema(name = "FuelAllocationResponse")
  public record FuelAllocationResponse(
      UUID vehicleId,
      LocalDate from,
      LocalDate to,
      FuelAllocationSummaryResponse summary,
      List<FuelTankResponse> tanks,
      List<FuelTripResponse> trips) {}

  /** Araç toplamı = sefer + sefer dışı (litre, km, tutar). */
  @Schema(name = "FuelAllocationSummaryResponse")
  public record FuelAllocationSummaryResponse(
      BigDecimal totalKm,
      BigDecimal tripKm,
      BigDecimal nonTripKm,
      BigDecimal totalLiters,
      BigDecimal tripLiters,
      BigDecimal nonTripLiters,
      BigDecimal litersPer100Km,
      BigDecimal tripLitersPer100Km,
      BigDecimal totalAmountTl,
      BigDecimal tripAmountTl,
      BigDecimal nonTripAmountTl,
      BigDecimal averageTlPerLiter,
      BigDecimal tlPerKm) {}

  /** İki tam dolum arası depo; {@code closingExpenseId} depoyu kapatan tam dolum. */
  @Schema(name = "FuelTankResponse")
  public record FuelTankResponse(
      UUID closingExpenseId,
      LocalDate startDate,
      LocalDate endDate,
      BigDecimal startKm,
      BigDecimal endKm,
      BigDecimal km,
      BigDecimal liters,
      BigDecimal amountTl,
      List<FuelTankShareResponse> shares) {}

  /** Deponun bir payı; {@code legId} boşsa sefer dışı pay (araçta kalır). */
  @Schema(name = "FuelTankShareResponse")
  public record FuelTankShareResponse(
      UUID legId,
      UUID shipmentId,
      String shipmentNumber,
      UUID driverId,
      String driverName,
      BigDecimal km,
      BigDecimal liters,
      BigDecimal amountTl) {}

  /**
   * Aracın sefer (etap) satırı: depolardan aldığı paylar toplamı; {@code driverLitersPer100Km}
   * sürücünün bu araçtaki dönem ortalaması.
   */
  @Schema(name = "FuelTripResponse")
  public record FuelTripResponse(
      UUID legId,
      UUID shipmentId,
      String shipmentNumber,
      Instant plannedStart,
      UUID driverId,
      String driverName,
      BigDecimal km,
      BigDecimal liters,
      BigDecimal amountTl,
      BigDecimal litersPer100Km,
      BigDecimal tlPerKm,
      BigDecimal driverLitersPer100Km) {}
}
