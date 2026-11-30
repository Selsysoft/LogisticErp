package org.ece.blackrose.reporting.web;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.FleetTypes.OperationStatus;
import org.ece.blackrose.reporting.service.ExportBranding;
import org.ece.blackrose.reporting.service.ShipmentReportService;
import org.ece.blackrose.reporting.service.ShipmentReportService.ReportFilter;
import org.ece.blackrose.reporting.service.TableDownload;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.CustomerProfitReport;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.CustomerStatement;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.OrgProfitGroup;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.OrgProfitReport;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.ProfitTonnageReport;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.PunctualityReport;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.QuoteConversionReport;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.ShipmentExceptionReport;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.TonnageGroup;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.TransitQuotaReport;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.TripDumpReport;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.TripReportKind;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.VehicleDailyReport;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sefer ve müşteri raporları (P8-B6). Her rapor {@code REPORT_VIEW} + kendi modül izni ister; mali
 * sütunlar ayrıca {@code FINANCIAL_VIEW}'e bağlıdır (sunucuda null). Tek dışa aktarım ucu (xlsx,
 * csv, pdf) tüm satırları verir.
 */
@RestController
@RequestMapping("/api/v1/reports")
public class ShipmentReportController {

  private static final String SHIPMENT =
      "hasAuthority('REPORT_VIEW') and hasAuthority('SHIPMENT_VIEW')";
  private static final String CUSTOMER =
      "hasAuthority('REPORT_VIEW') and hasAuthority('SHIPMENT_VIEW')"
          + " and hasAuthority('FINANCE_VIEW')";
  private static final String CRM = "hasAuthority('REPORT_VIEW') and hasAuthority('CRM_VIEW')";
  private static final String CUSTOMS =
      "hasAuthority('REPORT_VIEW') and hasAuthority('CUSTOMS_VIEW')";
  private static final String FLEET = "hasAuthority('REPORT_VIEW') and hasAuthority('FLEET_VIEW')";
  private static final String ANY_REPORT = "hasAuthority('REPORT_VIEW')";
  private static final int DEFAULT_DAYS = 30;

  /** Dışa aktarımda rapor türüne göre gereken izinler (hepsi birlikte). */
  private static final Map<TripReportKind, Set<String>> EXPORT_AUTHORITIES =
      new EnumMap<>(TripReportKind.class);

  static {
    EXPORT_AUTHORITIES.put(TripReportKind.TRIPS, Set.of("SHIPMENT_VIEW"));
    EXPORT_AUTHORITIES.put(TripReportKind.PROFIT_TONNAGE, Set.of("SHIPMENT_VIEW"));
    EXPORT_AUTHORITIES.put(TripReportKind.PUNCTUALITY, Set.of("SHIPMENT_VIEW"));
    EXPORT_AUTHORITIES.put(TripReportKind.QUOTE_CONVERSION, Set.of("CRM_VIEW"));
    EXPORT_AUTHORITIES.put(
        TripReportKind.CUSTOMER_PROFITABILITY, Set.of("SHIPMENT_VIEW", "FINANCE_VIEW"));
    EXPORT_AUTHORITIES.put(TripReportKind.TRANSIT_QUOTA, Set.of("CUSTOMS_VIEW"));
    EXPORT_AUTHORITIES.put(TripReportKind.VEHICLE_DAILY, Set.of("FLEET_VIEW"));
    EXPORT_AUTHORITIES.put(TripReportKind.EXCEPTIONS, Set.of("SHIPMENT_VIEW"));
    EXPORT_AUTHORITIES.put(TripReportKind.ORG_PROFITABILITY, Set.of("SHIPMENT_VIEW"));
  }

  private final ShipmentReportService reports;
  private final TenantClock clock;
  private final ExportBranding branding;

  public ShipmentReportController(
      ShipmentReportService reports, TenantClock clock, ExportBranding branding) {
    this.reports = reports;
    this.clock = clock;
    this.branding = branding;
  }

  @GetMapping("/trips")
  @PreAuthorize(SHIPMENT)
  TripDumpReport trips(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID accountId,
      @RequestParam(required = false) UUID vehicleId,
      @RequestParam(required = false) ShipmentStatus status) {
    return reports.trips(filter(from, to, companyId, branchId, accountId, vehicleId, status));
  }

  @GetMapping("/profit-tonnage")
  @PreAuthorize(SHIPMENT)
  ProfitTonnageReport profitTonnage(
      @RequestParam TonnageGroup group,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID accountId,
      @RequestParam(required = false) UUID vehicleId) {
    return reports.profitTonnage(
        filter(from, to, companyId, branchId, accountId, vehicleId, null), group);
  }

