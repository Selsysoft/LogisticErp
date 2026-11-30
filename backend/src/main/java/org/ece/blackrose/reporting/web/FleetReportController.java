package org.ece.blackrose.reporting.web;

import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.fleet.service.FleetReportService;
import org.ece.blackrose.fleet.service.FleetReportService.FleetReportFilter;
import org.ece.blackrose.fleet.web.FleetReportDtos.FleetInventoryReportResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.FleetReportKind;
import org.ece.blackrose.fleet.web.FleetReportDtos.FuelConsumptionReportResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.FuelPurchasesReportResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.InventoryKind;
import org.ece.blackrose.fleet.web.FleetReportDtos.MaintenanceCostsReportResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.MaintenancePlanReportResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.VehicleProfitabilityReportResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.VehicleTripsReportResponse;
import org.ece.blackrose.fleet.web.LedgerDtos.VehicleLedgerResponse;
import org.ece.blackrose.reporting.service.ExportBranding;
import org.ece.blackrose.reporting.service.FleetReportTables;
import org.ece.blackrose.reporting.service.TableDownload;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Araç, yakıt ve bakım raporları (P8-B7: R.24, R.25, R.27, R.31, R.32, R.35, R.36, R.72). Her rapor
 * {@code REPORT_VIEW} + {@code FLEET_VIEW} ister; tutarlar ayrıca {@code FINANCIAL_VIEW}'e bağlıdır
 * (sunucuda null). Tek dışa aktarım ucu (xlsx, csv, pdf) tüm satırları verir.
 */
@RestController
@RequestMapping("/api/v1/reports/fleet")
public class FleetReportController {

  private static final String VIEW = "hasAuthority('REPORT_VIEW') and hasAuthority('FLEET_VIEW')";
  private static final int DEFAULT_DAYS = 30;

  private final FleetReportService reports;
  private final TenantClock clock;
  private final ExportBranding branding;

  public FleetReportController(
      FleetReportService reports, TenantClock clock, ExportBranding branding) {
    this.reports = reports;
    this.clock = clock;
    this.branding = branding;
  }

  @GetMapping("/vehicle-profitability")
  @PreAuthorize(VIEW)
  VehicleProfitabilityReportResponse vehicleProfitability(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID vehicleId) {
    return reports.profitability(filter(from, to, companyId, branchId, vehicleId, null));
  }

  @GetMapping("/vehicle-ledger")
  @PreAuthorize(VIEW)
  VehicleLedgerResponse vehicleLedger(
      @RequestParam UUID vehicleId,
      @RequestParam(required = false) String type,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    return reports.vehicleLedger(vehicleId, type, filter(from, to, null, null, vehicleId, null));
  }

  @GetMapping("/inventory")
  @PreAuthorize(VIEW)
  FleetInventoryReportResponse inventory(
      @RequestParam(required = false) InventoryKind kind,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId) {
    return reports.inventory(filter(null, null, companyId, branchId, null, null), kind);
  }

  @GetMapping("/vehicle-trips")
  @PreAuthorize(VIEW)
  VehicleTripsReportResponse vehicleTrips(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID vehicleId) {
    return reports.vehicleTrips(filter(from, to, companyId, branchId, vehicleId, null));
  }

  @GetMapping("/fuel-purchases")
  @PreAuthorize(VIEW)
  FuelPurchasesReportResponse fuelPurchases(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID vehicleId,
      @RequestParam(required = false) UUID stationId) {
    return reports.fuelPurchases(filter(from, to, companyId, branchId, vehicleId, stationId));
  }

  @GetMapping("/fuel-consumption")
  @PreAuthorize(VIEW)
  FuelConsumptionReportResponse fuelConsumption(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID vehicleId) {
    return reports.fuelConsumption(filter(from, to, companyId, branchId, vehicleId, null));
  }

  @GetMapping("/maintenance-plan")
  @PreAuthorize(VIEW)
  MaintenancePlanReportResponse maintenancePlan(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID vehicleId) {
    return reports.maintenancePlan(filter(from, to, companyId, branchId, vehicleId, null));
  }

  @GetMapping("/maintenance-costs")
  @PreAuthorize(VIEW)
  MaintenanceCostsReportResponse maintenanceCosts(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID vehicleId) {
    return reports.maintenanceCosts(filter(from, to, companyId, branchId, vehicleId, null));
  }

  /**
   * Tüm raporlar için tek dışa aktarım ucu; araç dökümü {@code vehicleId}, sürücü dökümü {@code
   * driverId} ister.
   */
  @GetMapping("/export")
  @PreAuthorize(VIEW)
  ResponseEntity<byte[]> export(
      @RequestParam FleetReportKind report,
      @RequestParam String format,
      @RequestParam(required = false) InventoryKind kind,
      @RequestParam(required = false) String type,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID vehicleId,
      @RequestParam(required = false) UUID driverId,
      @RequestParam(required = false) UUID stationId) {
    TableDownload.requireFormat(format);
    FleetReportFilter filter = filter(from, to, companyId, branchId, vehicleId, stationId);
    String subtitle = filter.from() + " - " + filter.to();
    boolean money = FinancialMask.visible();
    Table table =
        switch (report) {
          case VEHICLE_PROFITABILITY ->
              FleetReportTables.profitability(reports.profitability(filter), subtitle, money);
          case VEHICLE_LEDGER ->
              FleetReportTables.ledger(
                  reports.vehicleLedger(requireVehicle(vehicleId), type, filter), subtitle, money);
          case DRIVER_LEDGER ->
              FleetReportTables.driverLedger(
                  reports.driverLedger(driverId, type, filter), subtitle, money);
          case INVENTORY -> FleetReportTables.inventory(reports.inventory(filter, kind), money);
          case VEHICLE_TRIPS -> FleetReportTables.vehicleTrips(reports.vehicleTrips(filter), money);
          case FUEL_PURCHASES ->
              FleetReportTables.fuelPurchases(reports.fuelPurchases(filter), money);
          case FUEL_CONSUMPTION ->
              FleetReportTables.fuelConsumption(reports.fuelConsumption(filter), money);
          case MAINTENANCE_PLAN ->
              FleetReportTables.maintenancePlan(reports.maintenancePlan(filter));
          case MAINTENANCE_COSTS ->
              FleetReportTables.maintenanceCosts(reports.maintenanceCosts(filter), money);
        };
    TableDownload.requireWithinLimit(table.rows().size());
    return TableDownload.respond(
        branding.brand(
            table,
            companyId,
            ExportBranding.summary("Başlangıç", filter.from(), "Bitiş", filter.to())),
        format,
        "filo-" + report.name().toLowerCase(Locale.ROOT).replace('_', '-'));
  }

  private static UUID requireVehicle(UUID vehicleId) {
    if (vehicleId == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "VEHICLE_REQUIRED", "Araç dökümü için araç seçin.");
    }
    return vehicleId;
  }

  private FleetReportFilter filter(
      LocalDate from, LocalDate to, UUID companyId, UUID branchId, UUID vehicleId, UUID stationId) {
    LocalDate end = to != null ? to : clock.today();
    LocalDate start = from != null ? from : end.minusDays(DEFAULT_DAYS);
    return new FleetReportFilter(start, end, companyId, branchId, vehicleId, stationId);
  }
}
