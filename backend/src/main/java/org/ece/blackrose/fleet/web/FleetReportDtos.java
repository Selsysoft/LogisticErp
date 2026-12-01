package org.ece.blackrose.fleet.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * P8-B7: araç, yakıt ve bakım raporları (R.24, R.25, R.27, R.31, R.32, R.35, R.36, R.72). Tutarlar
 * (ayrıca belirtilmedikçe KDV hariç) TL'dir ve {@code FINANCIAL_VIEW} izni yoksa null döner; km ve
 * litre her zaman görünür.
 */
public final class FleetReportDtos {

  private FleetReportDtos() {}

  /** Tek uçtan dışa aktarılan raporlar. */
  @Schema(name = "FleetReportKind")
  public enum FleetReportKind {
    VEHICLE_PROFITABILITY,
    VEHICLE_LEDGER,
    DRIVER_LEDGER,
    INVENTORY,
    VEHICLE_TRIPS,
    FUEL_PURCHASES,
    FUEL_CONSUMPTION,
    MAINTENANCE_PLAN,
    MAINTENANCE_COSTS
  }

  /** R.27 envanter türü süzgeci. */
  @Schema(name = "FleetInventoryKind")
  public enum InventoryKind {
    ALL,
    VEHICLE,
    TRAILER,
    ASSET
  }

  /** R.35 bakım planı satırının durumu. */
  @Schema(name = "MaintenancePlanState")
  public enum PlanState {
    /** Sonraki bakım yapıldı, planlanan km ve tarih aşılmadı. */
    ON_TIME,
    /** Sonraki bakım yapıldı ama planlanan km ya da tarih aşıldı. */
    LATE,
    /** Sonraki bakım yapılmadı ve plan geçildi. */
    OVERDUE,
    /** Sonraki bakım yapılmadı, plan henüz geçilmedi. */
    OPEN
  }

  // ------------------------------------------------------------------------------- R.24

  /**
   * Aracın dönem geliri, gider türü sütunları ve net kârı. {@code fuelTl} yakıt + AdBlue; {@code
   * recoveredTl} sürücü/taşeron masraf payı (geri kazanım, Paket 16b): {@code expenseTl} = gider
   * sütunları − geri kazanım.
   */
  @Schema(name = "VehicleProfitRowResponse")
  public record VehicleProfitRowResponse(
      UUID vehicleId,
      String plate,
      String kind,
      int tripCount,
      BigDecimal totalKm,
      BigDecimal totalLiters,
      BigDecimal litersPer100Km,
      BigDecimal revenueTl,
      BigDecimal fuelTl,
      BigDecimal maintenanceTl,
      BigDecimal tyreTl,
      BigDecimal policyTl,
      BigDecimal fineTl,
      BigDecimal otherTl,
      BigDecimal expenseTl,
      BigDecimal netProfitTl,
      BigDecimal recoveredTl) {}

  /**
   * R.24 birleşik araç kârlılığı; {@code policyTl} poliçelerin gün oranıyla aylara dağılan payı.
   */
  @Schema(name = "VehicleProfitabilityReportResponse")
  public record VehicleProfitabilityReportResponse(
      LocalDate from,
      LocalDate to,
      List<VehicleProfitRowResponse> rows,
      int tripCount,
      BigDecimal totalKm,
      BigDecimal totalLiters,
      BigDecimal revenueTl,
      BigDecimal fuelTl,
      BigDecimal maintenanceTl,
      BigDecimal tyreTl,
      BigDecimal policyTl,
      BigDecimal fineTl,
      BigDecimal otherTl,
      BigDecimal expenseTl,
      BigDecimal netProfitTl,
      BigDecimal recoveredTl) {}

  // ------------------------------------------------------------------------------- R.27

  /** Envanter satırı: araç, dorse ya da demirbaş. */
  @Schema(name = "FleetInventoryRowResponse")
  public record FleetInventoryRowResponse(
      String category,
      UUID id,
      String code,
      String name,
      String type,
      String status,
      String ownership,
      UUID branchId,
      String branchName,
      long quantity,
      BigDecimal valueAmount,
      String currency,
      String holders) {}

  @Schema(name = "FleetInventoryReportResponse")
  public record FleetInventoryReportResponse(
      List<FleetInventoryRowResponse> rows, long vehicles, long trailers, long assets) {}

  // ------------------------------------------------------------------------------- R.72

  /** Araç × sürücü satırı; {@code driverId} boşsa sürücüsüz etaplar. */
  @Schema(name = "VehicleDriverTripRowResponse")
  public record VehicleDriverTripRowResponse(
      UUID vehicleId,
      String plate,
      UUID driverId,
      String driverName,
      int tripCount,
      BigDecimal km,
      BigDecimal liters,
      BigDecimal litersPer100Km,
      BigDecimal fuelTl,
      BigDecimal driverExpenseTl) {}

  /** Araca göre sefer özeti. */
  @Schema(name = "VehicleTripRowResponse")
  public record VehicleTripRowResponse(
      UUID vehicleId,
      String plate,
      int driverCount,
      int tripCount,
      BigDecimal km,
      BigDecimal liters,
      BigDecimal fuelTl,
      BigDecimal driverExpenseTl) {}

