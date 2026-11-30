package org.ece.blackrose.reporting.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
import java.util.List;
import org.ece.blackrose.reporting.service.TableExporter.Table;

/**
 * P11-B56: sefer/müşteri ve araç/yakıt/sürücü yönetim raporlarının ortak yanıt biçimi. Her rapor
 * kendi sütunlarını tanımlar; mali sütunlar {@code FINANCIAL_VIEW} yoksa sunucuda hiç üretilmez.
 */
public final class ManagementReportDtos {

  private ManagementReportDtos() {}

  /** Dışa aktarım ve ekran için rapor kimlikleri. */
  @Schema(name = "ManagementReportKind")
  public enum ManagementReportKind {
    TRIP_PROFITABILITY,
    TRAILER_USAGE,
    INTERNATIONAL_TRIPS,
    CUSTOMER_TREND,
    PRICE_COMPLIANCE,
    CUSTOMER_SCORECARD,
    VEHICLE_TCO,
    BREAKDOWNS,
    FUEL_RECONCILIATION,
    FUEL_DISCOUNT,
    DRIVER_LEDGER,
    PER_DIEM_ADVANCE,
    INCIDENTS
  }

  /** Sütun: {@code type} text, number, money, percent ya da date. */
  @Schema(name = "ReportGridColumnResponse")
  public record GridColumn(String id, String label, String type) {}

  /** Hücreler sütun sırasıyla; tarih ISO metni, boş değer null. */
  @Schema(name = "ReportGridResponse")
  public record ReportGrid(
      ManagementReportKind report,
      String title,
      String period,
      List<GridColumn> columns,
      List<List<Object>> rows,
      List<Object> totals,
      List<String> notes) {

    public Table toTable() {
      List<String> headers = new ArrayList<>();
      for (GridColumn c : columns) {
        headers.add(c.label());
      }
      return new Table(title, period, headers, rows).withTotals(totals);
    }
  }
}
