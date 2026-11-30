package org.ece.blackrose.finance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.repository.FinanceAnalysisRepository.ExpenseRow;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.AllExpenseRowResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.AllExpensesResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.CollectionPerformanceResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.CollectionPerformanceRowResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.ConsistencyReportResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.ConsistencyRuleResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.ConsistencySampleResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.ExpenseDistributionResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.ExpenseDistributionRowResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.IntercompanyReconciliationResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.IntercompanyReconciliationRowResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.PositionSummaryResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.PositionSummaryRowResponse;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class FinanceAnalysisTablesTest {

  private static final LocalDate DAY = LocalDate.of(2026, 11, 30);
  private static final UUID ID = UUID.randomUUID();

  @AfterEach
  void clear() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void tablolarYanittanKurulurMaskeliAlanBosKalir() {
    Table collection =
        FinanceAnalysisTables.collectionPerformance(
            new CollectionPerformanceResponse(
                DAY,
                DAY,
                1,
                List.of(
                    new CollectionPerformanceRowResponse(
                        ID, "C1", "Cari", "TRY", null, null, null, null, null, null, null, 0, null,
                        null))));
    assertThat(collection.rows()).hasSize(1);
    assertThat(collection.headers()).hasSize(collection.rows().get(0).size());

    Table position =
        FinanceAnalysisTables.position(
            new PositionSummaryResponse(
                DAY,
                null,
                List.of(
                    new PositionSummaryRowResponse(
                        "USD", BigDecimal.ONE, null, null, null, null, null)),
                BigDecimal.TEN,
                true));
    assertThat(position.totals()).contains(BigDecimal.TEN);

    Table distribution =
        FinanceAnalysisTables.expenseDistribution(
            new ExpenseDistributionResponse(
                DAY,
                DAY,
                DAY,
                DAY,
                null,
                List.of(
                    new ExpenseDistributionRowResponse(
                        ID, "K", "Kalem", "Tür", ID, "A", ID, "Ş", null, null, null, null, null,
                        null))));
    assertThat(distribution.rows().get(0)).hasSize(distribution.headers().size());

    Table intercompany =
        FinanceAnalysisTables.intercompany(
            new IntercompanyReconciliationResponse(
                DAY,
                List.of(
                    new IntercompanyReconciliationRowResponse(
                        ID, "A", ID, "B", "TRY", null, null, null, true),
                    new IntercompanyReconciliationRowResponse(
                        ID, "A", ID, "B", "USD", null, null, null, false))));
    assertThat(intercompany.rows().get(0)).contains("Mutabık");
    assertThat(intercompany.rows().get(1)).contains("Fark var");

    Table consistency =
        FinanceAnalysisTables.consistency(
            new ConsistencyReportResponse(
                1,
                20,
                List.of(
                    new ConsistencyRuleResponse("A", "Temiz", 0, List.of()),
                    new ConsistencyRuleResponse(
                        "B",
                        "Bozuk",
                        1,
                        List.of(
                            new ConsistencySampleResponse("t", ID, "X", ID, ID, DAY, null, "TRY"),
                            new ConsistencySampleResponse(
                                "t", null, null, null, null, null, null, null))))));
    assertThat(consistency.rows()).hasSize(3);
    assertThat(consistency.totals()).contains(1L);

    Table all =
        FinanceAnalysisTables.allExpenses(
            new AllExpensesResponse(
                DAY,
                DAY,
                List.of(
                    new AllExpenseRowResponse(
                        "EXPENSE", ID, DAY, ID, ID, "Ş", "K", "R", "D", "TRY", null, null, null,
                        "/x")),
                null));
    assertThat(all.rows().get(0)).hasSize(all.headers().size());
  }

  @Test
  void yardimcilar() {
    assertThat(FinanceAnalysisService.ratio(BigDecimal.TEN, BigDecimal.ZERO, 1)).isNull();
    assertThat(FinanceAnalysisService.ratio(BigDecimal.TEN, null, 1)).isNull();
    assertThat(FinanceAnalysisService.ratio(BigDecimal.TEN, new BigDecimal("3"), 1))
        .isEqualByComparingTo("3.3");
    assertThat(FinanceAnalysisService.link(row("TRIP_COST"))).startsWith("/operations/shipments/");
    assertThat(FinanceAnalysisService.link(row("EXPENSE")))
        .startsWith("/zto-finans/genel-masraflar/kalem/");
    assertThat(FinanceAnalysisService.link(row("POLICY_SHARE"))).startsWith("/fleet/vehicles/");
    assertThatThrownBy(() -> FinanceAnalysisService.requirePeriod(DAY, DAY.minusDays(1)))
        .isInstanceOf(BusinessException.class)
        .hasFieldOrPropertyWithValue("code", "PERIOD_INVALID");
    assertThatThrownBy(() -> FinanceAnalysisService.requirePeriod(DAY.minusYears(6), DAY))
        .hasFieldOrPropertyWithValue("code", "PERIOD_TOO_LONG");
    FinanceAnalysisService.requirePeriod(DAY, DAY);

    assertThatThrownBy(() -> FinanceAnalysisService.requireAuthority("FINANCE_MANAGE"))
        .hasFieldOrPropertyWithValue("code", "FORBIDDEN");
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                "u", null, List.of(new SimpleGrantedAuthority("FINANCE_VIEW"))));
    assertThatThrownBy(() -> FinanceAnalysisService.requireAuthority("FINANCE_MANAGE"))
        .isInstanceOf(BusinessException.class);
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                "u", null, List.of(new SimpleGrantedAuthority("FINANCE_MANAGE"))));
    FinanceAnalysisService.requireAuthority("FINANCE_MANAGE");
  }

  private static ExpenseRow row(String source) {
    return new ExpenseRow(
        source,
        ID,
        DAY,
        ID,
        ID,
        "Ş",
        "K",
        "R",
        "D",
        "TRY",
        BigDecimal.ONE,
        BigDecimal.ZERO,
        BigDecimal.ONE,
        ID);
  }
}