  @Schema(name = "VehicleTripsReportResponse")
  public record VehicleTripsReportResponse(
      LocalDate from,
      LocalDate to,
      List<VehicleTripRowResponse> vehicles,
      List<VehicleDriverTripRowResponse> rows) {}

  // ------------------------------------------------------------------------------- R.31

  /**
   * Yakıt alımı. {@code amountTl} fişteki (KDV dahil) tutarın TL karşılığıdır (cari hareketiyle
   * aynı), {@code netTl} KDV hariçtir (araç dökümüyle aynı).
   */
  @Schema(name = "FuelPurchaseRowResponse")
  public record FuelPurchaseRowResponse(
      UUID id,
      LocalDate date,
      UUID vehicleId,
      String plate,
      BigDecimal liters,
      BigDecimal amountTl,
      BigDecimal netTl,
      BigDecimal tlPerLiter,
      UUID stationId,
      String station,
      String paymentMethod,
      String receiptNo,
      BigDecimal odometerKm,
      boolean statementLine) {}

  /** İstasyon toplamı; {@code onAccountTl} istasyon carisine yazılan (veresiye) kısım. */
  @Schema(name = "FuelStationTotalResponse")
  public record FuelStationTotalResponse(
      UUID stationId,
      String station,
      int purchaseCount,
      BigDecimal liters,
      BigDecimal amountTl,
      BigDecimal onAccountTl) {}

  @Schema(name = "FuelPurchasesReportResponse")
  public record FuelPurchasesReportResponse(
      LocalDate from,
      LocalDate to,
      List<FuelPurchaseRowResponse> rows,
      List<FuelStationTotalResponse> stations,
      BigDecimal liters,
      BigDecimal amountTl,
      BigDecimal netTl,
      BigDecimal tlPerLiter) {}

  // ------------------------------------------------------------------------------- R.32

  /** Aracın dönem tüketimi ve fiyatı (yakıt paylaştırmasıyla aynı rakamlar). */
  @Schema(name = "FuelConsumptionRowResponse")
  public record FuelConsumptionRowResponse(
      UUID vehicleId,
      String plate,
      BigDecimal km,
      BigDecimal liters,
      BigDecimal litersPer100Km,
      BigDecimal amountTl,
      BigDecimal tlPerLiter,
      BigDecimal tlPerKm) {}

  /** Filo geneli aylık litre ve ortalama litre fiyatı (KDV hariç). */
  @Schema(name = "FuelPriceMonthResponse")
  public record FuelPriceMonthResponse(
      String month, BigDecimal liters, BigDecimal amountTl, BigDecimal tlPerLiter) {}

  @Schema(name = "FuelConsumptionReportResponse")
  public record FuelConsumptionReportResponse(
      LocalDate from,
      LocalDate to,
      List<FuelConsumptionRowResponse> rows,
      List<FuelPriceMonthResponse> months,
      BigDecimal km,
      BigDecimal liters,
      BigDecimal litersPer100Km,
      BigDecimal amountTl,
      BigDecimal tlPerLiter,
      BigDecimal tlPerKm) {}

  // ------------------------------------------------------------------------------- R.35

  /**
   * Periyodik bakım planı uyumu: bir bakım kaydının planladığı km/tarih ile sonraki bakımın gerçek
   * km/tarihi. {@code kmDelta}/{@code dayDelta} gerçek − plan (pozitif = geç).
   */
  @Schema(name = "MaintenancePlanRowResponse")
  public record MaintenancePlanRowResponse(
      UUID vehicleId,
      String plate,
      LocalDate serviceDate,
      BigDecimal serviceKm,
      BigDecimal plannedKm,
      LocalDate plannedDate,
      BigDecimal doneKm,
      LocalDate doneDate,
      BigDecimal kmDelta,
      Long dayDelta,
      PlanState state) {}

  @Schema(name = "MaintenancePlanReportResponse")
  public record MaintenancePlanReportResponse(
      LocalDate from,
      LocalDate to,
      List<MaintenancePlanRowResponse> rows,
      long onTime,
      long late,
      long overdue,
      long open,
      BigDecimal compliancePercent) {}

  // ------------------------------------------------------------------------------- R.36

  @Schema(name = "MaintenanceCostRowResponse")
  public record MaintenanceCostRowResponse(
      UUID id,
      LocalDate date,
      UUID vehicleId,
      String plate,
      String kind,
      String serviceName,
      String supplier,
      String description,
      BigDecimal odometerKm,
      String receiptNo,
      BigDecimal grossTl,
      BigDecimal netTl) {}

  @Schema(name = "MaintenanceCostsReportResponse")
  public record MaintenanceCostsReportResponse(
      LocalDate from,
      LocalDate to,
      List<MaintenanceCostRowResponse> rows,
      BigDecimal maintenanceTl,
      BigDecimal repairTl,
      BigDecimal tyreTl,
      BigDecimal netTl,
      BigDecimal grossTl) {}
}
