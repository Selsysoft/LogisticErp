package org.ece.blackrose.personnel.performance;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Maaş performansı oranları (P11-B3): bölen boş/sıfırsa ya da pay boşsa sonuç boş. */
final class PerformanceMath {

  private static final BigDecimal HUNDRED = new BigDecimal("100");

  private PerformanceMath() {}

  /** {@code total / divisor}, verilen ondalık hane. */
  static BigDecimal per(BigDecimal total, BigDecimal divisor, int scale) {
    if (total == null || divisor == null || divisor.signum() <= 0) {
      return null;
    }
    return total.divide(divisor, scale, RoundingMode.HALF_UP);
  }

  /** {@code part * 100 / whole}, 2 hane. */
  static BigDecimal percent(BigDecimal part, BigDecimal whole) {
    if (part == null || whole == null || whole.signum() <= 0) {
      return null;
    }
    return part.multiply(HUNDRED).divide(whole, 2, RoundingMode.HALF_UP);
  }

  /** İki terim de doluysa toplam, aksi hâlde boş. */
  static BigDecimal sum(BigDecimal... parts) {
    BigDecimal total = BigDecimal.ZERO;
    for (BigDecimal part : parts) {
      if (part == null) {
        return null;
      }
      total = total.add(part);
    }
    return total;
  }
}
