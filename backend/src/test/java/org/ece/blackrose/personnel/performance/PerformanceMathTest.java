package org.ece.blackrose.personnel.performance;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PerformanceMathTest {

  @Test
  void perDividesOrReturnsNull() {
    assertThat(PerformanceMath.per(new BigDecimal("1000"), new BigDecimal("3"), 2))
        .isEqualByComparingTo("333.33");
    assertThat(PerformanceMath.per(new BigDecimal("40000"), new BigDecimal("250"), 4))
        .isEqualByComparingTo("160");
    assertThat(PerformanceMath.per(null, BigDecimal.ONE, 2)).isNull();
    assertThat(PerformanceMath.per(BigDecimal.TEN, null, 2)).isNull();
    assertThat(PerformanceMath.per(BigDecimal.TEN, BigDecimal.ZERO, 2)).isNull();
  }

  @Test
  void percentRoundsHalfUpAndHandlesMissing() {
    assertThat(PerformanceMath.percent(new BigDecimal("1"), new BigDecimal("3")))
        .isEqualByComparingTo("33.33");
    assertThat(PerformanceMath.percent(null, BigDecimal.TEN)).isNull();
    assertThat(PerformanceMath.percent(BigDecimal.TEN, null)).isNull();
    assertThat(PerformanceMath.percent(BigDecimal.TEN, BigDecimal.ZERO)).isNull();
  }

  @Test
  void sumIsNullWhenAnyTermMissing() {
    assertThat(PerformanceMath.sum(BigDecimal.ONE, BigDecimal.TEN)).isEqualByComparingTo("11");
    assertThat(PerformanceMath.sum(BigDecimal.ONE, null)).isNull();
  }
}
