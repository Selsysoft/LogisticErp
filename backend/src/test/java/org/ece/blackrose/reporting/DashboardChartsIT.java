package org.ece.blackrose.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.junit.jupiter.api.Test;

/**
 * D-27 · Ana pano grafikleri tek ucu: aylık kâr-zarar, müşteri gelir dağılımı (ilk 5 + Diğer) ve
 * doluluk %; rakamlar mevcut R.12 raporuyla aynı; mali izin yoksa mali kısımlar null; izinsiz 403.
 */
class DashboardChartsIT extends ManagementReportTestSupport {

  private static final String URL = "/api/v1/reports/dashboard-charts";

  @Test
  void chartsAgreeWithProfitReportAndFoldTheTailIntoOther() throws Exception {
    World w = world("dch");
    for (int i = 1; i <= 7; i++) {
      UUID customer = account(w, AccountType.CUSTOMER, null);
      JsonNode shipment = shipment(w, w.a1(), customer, String.valueOf(i * 1000), START);
      assign(
          w,
          shipment,
          Map.of(
              "vehicleId", docVehicle(w, "34DC0" + i, w.a1(), "TRUCK"),
              "driverId", driver(w, "C" + i)));
      deliverAndInvoice(w, shipment.get("id").asText(), START.plus(2, ChronoUnit.DAYS));
    }

    JsonNode charts = body(send(w.t(), null, get(URL)).andExpect(status().isOk()));
    // Altı takvim ayı, son ay bu ay.
    JsonNode months = charts.get("months");
    assertThat(months).hasSize(6);
    assertThat(months.get(5).get("key").asText())
        .isEqualTo(YearMonth.from(tenantToday()).toString());
    assertThat(months.get(0).get("key").asText())
        .isEqualTo(YearMonth.from(tenantToday()).minusMonths(5).toString());
    LocalDate from = LocalDate.parse(charts.get("from").asText());
    LocalDate to = LocalDate.parse(charts.get("to").asText());
    assertThat(from.getDayOfMonth()).isEqualTo(1);

    // Aylık toplam, R.12 AYLIK raporunun toplamıyla aynı.
    JsonNode month = profit(w, "MONTH", from, to);
    BigDecimal revenue = BigDecimal.ZERO;
    BigDecimal margin = BigDecimal.ZERO;
    int withData = 0;
    for (JsonNode m : months) {
      revenue = revenue.add(m.get("revenueTl").decimalValue());
      margin = margin.add(m.get("marginTl").decimalValue());
      withData += m.get("hasData").asBoolean() ? 1 : 0;
    }
    assertThat(withData).isPositive();
    assertThat(revenue).isEqualByComparingTo(month.get("revenueTl").decimalValue());
    assertThat(margin).isEqualByComparingTo(month.get("marginTl").decimalValue());
    assertThat(charts.get("marginPercent").decimalValue())
        .isEqualByComparingTo(month.get("marginPercent").decimalValue());

    // Müşteri dağılımı: ilk 5 azalan sırada, kalan ikisi Diğer'de; toplam rapor toplamına eşit.
    JsonNode customers = charts.get("customers");
    assertThat(customers).hasSize(6);
    JsonNode report = profit(w, "CUSTOMER", from, to);
    List<BigDecimal> sorted = new ArrayList<>();
    report.get("rows").forEach(r -> sorted.add(r.get("revenueTl").decimalValue()));
    sorted.sort((a, b) -> b.compareTo(a));
    BigDecimal total = BigDecimal.ZERO;
    for (int i = 0; i < 5; i++) {
      assertThat(customers.get(i).get("other").asBoolean()).isFalse();
      assertThat(customers.get(i).get("revenueTl").decimalValue())
          .isEqualByComparingTo(sorted.get(i));
      total = total.add(customers.get(i).get("revenueTl").decimalValue());
    }
    assertThat(customers.get(5).get("other").asBoolean()).isTrue();
    assertThat(customers.get(5).get("revenueTl").decimalValue())
        .isEqualByComparingTo(sorted.get(5).add(sorted.get(6)));
    total = total.add(customers.get(5).get("revenueTl").decimalValue());
    assertThat(total).isEqualByComparingTo(report.get("revenueTl").decimalValue());
    // Doluluk: R.KPI ile aynı değer.
    JsonNode kpi =
        body(
            send(
                    w.t(),
                    null,
                    get("/api/v1/reports/kpi")
                        .param("from", from.toString())
                        .param("to", to.toString()))
                .andExpect(status().isOk()));
    assertThat(charts.get("fillPercent").decimalValue())
        .isEqualByComparingTo(kpi.get("averageFillPercent").decimalValue());
  }

  @Test
  void financialPartsAreNullWithoutFinancialViewAndForbiddenWithoutReportView() throws Exception {
    World w = world("dcm");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    JsonNode shipment = shipment(w, w.a1(), customer, "1000", START);
    assign(
        w,
        shipment,
        Map.of("vehicleId", docVehicle(w, "34DM01", w.a1(), "TRUCK"), "driverId", driver(w, "M1")));
    deliverAndInvoice(w, shipment.get("id").asText(), START.plus(2, ChronoUnit.DAYS));

    String ops = roleUser(w, List.of("REPORT_VIEW", "SHIPMENT_VIEW", "BRANCH_VIEW"), null);
    JsonNode masked = body(send(w.t(), ops, get(URL)).andExpect(status().isOk()));
    assertThat(masked.get("months").isNull()).isTrue();
    assertThat(masked.get("customers").isNull()).isTrue();
    assertThat(masked.get("marginPercent").isNull()).isTrue();
    assertThat(masked.has("fillPercent")).isTrue();

    String noReport = roleUser(w, List.of("SHIPMENT_VIEW", "FINANCIAL_VIEW", "BRANCH_VIEW"), null);
    send(w.t(), noReport, get(URL)).andExpect(status().isForbidden());
    String noShipment = roleUser(w, List.of("REPORT_VIEW", "FINANCIAL_VIEW", "BRANCH_VIEW"), null);
    send(w.t(), noShipment, get(URL)).andExpect(status().isForbidden());
  }

  @Test
  void emptyTenantReturnsSixEmptyMonthsAndNoSlices() throws Exception {
    World w = world("dce");
    JsonNode charts = body(send(w.t(), null, get(URL)).andExpect(status().isOk()));
    assertThat(charts.get("months")).hasSize(6);
    charts.get("months").forEach(m -> assertThat(m.get("hasData").asBoolean()).isFalse());
    assertThat(charts.get("customers")).isEmpty();
    assertThat(charts.get("fillPercent").isNull()).isTrue();
  }

  private JsonNode profit(World w, String group, LocalDate from, LocalDate to) throws Exception {
    return body(
        send(
                w.t(),
                null,
                get("/api/v1/reports/profit-tonnage")
                    .param("group", group)
                    .param("from", from.toString())
                    .param("to", to.toString()))
            .andExpect(status().isOk()));
  }
}
