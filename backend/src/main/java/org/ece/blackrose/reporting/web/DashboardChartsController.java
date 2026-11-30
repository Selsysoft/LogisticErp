package org.ece.blackrose.reporting.web;

import org.ece.blackrose.reporting.service.DashboardChartsService;
import org.ece.blackrose.reporting.web.DashboardChartsDtos.DashboardChartsResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ana pano grafikleri (D-27): aylık kâr-zarar, müşteri gelir dağılımı ve doluluk % tek istekte.
 * {@code REPORT_VIEW} + {@code SHIPMENT_VIEW} ister; mali kısımlar {@code FINANCIAL_VIEW} yoksa
 * sunucuda null.
 */
@RestController
@RequestMapping("/api/v1/reports/dashboard-charts")
public class DashboardChartsController {

  private static final String VIEW =
      "hasAuthority('REPORT_VIEW') and hasAuthority('SHIPMENT_VIEW')";

  private final DashboardChartsService charts;

  public DashboardChartsController(DashboardChartsService charts) {
    this.charts = charts;
  }

  @GetMapping
  @PreAuthorize(VIEW)
  DashboardChartsResponse charts() {
    return charts.charts();
  }
}
