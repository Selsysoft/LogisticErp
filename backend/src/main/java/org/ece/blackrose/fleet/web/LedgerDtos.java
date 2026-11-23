package org.ece.blackrose.fleet.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.fleet.service.LedgerEntryType;

/**
 * P7-B3 (7.1, 7.2, 7.5, 7.6): araç ve sürücü dökümü. Tutarlar KDV hariç TL'dir ve {@code
 * FINANCIAL_VIEW} izni yoksa null döner; km ve litre her zaman görünür.
 */
public final class LedgerDtos {

  private LedgerDtos() {}

  /** Dökümün tek satırı; {@code type} satır türü, {@code expense} gider sayılıp sayılmadığı. */
  @Schema(name = "LedgerEntryResponse")
  public record LedgerEntryResponse(
      LocalDate date,
      LedgerEntryType type,
      boolean expense,
      UUID id,
      String reference,
      String description,
      UUID shipmentId,
      UUID vehicleId,
      String plate,
      UUID driverId,
      String driverName,
      BigDecimal km,
      BigDecimal liters,
      BigDecimal amountTl,
      String status) {}

  /**
   * Araç başlığı. {@code totalKm/totalLiters/litersPer100Km/fuelTlPerKm} yakıt paylaştırmasıyla
   * (P7-B2) aynı rakamlardır; {@code costPerKm} tüm giderlerin km başına TL'si; {@code netProfitTl}
   * = gelir − gider (gelir, çok araçlı seferde araçlar arasında eşit bölünür).
   */
  @Schema(name = "VehicleLedgerSummaryResponse")
  public record VehicleLedgerSummaryResponse(
      UUID vehicleId,
      String plate,
      LocalDate from,
      LocalDate to,
      BigDecimal totalKm,
      BigDecimal totalLiters,
      BigDecimal litersPer100Km,
      BigDecimal fuelTlPerKm,
      BigDecimal costPerKm,
      int tripCount,
      BigDecimal revenueTl,
      BigDecimal expenseTl,
      BigDecimal netProfitTl) {}

  /** Araç dökümü sayfası (en yeni kayıt önce). */
  @Schema(name = "VehicleLedgerResponse")
  public record VehicleLedgerResponse(
      VehicleLedgerSummaryResponse summary,
      List<LedgerEntryResponse> content,
      int page,
      int size,
      long totalElements,
      int totalPages) {}

  /** Araç × sürücü kırılımı satırı; {@code driverId} boşsa sürücüsüz etaplar. */
  @Schema(name = "VehicleDriverBreakdownResponse")
  public record VehicleDriverBreakdownResponse(
      UUID driverId,
      String driverName,
      int tripCount,
      BigDecimal km,
      BigDecimal liters,
      BigDecimal litersPer100Km,
      BigDecimal fuelAmountTl,
      BigDecimal driverExpenseTl) {}

  /**
   * Sürücü başlığı. {@code litersPer100Km} sürücünün son 12 aylık tüketim ortalamasıdır (P7-B2,
   * yalnız sefer payları); diğer rakamlar seçilen dönemdir.
   */
  @Schema(name = "DriverLedgerSummaryResponse")
  public record DriverLedgerSummaryResponse(
      UUID driverId,
      String driverName,
      LocalDate from,
      LocalDate to,
      int tripCount,
      BigDecimal totalKm,
      BigDecimal averageKmPerTrip,
      BigDecimal litersPer100Km,
      BigDecimal expenseTl,
      BigDecimal expensePerTripTl) {}

  /** Sürücü dökümü sayfası (en yeni kayıt önce). */
  @Schema(name = "DriverLedgerResponse")
  public record DriverLedgerResponse(
      DriverLedgerSummaryResponse summary,
      List<LedgerEntryResponse> content,
      int page,
      int size,
      long totalElements,
      int totalPages) {}
}
