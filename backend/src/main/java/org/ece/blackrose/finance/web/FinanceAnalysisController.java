package org.ece.blackrose.finance.web;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.finance.service.FinanceAnalysisService;
import org.ece.blackrose.finance.service.FinanceAnalysisTables;
import org.ece.blackrose.finance.service.FinanceReportService;
import org.ece.blackrose.finance.service.FxDifferenceService;
import org.ece.blackrose.finance.service.FxDifferenceService.FxReportQuery;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.AllExpensesResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.CollectionPerformanceResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.ConsistencyReportResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.ExpenseDistributionResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.FinanceAnalysisReport;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.IntercompanyReconciliationResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.PositionSummaryResponse;
import org.ece.blackrose.finance.web.FinanceReportDtos.FxCutState;
import org.ece.blackrose.finance.web.FinanceReportDtos.FxDifferenceReportResponse;
import org.ece.blackrose.finance.web.FinanceReportDtos.FxDifferenceRowResponse;
import org.ece.blackrose.reporting.service.ExportBranding;
import org.ece.blackrose.reporting.service.TableDownload;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * P11-B7 finans analiz raporları {@code /finance/reports/*}: okuma FINANCE_VIEW (mali alanlar
 * FINANCIAL_VIEW yoksa null), tutarlılık denetimi FINANCE_MANAGE. Dışa aktarım tek uçtan ({@code
 * report} + {@code format=xlsx|csv|pdf}), ekranla aynı süzgeç ve satırlar.
 */
@RestController
@RequestMapping("/api/v1/finance/reports")
public class FinanceAnalysisController {

  private static final String VIEW = "hasAuthority('FINANCE_VIEW')";
  private static final String MANAGE = "hasAuthority('FINANCE_MANAGE')";

  private static final int FX_PAGE = 2000;

  private final FinanceAnalysisService service;
  private final FinanceReportService reports;
  private final FxDifferenceService fxDifferences;
  private final ExportBranding branding;

  public FinanceAnalysisController(
      FinanceAnalysisService service,
      FinanceReportService reports,
      FxDifferenceService fxDifferences,
      ExportBranding branding) {
    this.service = service;
    this.reports = reports;
    this.fxDifferences = fxDifferences;
    this.branding = branding;
  }

  /** R.51 tahsilat performansı / DSO (dönem en çok 5 yıl; boş dönem = bu ay). */
  @GetMapping("/collection-performance")
  @PreAuthorize(VIEW)
  CollectionPerformanceResponse collectionPerformance(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID accountId,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) List<UUID> branchIds) {
    return service.collectionPerformance(from, to, accountId, companyId, branchIds);
  }

  /** R.56 döviz pozisyonu ve hızlı bakiye özeti (bugün). */
  @GetMapping("/position-summary")
  @PreAuthorize(VIEW)
  PositionSummaryResponse positionSummary(
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) List<UUID> branchIds) {
    return service.positionSummary(companyId, branchIds);
  }

  /** R.58 genel gider dağılımı (önceki dönem aynı uzunlukta). */
  @GetMapping("/expense-distribution")
  @PreAuthorize(VIEW)
  ExpenseDistributionResponse expenseDistribution(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) List<UUID> branchIds) {
    return service.expenseDistribution(from, to, companyId, branchIds);
  }

  /** R.59 şirketler arası mutabakat (tüm iş yerleri gerekir). */
  @GetMapping("/intercompany")
  @PreAuthorize(VIEW)
  IntercompanyReconciliationResponse intercompany(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate asOf) {
    return service.intercompany(asOf);
  }

  /** R.88 tutarlılık denetimi (yönetici; salt okuma). */
  @GetMapping("/consistency")
  @PreAuthorize(MANAGE)
  ConsistencyReportResponse consistency() {
    return service.consistency();
  }

  /**
   * Birleşik "Tüm masraflar" ({@code source}: TRIP_COST, EXPENSE, VEHICLE_EXPENSE, POLICY_SHARE).
   */
  @GetMapping("/all-expenses")
  @PreAuthorize(VIEW)
  AllExpensesResponse allExpenses(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) String source,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) List<UUID> branchIds) {
    return service.allExpenses(from, to, source, companyId, branchIds);
  }

  /** Kur farkı raporunun tüm sayfaları (en çok {@link TableDownload#MAX_ROWS} satır). */
  private Table fxDifferences(
      LocalDate from, LocalDate to, LocalDate valuationDate, UUID companyId, List<UUID> branchIds) {
    FxReportQuery query =
        new FxReportQuery(
            companyId, branchIds, null, null, from, to, FxCutState.ALL, valuationDate, true);
    FxDifferenceReportResponse first = fxDifferences.report(query, 0, FX_PAGE);
    TableDownload.requireWithinLimit((int) Math.min(first.totalElements(), Integer.MAX_VALUE));
    List<FxDifferenceRowResponse> rows = new ArrayList<>(first.rows());
    for (int page = 1; page < first.totalPages(); page++) {
      rows.addAll(fxDifferences.report(query, page, FX_PAGE).rows());
    }
    return FinanceAnalysisTables.fxDifferences(first, rows);
  }

  /** Raporların dosya hali; CONSISTENCY ayrıca FINANCE_MANAGE ister (403 {@code FORBIDDEN}). */
  @GetMapping("/analysis/export")
  @PreAuthorize(VIEW)
  ResponseEntity<byte[]> export(
      @RequestParam FinanceAnalysisReport report,
      @RequestParam String format,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
      @RequestParam(required = false) UUID accountId,
      @RequestParam(required = false) String source,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) List<UUID> branchIds) {
    TableDownload.requireFormat(format);
    Table table;
    String name;
    switch (report) {
      case COLLECTION_PERFORMANCE -> {
        table =
            FinanceAnalysisTables.collectionPerformance(
                service.collectionPerformance(from, to, accountId, companyId, branchIds));
        name = "tahsilat-performansi";
      }
      case POSITION -> {
        table = FinanceAnalysisTables.position(service.positionSummary(companyId, branchIds));
        name = "doviz-pozisyonu";
      }
      case EXPENSE_DISTRIBUTION -> {
        table =
            FinanceAnalysisTables.expenseDistribution(
                service.expenseDistribution(from, to, companyId, branchIds));
        name = "gider-dagilimi";
      }
      case INTERCOMPANY -> {
        table = FinanceAnalysisTables.intercompany(service.intercompany(asOf));
        name = "sirketler-arasi-mutabakat";
      }
      case CONSISTENCY -> {
        table = FinanceAnalysisTables.consistency(service.consistency());
        name = "tutarlilik-denetimi";
      }
      case BALANCE_SHEET -> {
        table =
            FinanceAnalysisTables.balanceSheet(reports.balanceSheet(asOf, companyId, branchIds));
        name = "bilanco";
      }
      case TREASURY -> {
        table = FinanceAnalysisTables.treasury(reports.treasury(companyId, branchIds));
        name = "hizli-bakiye-ozeti";
      }
      case FX_DIFFERENCES -> {
        table = fxDifferences(from, to, asOf, companyId, branchIds);
        name = "kur-farki";
      }
      default -> {
        table =
            FinanceAnalysisTables.allExpenses(
                service.allExpenses(from, to, source, companyId, branchIds));
        name = "tum-masraflar";
      }
    }
    TableDownload.requireWithinLimit(table.rows().size());
    return TableDownload.respond(
        branding.brand(
            table,
            companyId,
            ExportBranding.summary(
                "Başlangıç", from, "Bitiş", to, "Tarih", asOf, "Kaynak", source)),
        format,
        name);
  }
}
