package org.ece.blackrose.reporting.web;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.reporting.service.ExportBranding;
import org.ece.blackrose.reporting.service.FleetManagementReports;
import org.ece.blackrose.reporting.service.ManagementReportSupport.ManagementFilter;
import org.ece.blackrose.reporting.service.TableDownload;
import org.ece.blackrose.reporting.service.TripManagementReports;
import org.ece.blackrose.reporting.web.ManagementReportDtos.ManagementReportKind;
import org.ece.blackrose.reporting.web.ManagementReportDtos.ReportGrid;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * P2 sefer/müşteri ve araç/yakıt/sürücü yönetim raporları (P11-B56; R.11, R.18, R.19, R.20, R.22,
 * R.23, R.28, R.29, R.34, R.39, R.42, R.44, R.74). Her rapor ayrı uçtur ve {@code REPORT_VIEW} +
 * kendi modül iznini ister; mali sütunlar {@code FINANCIAL_VIEW} yoksa sunucuda üretilmez. Tek dışa
 * aktarım ucu (xlsx, csv, pdf) tüm satırları verir (P11-B4 sözleşmesi: logolu başlık + süzgeç
 * özeti).
 */
@RestController
@RequestMapping("/api/v1/reports/management")
public class ManagementReportController {

  private static final String SHIPMENT =
      "hasAuthority('REPORT_VIEW') and hasAuthority('SHIPMENT_VIEW')";
  private static final String FLEET = "hasAuthority('REPORT_VIEW') and hasAuthority('FLEET_VIEW')";
  private static final String PERSONNEL_FINANCE =
      FLEET
          + " and hasAuthority('PAYROLL_VIEW')"
          + " and hasAnyAuthority('FINANCE_EMPLOYEE_VIEW', 'FLEET_EDIT', 'FINANCE_APPROVE',"
          + " 'FINANCE_PAYMENT_CREATE')";
  private static final int DEFAULT_DAYS = 30;

  private static final Set<String> PERSONNEL_READERS =
      Set.of("FINANCE_EMPLOYEE_VIEW", "FLEET_EDIT", "FINANCE_APPROVE", "FINANCE_PAYMENT_CREATE");

  /** Dışa aktarımda rapor türüne göre gereken izin koşulu (içeride denetlenir). */
  private static final Map<ManagementReportKind, Predicate<Set<String>>> EXPORT_RULES =
      new EnumMap<>(ManagementReportKind.class);

  static {
    for (ManagementReportKind kind : ManagementReportKind.values()) {
      EXPORT_RULES.put(kind, held -> held.contains("SHIPMENT_VIEW"));
    }
    for (ManagementReportKind kind :
        Set.of(
            ManagementReportKind.VEHICLE_TCO,
            ManagementReportKind.BREAKDOWNS,
            ManagementReportKind.FUEL_RECONCILIATION,
            ManagementReportKind.FUEL_DISCOUNT,
            ManagementReportKind.DRIVER_LEDGER,
            ManagementReportKind.INCIDENTS)) {
      EXPORT_RULES.put(kind, held -> held.contains("FLEET_VIEW"));
    }
    EXPORT_RULES.put(
        ManagementReportKind.PER_DIEM_ADVANCE,
        held ->
            held.contains("FLEET_VIEW")
                && held.contains("PAYROLL_VIEW")
                && held.stream().anyMatch(PERSONNEL_READERS::contains));
  }

  private final TripManagementReports trips;
  private final FleetManagementReports fleet;
  private final TenantClock clock;
  private final ExportBranding branding;

  public ManagementReportController(
      TripManagementReports trips,
      FleetManagementReports fleet,
      TenantClock clock,
      ExportBranding branding) {
    this.trips = trips;
    this.fleet = fleet;
    this.clock = clock;
    this.branding = branding;
  }

  @GetMapping("/trip-profitability")
  @PreAuthorize(SHIPMENT)
  ReportGrid tripProfitability(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID accountId,
      @RequestParam(required = false) UUID vehicleId,
      @RequestParam(required = false) Boolean lossOnly) {
    return trips.tripProfitability(
        filter(
            from, to, companyId, branchId, accountId, vehicleId, null, null, null, lossOnly, null));
  }

  @GetMapping("/trailer-usage")
  @PreAuthorize(SHIPMENT)
  ReportGrid trailerUsage(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID vehicleId) {
    return trips.trailerUsage(
        filter(from, to, companyId, branchId, null, vehicleId, null, null, null, null, null));
  }

  @GetMapping("/international-trips")
  @PreAuthorize(SHIPMENT)
  ReportGrid internationalTrips(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID accountId) {
    return trips.internationalTrips(
        filter(from, to, companyId, branchId, accountId, null, null, null, null, null, null));
  }

  @GetMapping("/customer-trend")
  @PreAuthorize(SHIPMENT)
  ReportGrid customerTrend(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID accountId,
      @RequestParam(required = false) Integer inactiveDays,
      @RequestParam(required = false) Boolean onlyInactive) {
    return trips.customerTrend(
        filter(
            null,
            to,
            companyId,
            branchId,
            accountId,
            null,
            null,
            null,
            inactiveDays,
            null,
            onlyInactive));
  }

  @GetMapping("/price-compliance")
  @PreAuthorize(SHIPMENT)
  ReportGrid priceCompliance(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID accountId) {
    return trips.priceCompliance(
        filter(from, to, companyId, branchId, accountId, null, null, null, null, null, null));
  }

