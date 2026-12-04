package org.ece.blackrose.personnel.payroll;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import org.ece.blackrose.common.error.BusinessException;
import org.springframework.http.HttpStatus;

/**
 * Maaş kuralları (02 karar 15–18, 39–40): izin kesintisi = gün × (resmi + elden) ÷ 30, eldenden
 * düşer; eldeni aşan kısım sonraki aya borç devreder. Elden ödenecek = elden − kesinti − mahsup +
 * prim.
 */
final class PayrollMath {

  /** Kesintide ayın gün sayısı sabittir. */
  static final BigDecimal MONTH_DAYS = BigDecimal.valueOf(30);

  private PayrollMath() {}

  /** Kesintinin eldenden düşen kısmı ve sonraki aya devreden borç. */
  record CashSplit(BigDecimal absorbed, BigDecimal carry) {}

  static BigDecimal leaveDeduction(int days, BigDecimal official, BigDecimal cash) {
    if (days <= 0) {
      return BigDecimal.ZERO;
    }
    return official
        .add(cash)
        .multiply(BigDecimal.valueOf(days))
        .divide(MONTH_DAYS, 2, RoundingMode.HALF_UP);
  }

  /** Tam ay gün sayısı (kıstelyevm; ayın gerçek gün sayısından bağımsız). */
  static final int FULL_MONTH = 30;

  /**
   * Dönemde çalışılan gün (DA-23 kıstelyevm): işe giriş/çıkış ayın dışındaysa tam ay ({@link
   * #FULL_MONTH}); içindeyse iki uç dahil takvim günü, en çok 30. Dönemde hiç çalışmadıysa 0.
   */
  static int workedDays(YearMonth period, LocalDate hire, LocalDate exit) {
    LocalDate first = period.atDay(1);
    LocalDate last = period.atEndOfMonth();
    boolean partialStart = hire != null && hire.isAfter(first);
    boolean partialEnd = exit != null && exit.isBefore(last);
    if (!partialStart && !partialEnd) {
      return FULL_MONTH;
    }
    int days = daysInPeriod(period, partialStart ? hire : first, partialEnd ? exit : last);
    return Math.min(days, FULL_MONTH);
  }

  /** Tanım tutarının kıstelyevm karşılığı: tutar × gün ÷ 30 (tam ayda tutarın kendisi). */
  static BigDecimal prorate(BigDecimal amount, int days) {
    if (days >= FULL_MONTH) {
      return amount;
    }
    return amount
        .multiply(BigDecimal.valueOf(days))
        .divide(BigDecimal.valueOf(FULL_MONTH), 2, RoundingMode.HALF_UP);
  }

  static CashSplit split(BigDecimal deduction, BigDecimal cash) {
    BigDecimal absorbed = deduction.min(cash.max(BigDecimal.ZERO));
    return new CashSplit(absorbed, deduction.subtract(absorbed));
  }

  /** {@code [start, end]} izninin dönem içindeki gün sayısı (iki uç dahil). */
  static int daysInPeriod(YearMonth period, LocalDate start, LocalDate end) {
    LocalDate from = start.isBefore(period.atDay(1)) ? period.atDay(1) : start;
    LocalDate to = end.isAfter(period.atEndOfMonth()) ? period.atEndOfMonth() : end;
    return to.isBefore(from) ? 0 : (int) ChronoUnit.DAYS.between(from, to) + 1;
  }

  static BigDecimal cashPayout(
      BigDecimal cash, BigDecimal absorbed, BigDecimal offsets, BigDecimal bonus) {
    return cash.subtract(absorbed).subtract(offsets).add(bonus);
  }

  /** "YYYY-MM"; değilse 400 {@code PERIOD_INVALID}. */
  static YearMonth period(String value) {
    if (value != null && value.matches("\\d{4}-\\d{2}")) {
      try {
        return YearMonth.parse(value);
      } catch (DateTimeParseException e) {
        // aşağıda tek hata
      }
    }
    throw new BusinessException(
        HttpStatus.BAD_REQUEST, "PERIOD_INVALID", "Dönem YYYY-AA biçiminde olmalıdır.");
  }
}
