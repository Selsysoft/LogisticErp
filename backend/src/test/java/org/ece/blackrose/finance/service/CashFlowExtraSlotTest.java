package org.ece.blackrose.finance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** K10 nakit akışı ek kalem türü → hücre yuvası eşlemesi. */
class CashFlowExtraSlotTest {

  @Test
  void bilinenTurlerAyriYuvayaBilinmeyenHata() {
    assertThat(FinanceReportService.extraSlot("SALARY_OFFICIAL")).isEqualTo(5);
    assertThat(FinanceReportService.extraSlot("SALARY_CASH")).isEqualTo(6);
    assertThat(FinanceReportService.extraSlot("POLICY")).isEqualTo(7);
    assertThat(FinanceReportService.extraSlot("DEDUCTION")).isEqualTo(8);
    assertThatThrownBy(() -> FinanceReportService.extraSlot("LOAN"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
