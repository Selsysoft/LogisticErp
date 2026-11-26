package org.ece.blackrose.personnel.payroll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.personnel.payroll.PayrollTypes.LineKind;
import org.ece.blackrose.personnel.payroll.PayrollTypes.PartStatus;
import org.ece.blackrose.personnel.payroll.PayrollTypes.PayrollStatus;
import org.junit.jupiter.api.Test;

/** P8-B2 saf kurallar: çapraz kur, parça/dönem durumu, defter kaynağı. */
class PayrollServiceRulesTest {

  @Test
  void sameCurrencyPaysAsIsCrossCurrencyNeedsRate() {
    assertThat(PayrollService.paymentMoney(bd("11000"), "TRY", "TRY", null))
        .isEqualTo(new Money(bd("11000"), "TRY"));
    Money usd = PayrollService.paymentMoney(bd("11000"), "TRY", "USD", bd("33"));
    assertThat(usd.currency()).isEqualTo("USD");
    assertThat(usd.amount()).isEqualByComparingTo("333.33");
    assertThatThrownBy(() -> PayrollService.paymentMoney(bd("100"), "TRY", "USD", null))
        .isInstanceOf(BusinessException.class)
        .hasFieldOrPropertyWithValue("code", "SALARY_CROSS_RATE_REQUIRED");
    assertThatThrownBy(() -> PayrollService.paymentMoney(bd("100"), "EUR", "USD", bd("1.1")))
        .isInstanceOf(BusinessException.class)
        .hasFieldOrPropertyWithValue("code", "SALARY_CROSS_RATE_REQUIRED");
  }

  @Test
  void statusIsPartBased() {
    assertThat(PayrollService.partStatus(null, false)).isEqualTo(PartStatus.NOT_ACCRUED);
    assertThat(PayrollService.status(PartStatus.NOT_ACCRUED, PartStatus.NOT_ACCRUED))
        .isEqualTo(PayrollStatus.NOT_ACCRUED);
    assertThat(PayrollService.status(PartStatus.OPEN, PartStatus.OPEN))
        .isEqualTo(PayrollStatus.ACCRUED);
    assertThat(PayrollService.status(PartStatus.PAID, PartStatus.OPEN))
        .isEqualTo(PayrollStatus.OFFICIAL_PAID);
    assertThat(PayrollService.status(PartStatus.OPEN, PartStatus.PAID))
        .isEqualTo(PayrollStatus.CASH_PAID);
    assertThat(PayrollService.status(PartStatus.PAID, PartStatus.PAID))
        .isEqualTo(PayrollStatus.PAID);
  }

  @Test
  void offsetsWriteNoLedgerLine() {
    assertThat(PayrollService.source(LineKind.ADVANCE_OFFSET)).isNull();
    assertThat(PayrollService.source(LineKind.DEBT_OFFSET)).isNull();
    assertThat(PayrollService.source(LineKind.BONUS)).isEqualTo("SALARY_BONUS");
    assertThat(PayrollService.source(LineKind.LEAVE_DEDUCTION)).isEqualTo("SALARY_DEDUCTION");
    assertThat(PayrollService.source(LineKind.DEDUCTION_CARRY)).isEqualTo("SALARY_DEDUCTION_CARRY");
  }

  private static BigDecimal bd(String value) {
    return new BigDecimal(value);
  }
}
