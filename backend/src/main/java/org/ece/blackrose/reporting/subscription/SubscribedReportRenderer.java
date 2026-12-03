package org.ece.blackrose.reporting.subscription;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.finance.service.FinanceAnalysisService;
import org.ece.blackrose.finance.service.FinanceAnalysisTables;
import org.ece.blackrose.finance.service.FinanceReportService;
import org.ece.blackrose.reporting.service.ExportBranding;
import org.ece.blackrose.reporting.service.FleetManagementReports;
import org.ece.blackrose.reporting.service.ManagementReportSupport.ManagementFilter;
import org.ece.blackrose.reporting.service.TableExporter;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.ece.blackrose.reporting.service.TripManagementReports;
import org.ece.blackrose.reporting.subscription.SubscriptionTypes.SubscribedReport;
import org.springframework.stereotype.Component;

/**
 * Abonelik raporunu dosyaya çevirir (DA R.86). Raporlar ekrandaki/dışa aktarımdaki servislerle
 * üretilir; iş yeri kapsamı ve mali alan maskesi çağıranın güvenlik bağlamından (abonenin kimliği)
 * gelir.
 */
@Component
public class SubscribedReportRenderer {

  /** Üretilmiş ek. */
  @Schema(name = "SubscribedReportFile")
  public record Rendered(String fileName, String contentType, byte[] content, int rowCount) {}

  static final String XLSX_TYPE =
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

  private final TripManagementReports trips;
  private final FleetManagementReports fleet;
  private final FinanceAnalysisService finance;
  private final FinanceReportService financeReports;
  private final ExportBranding branding;

  public SubscribedReportRenderer(
      TripManagementReports trips,
      FleetManagementReports fleet,
      FinanceAnalysisService finance,
      FinanceReportService financeReports,
      ExportBranding branding) {
    this.trips = trips;
    this.fleet = fleet;
    this.finance = finance;
    this.financeReports = financeReports;
    this.branding = branding;
  }

  public Rendered render(ReportSubscription s, LocalDate today) {
    LocalDate to = today;
    LocalDate from = today.minusDays(s.getPeriodDays() - 1L);
    Table table = table(s.getReportKey(), s.getCompanyId(), s.getBranchId(), from, to);
    Table branded =
        branding.brand(
            table,
            s.getCompanyId(),
            s.getReportKey().periodic()
                ? ExportBranding.summary("Başlangıç", from, "Bitiş", to)
                : ExportBranding.summary("Tarih", to));
    boolean pdf = "pdf".equals(s.getFormat());
    byte[] content = pdf ? TableExporter.pdf(branded) : TableExporter.excel(branded);
    String name =
        "rapor-"
            + s.getReportKey().name().toLowerCase(java.util.Locale.ROOT).replace('_', '-')
            + "-"
            + to
            + (pdf ? ".pdf" : ".xlsx");
    return new Rendered(name, pdf ? "application/pdf" : XLSX_TYPE, content, branded.rows().size());
  }

  Table table(
      SubscribedReport report, UUID companyId, UUID branchId, LocalDate from, LocalDate to) {
    List<UUID> branches = branchId == null ? null : List.of(branchId);
    ManagementFilter filter =
        new ManagementFilter(
            from, to, companyId, branchId, null, null, null, null, null, false, false);
    return switch (report) {
      case TRIP_PROFITABILITY -> trips.tripProfitability(filter).toTable();
      case CUSTOMER_SCORECARD -> trips.customerScorecard(filter).toTable();
      case VEHICLE_TCO -> fleet.vehicleTco(filter).toTable();
      case DRIVER_LEDGER -> fleet.driverLedger(filter).toTable();
      case FINANCE_EXPENSE_DISTRIBUTION ->
          FinanceAnalysisTables.expenseDistribution(
              finance.expenseDistribution(from, to, companyId, branches));
      case FINANCE_ALL_EXPENSES ->
          FinanceAnalysisTables.allExpenses(
              finance.allExpenses(from, to, null, companyId, branches));
      case FINANCE_TREASURY ->
          FinanceAnalysisTables.treasury(financeReports.treasury(companyId, branches));
      case FINANCE_POSITION ->
          FinanceAnalysisTables.position(finance.positionSummary(companyId, branches));
    };
  }
}
