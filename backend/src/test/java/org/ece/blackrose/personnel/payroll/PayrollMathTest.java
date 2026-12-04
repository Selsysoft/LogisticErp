package org.ece.blackrose.personnel.payroll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.personnel.payroll.PayrollMath.CashSplit;
import org.junit.jupiter.api.Test;

/** P8-B2 maaş hesap kuralları: izin kesintisi, eldenden düşme ve devreden borç, dönem. */
class PayrollMathTest {

  @Test
  void leaveDeductionIsDaysTimesOfficialPlusCashOverThirty() {
    assertThat(PayrollMath.leaveDeduction(2, bd("15000"), bd("15000")))
        .isEqualByComparingTo("2000");
    assertThat(PayrollMath.leaveDeduction(1, bd("10000"), bd("0"))).isEqualByComparingTo("333.33");
    assertThat(PayrollMath.leaveDeduction(0, bd("10000"), bd("5000"))).isEqualByComparingTo("0");
  }

  @Test
  void deductionComesOutOfCashAndExcessCarriesToNextMonth() {
    CashSplit within = PayrollMath.split(bd("2000"), bd("15000"));
    assertThat(within.absorbed()).isEqualByComparingTo("2000");
    assertThat(within.carry()).isEqualByComparingTo("0");

    CashSplit over = PayrollMath.split(bd("1066.67"), bd("1000"));
    assertThat(over.absorbed()).isEqualByComparingTo("1000");
    assertThat(over.carry()).isEqualByComparingTo("66.67");

    CashSplit noCash = PayrollMath.split(bd("500"), bd("0"));
    assertThat(noCash.absorbed()).isEqualByComparingTo("0");
    assertThat(noCash.carry()).isEqualByComparingTo("500");
  }

  @Test
  void leaveDaysAreClippedToThePeriod() {
    YearMonth nov = YearMonth.of(2026, 11);
    assertThat(PayrollMath.daysInPeriod(nov, d("2026-11-10"), d("2026-11-11"))).isEqualTo(2);
    assertThat(PayrollMath.daysInPeriod(nov, d("2026-10-30"), d("2026-11-02"))).isEqualTo(2);
    assertThat(PayrollMath.daysInPeriod(nov, d("2026-11-29"), d("2026-12-05"))).isEqualTo(2);
    assertThat(PayrollMath.daysInPeriod(nov, d("2026-12-01"), d("2026-12-05"))).isZero();
    assertThat(PayrollMath.daysInPeriod(nov, d("2026-10-01"), d("2026-12-31"))).isEqualTo(30);
  }

  @Test
  void periodParsesYearMonthOrIsRejected() {
    assertThat(PayrollMath.period("2026-11")).isEqualTo(YearMonth.of(2026, 11));
    assertThatThrownBy(() -> PayrollMath.period("2026-13"))
        .isInstanceOf(BusinessException.class)
        .hasFieldOrPropertyWithValue("code", "PERIOD_INVALID");
    assertThatThrownBy(() -> PayrollMath.period(null))
        .isInstanceOf(BusinessException.class)
        .hasFieldOrPropertyWithValue("code", "PERIOD_INVALID");
  }

  @Test
  void cashPayoutSubtractsDeductionAndOffsetsAndAddsBonus() {
    assertThat(PayrollMath.cashPayout(bd("15000"), bd("2000"), bd("5000"), bd("3000")))
        .isEqualByComparingTo("11000");
    assertThat(PayrollMath.cashPayout(bd("1000"), bd("1000"), bd("0"), bd("0")))
        .isEqualByComparingTo("0");
  }

  private static BigDecimal bd(String value) {
    return new BigDecimal(value);
  }

  @Test
  void kistelyevmIsWorkedDaysOverThirtyAndFullMonthOtherwise() {
    YearMonth nov = YearMonth.of(2026, 11);
    assertThat(PayrollMath.workedDays(nov, null, null)).isEqualTo(30);
    assertThat(PayrollMath.workedDays(nov, d("2026-11-01"), null)).isEqualTo(30);
    assertThat(PayrollMath.workedDays(nov, d("2026-11-16"), null)).isEqualTo(15);
    assertThat(PayrollMath.workedDays(nov, null, d("2026-11-10"))).isEqualTo(10);
    assertThat(PayrollMath.workedDays(nov, d("2026-12-01"), null)).isZero();
    assertThat(PayrollMath.workedDays(nov, null, d("2026-10-31"))).isZero();
    // 31 günlük ayda 2'sinde giriş 30 gün = tam ay.
    assertThat(PayrollMath.workedDays(YearMonth.of(2026, 12), d("2026-12-02"), null)).isEqualTo(30);
    assertThat(PayrollMath.prorate(bd("15000"), 15)).isEqualByComparingTo("7500");
    assertThat(PayrollMath.prorate(bd("10000"), 30)).isEqualByComparingTo("10000");
    assertThat(PayrollMath.prorate(bd("10000"), 1)).isEqualByComparingTo("333.33");
  }

  private static LocalDate d(String value) {
    return LocalDate.parse(value);
  }
}
