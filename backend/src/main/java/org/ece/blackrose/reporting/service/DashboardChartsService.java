package org.ece.blackrose.reporting.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.reporting.service.ShipmentReportService.ReportFilter;
import org.ece.blackrose.reporting.web.DashboardChartsDtos.DashboardChartsResponse;
import org.ece.blackrose.reporting.web.DashboardChartsDtos.Month;
import org.ece.blackrose.reporting.web.DashboardChartsDtos.Slice;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.ProfitTonnageReport;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.ProfitTonnageRow;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.TonnageGroup;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ana pano grafikleri (D-27): son 6 takvim ayı için aylık kâr-zarar, müşteri gelir dağılımı (ilk 5
 * + Diğer) ve doluluk %. Rakamlar mevcut rapor servislerinden ({@link ShipmentReportService#
 * profitTonnage}, {@link ReportService#kpi}) gelir; burada yeni hesap yoktur. Mali kısımlar {@code
 * FINANCIAL_VIEW} yoksa hiç hesaplanmaz ve null döner.
 */
@Service
public class DashboardChartsService {

  static final int MONTHS = 6;
  static final int TOP_CUSTOMERS = 5;

  private final ShipmentReportService shipmentReports;
  private final ReportService reports;
  private final TenantClock clock;

  public DashboardChartsService(
      ShipmentReportService shipmentReports, ReportService reports, TenantClock clock) {
    this.shipmentReports = shipmentReports;
    this.reports = reports;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public DashboardChartsResponse charts() {
    LocalDate today = clock.today();
    YearMonth last = YearMonth.from(today);
    LocalDate from = last.minusMonths(MONTHS - 1L).atDay(1);
    BigDecimal fill = reports.kpi(from, today, null).averageFillPercent();
    if (!FinancialMask.visible()) {
      return new DashboardChartsResponse(from, today, null, null, null, fill);
    }
    ReportFilter filter = new ReportFilter(from, today, null, null, null, null, null);
    ProfitTonnageReport monthly = shipmentReports.profitTonnage(filter, TonnageGroup.MONTH);
    ProfitTonnageReport customers = shipmentReports.profitTonnage(filter, TonnageGroup.CUSTOMER);
    return new DashboardChartsResponse(
        from, today, months(last, monthly), slices(customers), monthly.marginPercent(), fill);
  }

  private static List<Month> months(YearMonth last, ProfitTonnageReport monthly) {
    Map<String, ProfitTonnageRow> byKey = new HashMap<>();
    monthly.rows().forEach(row -> byKey.put(row.key(), row));
    List<Month> result = new ArrayList<>();
    for (int i = MONTHS - 1; i >= 0; i--) {
      String key = last.minusMonths(i).toString();
      ProfitTonnageRow row = byKey.get(key);
      result.add(
          row == null
              ? new Month(key, false, BigDecimal.ZERO, BigDecimal.ZERO)
              : new Month(key, true, row.revenueTl(), row.marginTl()));
    }
    return result;
  }

  /**
   * Gelire göre azalan ilk 5 müşteri; kalanların toplamı pozitifse "Diğer". Sıfır gelir dışarıda.
   */
  private static List<Slice> slices(ProfitTonnageReport customers) {
    List<ProfitTonnageRow> sorted =
        customers.rows().stream()
            .sorted((a, b) -> nz(b.revenueTl()).compareTo(nz(a.revenueTl())))
            .toList();
    List<Slice> result = new ArrayList<>();
    BigDecimal rest = BigDecimal.ZERO;
    for (int i = 0; i < sorted.size(); i++) {
      BigDecimal revenue = nz(sorted.get(i).revenueTl());
      if (i < TOP_CUSTOMERS) {
        if (revenue.signum() > 0) {
          result.add(new Slice(sorted.get(i).label(), revenue, false));
        }
      } else {
        rest = rest.add(revenue);
      }
    }
    if (rest.signum() > 0) {
      result.add(new Slice(null, rest, true));
    }
    return result;
  }

  private static BigDecimal nz(BigDecimal value) {
    return value == null ? BigDecimal.ZERO : value;
  }
}
