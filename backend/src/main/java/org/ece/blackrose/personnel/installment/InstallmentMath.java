package org.ece.blackrose.personnel.installment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.ece.blackrose.common.error.BusinessException;
import org.springframework.http.HttpStatus;

/**
 * Taksitli avans hesapları (K9, 9.19). Saf işlevler: eşit bölme (kuruş farkı son taksitte), elle
 * tutar doğrulaması, dönemde vadesi gelen tutar ve taksitlerin mahsup birikimiyle sırasıyla
 * kapanması. Taksit durumu saklanmaz; mahsup toplamından türetilir.
 */
public final class InstallmentMath {

  private static final Pattern PERIOD = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");
  private static final int SCALE = 2;

  private InstallmentMath() {}

  /** Plan satırı: vade dönemi ve tutar. */
  public record InstallmentRow(YearMonth period, BigDecimal amount) {}

  /** Taksitin mahsup durumu. */
  public enum State {
    PAID,
    PARTIAL,
    OPEN
  }

  /** Eşit taksitler (aşağı yuvarlanmış), kalan kuruş son taksitte. */
  public static List<BigDecimal> split(BigDecimal total, int count) {
    BigDecimal each =
        total.divide(BigDecimal.valueOf(count), SCALE, RoundingMode.DOWN).setScale(SCALE);
    if (each.signum() <= 0) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "INSTALLMENT_AMOUNT_INVALID",
          "Kalan tutar bu kadar taksite bölünemez.");
    }
    List<BigDecimal> parts = new ArrayList<>();
    for (int i = 0; i < count - 1; i++) {
      parts.add(each);
    }
    parts.add(total.subtract(each.multiply(BigDecimal.valueOf(count - 1L))).setScale(SCALE));
    return parts;
  }

  /** Taksit tutarları: elle verilmişse sayı ve toplam denetlenir, yoksa eşit bölünür. */
  public static List<BigDecimal> amounts(BigDecimal total, int count, List<BigDecimal> given) {
    if (given == null || given.isEmpty()) {
      return split(total, count);
    }
    if (given.size() != count) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "INSTALLMENT_COUNT_MISMATCH",
          "Taksit tutarlarının sayısı taksit sayısına eşit olmalıdır.");
    }
    BigDecimal sum = BigDecimal.ZERO;
    for (BigDecimal amount : given) {
      if (amount == null || amount.signum() <= 0 || amount.scale() > SCALE) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "INSTALLMENT_AMOUNT_INVALID",
            "Her taksit sıfırdan büyük ve en çok iki ondalık olmalıdır.");
      }
      sum = sum.add(amount);
    }
    if (sum.compareTo(total) != 0) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "INSTALLMENT_TOTAL_MISMATCH",
          "Taksitlerin toplamı kalan tutara eşit olmalıdır.",
          List.of("expected=" + total.stripTrailingZeros().toPlainString()));
    }
    return List.copyOf(given);
  }

  /** Dönem sonuna kadar vadesi gelen ve henüz mahsup edilmemiş tutar (en az sıfır). */
  public static BigDecimal due(List<InstallmentRow> rows, YearMonth period, BigDecimal used) {
    BigDecimal matured =
        rows.stream()
            .filter(r -> !r.period().isAfter(period))
            .map(InstallmentRow::amount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    return matured.subtract(used).max(BigDecimal.ZERO);
  }

  /** Taksit başına mahsupla kapanan tutar (mahsuplar taksitleri sırasıyla kapatır). */
  public static List<BigDecimal> covered(List<InstallmentRow> rows, BigDecimal used) {
    List<BigDecimal> result = new ArrayList<>();
    BigDecimal left = used;
    for (InstallmentRow row : rows) {
      BigDecimal part = left.min(row.amount()).max(BigDecimal.ZERO);
      result.add(part.signum() == 0 ? BigDecimal.ZERO : part);
      left = left.subtract(part);
    }
    return result;
  }

  public static List<State> states(List<InstallmentRow> rows, BigDecimal used) {
    List<BigDecimal> covered = covered(rows, used);
    List<State> states = new ArrayList<>();
    for (int i = 0; i < rows.size(); i++) {
      BigDecimal part = covered.get(i);
      states.add(
          part.compareTo(rows.get(i).amount()) >= 0
              ? State.PAID
              : part.signum() > 0 ? State.PARTIAL : State.OPEN);
    }
    return states;
  }

  /** "YYYY-MM" dönem metni; geçersizse 400 {@code PERIOD_INVALID}. */
  public static YearMonth period(String text) {
    if (text == null || !PERIOD.matcher(text).matches()) {
      throw invalidPeriod();
    }
    try {
      return YearMonth.parse(text);
    } catch (DateTimeParseException ex) {
      throw invalidPeriod();
    }
  }

  private static BusinessException invalidPeriod() {
    return new BusinessException(
        HttpStatus.BAD_REQUEST, "PERIOD_INVALID", "Dönem YYYY-AA biçiminde olmalıdır.");
  }
}