  @GetMapping("/customer-scorecard")
  @PreAuthorize(SHIPMENT)
  ReportGrid customerScorecard(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID accountId) {
    return trips.customerScorecard(
        filter(from, to, companyId, branchId, accountId, null, null, null, null, null, null));
  }

  @GetMapping("/vehicle-tco")
  @PreAuthorize(FLEET)
  ReportGrid vehicleTco(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID vehicleId) {
    return fleet.vehicleTco(
        filter(null, to, companyId, branchId, null, vehicleId, null, null, null, null, null));
  }

  @GetMapping("/breakdowns")
  @PreAuthorize(FLEET)
  ReportGrid breakdowns(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID vehicleId) {
    return fleet.breakdowns(
        filter(from, to, companyId, branchId, null, vehicleId, null, null, null, null, null));
  }

  @GetMapping("/fuel-reconciliation")
  @PreAuthorize(FLEET)
  ReportGrid fuelReconciliation(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID stationId) {
    return fleet.fuelReconciliation(
        filter(from, to, companyId, branchId, null, null, null, stationId, null, null, null));
  }

  @GetMapping("/fuel-discount")
  @PreAuthorize(FLEET)
  ReportGrid fuelDiscount(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID stationId) {
    return fleet.fuelDiscount(
        filter(from, to, companyId, branchId, null, null, null, stationId, null, null, null));
  }

  @GetMapping("/driver-ledger")
  @PreAuthorize(FLEET)
  ReportGrid driverLedger(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID driverId) {
    return fleet.driverLedger(
        filter(from, to, companyId, branchId, null, null, driverId, null, null, null, null));
  }

  @GetMapping("/per-diem-advance")
  @PreAuthorize(PERSONNEL_FINANCE)
  ReportGrid perDiemAdvance(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID driverId) {
    return fleet.perDiemAdvance(
        filter(from, to, companyId, branchId, null, null, driverId, null, null, null, null));
  }

  @GetMapping("/incidents")
  @PreAuthorize(FLEET)
  ReportGrid incidents(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID vehicleId,
      @RequestParam(required = false) UUID driverId) {
    return fleet.incidents(
        filter(from, to, companyId, branchId, null, vehicleId, driverId, null, null, null, null));
  }

  /** Yetki rapor türüne göre içeride denetlenir; tek uç on üç raporu dışa aktarır. */
  @GetMapping("/export")
  @PreAuthorize("hasAuthority('REPORT_VIEW')")
  ResponseEntity<byte[]> export(
      @RequestParam ManagementReportKind report,
      @RequestParam String format,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID accountId,
      @RequestParam(required = false) UUID vehicleId,
      @RequestParam(required = false) UUID driverId,
      @RequestParam(required = false) UUID stationId,
      @RequestParam(required = false) Integer inactiveDays,
      @RequestParam(required = false) Boolean lossOnly,
      @RequestParam(required = false) Boolean onlyInactive) {
    TableDownload.requireFormat(format);
    Set<String> held = authorities();
    if (!EXPORT_RULES.get(report).test(held)) {
      throw new BusinessException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Bu rapor için yetkiniz yok.");
    }
    ManagementFilter filter =
        filter(
            from,
            to,
            companyId,
            branchId,
            accountId,
            vehicleId,
            driverId,
            stationId,
            inactiveDays,
            lossOnly,
            onlyInactive);
    ReportGrid grid =
        switch (report) {
          case TRIP_PROFITABILITY -> trips.tripProfitability(filter);
          case TRAILER_USAGE -> trips.trailerUsage(filter);
          case INTERNATIONAL_TRIPS -> trips.internationalTrips(filter);
          case CUSTOMER_TREND -> trips.customerTrend(filter);
          case PRICE_COMPLIANCE -> trips.priceCompliance(filter);
          case CUSTOMER_SCORECARD -> trips.customerScorecard(filter);
          case VEHICLE_TCO -> fleet.vehicleTco(filter);
          case BREAKDOWNS -> fleet.breakdowns(filter);
          case FUEL_RECONCILIATION -> fleet.fuelReconciliation(filter);
          case FUEL_DISCOUNT -> fleet.fuelDiscount(filter);
          case DRIVER_LEDGER -> fleet.driverLedger(filter);
          case PER_DIEM_ADVANCE -> fleet.perDiemAdvance(filter);
          case INCIDENTS -> fleet.incidents(filter);
        };
    return TableDownload.respond(
        branding.brand(
            grid.toTable(),
            companyId,
            ExportBranding.summary(
                "Başlangıç", filter.from(), "Bitiş", filter.to(), "Yalnız zararına", lossOnly)),
        format,
        "rapor-" + report.name().toLowerCase(Locale.ROOT).replace('_', '-'));
  }

  private ManagementFilter filter(
      LocalDate from,
      LocalDate to,
      UUID companyId,
      UUID branchId,
      UUID accountId,
      UUID vehicleId,
      UUID driverId,
      UUID stationId,
      Integer inactiveDays,
      Boolean lossOnly,
      Boolean onlyInactive) {
    LocalDate end = to != null ? to : clock.today();
    LocalDate start = from != null ? from : end.minusDays(DEFAULT_DAYS);
    return new ManagementFilter(
        start,
        end,
        companyId,
        branchId,
        accountId,
        vehicleId,
        driverId,
        stationId,
        inactiveDays,
        Boolean.TRUE.equals(lossOnly),
        Boolean.TRUE.equals(onlyInactive));
  }

  private static Set<String> authorities() {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth == null) {
      return Set.of();
    }
    return auth.getAuthorities().stream()
        .map(GrantedAuthority::getAuthority)
        .collect(Collectors.toSet());
  }
}
