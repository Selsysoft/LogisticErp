package org.ece.blackrose.personnel.perdiem;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.TariffKind;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.TariffScope;
import org.springframework.http.HttpStatus;

/** Harcırahın saf hesapları: gün sayısı, kapsam, öneri tutarı ve çapraz kur (P8-B3). */
final class PerDiemMath {

  /** Yurt dışı tarifesinin varsayılan parası; EUR ve RUB de seçilebilir. */
  static final String ABROAD_CURRENCY = "USD";

  static final String LOCAL_CURRENCY = "TRY";

  private PerDiemMath() {}

  /** Etabın yükleme ve teslim günü (tenant takvimi); biri boşsa sayılmaz. */
  record DateRange(LocalDate start, LocalDate end) {}

  /** Etapların kapsadığı takvim günleri (iki uç dahil); çakışan gün bir kez sayılır. */
  static int days(Collection<DateRange> ranges) {
    Set<LocalDate> days = new HashSet<>();
    for (DateRange range : ranges) {
      if (range.start() == null || range.end() == null || range.end().isBefore(range.start())) {
        continue;
      }
      for (LocalDate d = range.start(); !d.isAfter(range.end()); d = d.plusDays(1)) {
        days.add(d);
      }
    }
    return days.size();
  }

  /** Çıkış ve varış ülkesi dolu ve farklıysa yurt dışı. */
  static TariffScope scope(String originCountry, String destinationCountry) {
    if (blank(originCountry) || blank(destinationCountry)) {
      return TariffScope.DOMESTIC;
    }
    return originCountry
            .trim()
            .toUpperCase(Locale.ROOT)
            .equals(destinationCountry.trim().toUpperCase(Locale.ROOT))
        ? TariffScope.DOMESTIC
        : TariffScope.ABROAD;
  }

  /** Öneri: gün başında tutar × gün, sefer başında tutar; gün yoksa öneri yok. */
  static BigDecimal suggested(TariffKind kind, BigDecimal amount, int days) {
    if (days <= 0) {
      return null;
    }
    BigDecimal value =
        kind == TariffKind.DAILY ? amount.multiply(BigDecimal.valueOf(days)) : amount;
    return value.setScale(2, RoundingMode.HALF_UP);
  }

  static String defaultCurrency(TariffScope scope) {
    return scope == TariffScope.ABROAD ? ABROAD_CURRENCY : LOCAL_CURRENCY;
  }

  /**
   * Hak ediş parasından kasa/banka parasına: aynı parada olduğu gibi; farklıysa çapraz kur (1 birim
   * hak ediş parası = kaç birim hesap parası) zorunlu.
   */
  static BigDecimal convert(BigDecimal net, String from, String to, BigDecimal crossRate) {
    if (from.equals(to)) {
      return net;
    }
    if (crossRate == null || crossRate.signum() <= 0) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "PER_DIEM_CROSS_RATE_REQUIRED",
          "Hesabın para birimi harcırahınkinden farklı; çapraz kur girilmelidir.");
    }
    return net.multiply(crossRate).setScale(2, RoundingMode.HALF_UP);
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }
}