  @GetMapping("/punctuality")
  @PreAuthorize(SHIPMENT)
  PunctualityReport punctuality(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID accountId,
      @RequestParam(required = false) UUID vehicleId) {
    return reports.punctuality(filter(from, to, companyId, branchId, accountId, vehicleId, null));
  }

  @GetMapping("/quote-conversion")
  @PreAuthorize(CRM)
  QuoteConversionReport quoteConversion(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID accountId) {
    return reports.quoteConversion(filter(from, to, companyId, null, accountId, null, null));
  }

  @GetMapping("/customer-profitability")
  @PreAuthorize(CUSTOMER)
  CustomerProfitReport customerProfitability(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID accountId) {
    return reports.customerProfitability(
        filter(from, to, companyId, branchId, accountId, null, null));
  }

  /** P9-B9: müşteri sefer icmali (satırlar + toplamlar); mali izin yoksa tutarlar null. */
  @GetMapping("/customer-statement")
  @PreAuthorize(SHIPMENT)
  CustomerStatement customerStatement(
      @RequestParam UUID accountId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId) {
    return reports.customerStatement(filter(from, to, companyId, branchId, accountId, null, null));
  }

  /** P9-B9: logolu müşteri sefer icmali / mutabakat PDF'i. */
  @GetMapping("/customer-statement/pdf")
  @PreAuthorize(SHIPMENT)
  ResponseEntity<byte[]> customerStatementPdf(
      @RequestParam UUID accountId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId) {
    byte[] pdf =
        reports.customerStatementPdf(filter(from, to, companyId, branchId, accountId, null, null));
    return ResponseEntity.ok()
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment().filename("musteri-icmal.pdf").build().toString())
        .contentType(MediaType.APPLICATION_PDF)
        .body(pdf);
  }

  @GetMapping("/transit-quota")
  @PreAuthorize(CUSTOMS)
  TransitQuotaReport transitQuota(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    return reports.transitQuota(filter(from, to, null, null, null, null, null));
  }

  @GetMapping("/vehicle-daily")
  @PreAuthorize(FLEET)
  VehicleDailyReport vehicleDaily(
      @RequestParam(required = false) UUID vehicleId,
      @RequestParam(required = false) OperationStatus status) {
    return reports.vehicleDaily(filter(null, null, null, null, null, vehicleId, null), status);
  }

  @GetMapping("/exceptions")
  @PreAuthorize(SHIPMENT)
  ShipmentExceptionReport exceptions(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID accountId) {
    return reports.exceptions(filter(from, to, companyId, branchId, accountId, null, null));
  }

  @GetMapping("/org-profitability")
  @PreAuthorize(SHIPMENT)
  OrgProfitReport orgProfitability(
      @RequestParam OrgProfitGroup group,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId) {
    return reports.orgProfitability(filter(from, to, companyId, branchId, null, null, null), group);
  }

  /** Yetki rapor türüne göre içeride denetlenir; tek uç dokuz raporu dışa aktarır. */
  @GetMapping("/trip-reports/export")
  @PreAuthorize(ANY_REPORT)
  ResponseEntity<byte[]> export(
      @RequestParam TripReportKind report,
      @RequestParam String format,
      @RequestParam(required = false) TonnageGroup tonnageGroup,
      @RequestParam(required = false) OrgProfitGroup orgGroup,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) UUID accountId,
      @RequestParam(required = false) UUID vehicleId,
      @RequestParam(required = false) ShipmentStatus status) {
    TableDownload.requireFormat(format);
    Set<String> held = authorities();
    if (!held.containsAll(EXPORT_AUTHORITIES.get(report))) {
      throw new BusinessException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Bu rapor için yetkiniz yok.");
    }
    return TableDownload.respond(
        branding.brand(
            reports.exportTable(
                report,
                filter(from, to, companyId, branchId, accountId, vehicleId, status),
                tonnageGroup,
                orgGroup),
            companyId,
            ExportBranding.summary(
                "Başlangıç", from, "Bitiş", to, "Durum", status, "Grup", tonnageGroup)),
        format,
        "rapor-" + report.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-'));
  }

  private ReportFilter filter(
      LocalDate from,
      LocalDate to,
      UUID companyId,
      UUID branchId,
      UUID accountId,
      UUID vehicleId,
      ShipmentStatus status) {
    LocalDate end = to != null ? to : clock.today();
    LocalDate start = from != null ? from : end.minusDays(DEFAULT_DAYS);
    return new ReportFilter(start, end, companyId, branchId, accountId, vehicleId, status);
  }

  private static Set<String> authorities() {
    return SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
        .map(GrantedAuthority::getAuthority)
        .collect(Collectors.toSet());
  }
}
