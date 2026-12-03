package org.ece.blackrose.finance.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Optional;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.domain.DailyRateOverride;
import org.ece.blackrose.finance.domain.ExchangeRate;
import org.ece.blackrose.finance.domain.RateOrigin;
import org.ece.blackrose.finance.repository.DailyRateOverrideRepository;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.identity.service.AuditService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Günlük elle kur (P5-B2, DA 1.21): bir gün ve para birimi için TCMB kuru, varsa elle kur ve
 * geçerli kur. Elle kur yazımı denetime ({@link AuditEvent#DAILY_RATE_SET}) gider; çözümleme {@link
 * ExchangeRateService#convert} içindedir.
 */
@Service
public class DailyRateService {

  /**
   * Bir günün kur görünümü; TCMB ya da elle kur yoksa ilgili alanlar boştur. {@code
   * tcmbSellingRate} TCMB döviz satış kurudur (DA 11.21; yalnız bilgi — etkin kur hesabına girmez).
   */
  public record DailyRate(
      LocalDate date,
      String currency,
      BigDecimal tcmbRate,
      BigDecimal tcmbSellingRate,
      LocalDate tcmbRateDate,
      BigDecimal overrideRate,
      String setBy,
      Instant setAt,
      BigDecimal effectiveRate,
      RateOrigin effectiveSource) {}

  private final DailyRateOverrideRepository overrides;
  private final ExchangeRateService rates;
  private final AuditService audit;
  private final Clock clock;

  @Autowired
  public DailyRateService(
      DailyRateOverrideRepository overrides, ExchangeRateService rates, AuditService audit) {
    this(overrides, rates, audit, Clock.systemUTC());
  }

  DailyRateService(
      DailyRateOverrideRepository overrides,
      ExchangeRateService rates,
      AuditService audit,
      Clock clock) {
    this.overrides = overrides;
    this.rates = rates;
    this.audit = audit;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public DailyRate get(LocalDate date, String currency) {
    String code = normalize(currency);
    return view(date, code, overrides.findByRateDateAndCurrency(date, code));
  }

  /**
   * Günün elle kurunu verir ya da değiştirir. Yalnız o tarihli yeni hesapları etkiler; daha önce
   * kaydedilmiş giderler saklı kurlarıyla kalır. Aynı kur yeniden verilirse denetim yazılmaz.
   */
  @Transactional
  public DailyRate set(LocalDate date, String currency, BigDecimal rate) {
    String code = normalize(currency);
    if (rate == null || rate.signum() <= 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "RATE_INVALID", "Kur sıfırdan büyük olmalıdır.");
    }
    DailyRateOverride entry =
        overrides
            .findByRateDateAndCurrency(date, code)
            .orElseGet(() -> new DailyRateOverride(date, code));
    BigDecimal previous = entry.getRate();
    if (previous != null && previous.compareTo(rate) == 0) {
      return view(date, code, Optional.of(entry));
    }
    String actor = AuthenticatedUser.current().map(AuthenticatedUser::email).orElse("system");
    entry.set(rate, actor, clock.instant());
    overrides.save(entry);
    audit.record(
        AuditEvent.DAILY_RATE_SET,
        code + ":" + date,
        (previous == null ? "-" : previous.toPlainString()) + " -> " + rate.toPlainString());
    return view(date, code, Optional.of(entry));
  }

  private DailyRate view(LocalDate date, String code, Optional<DailyRateOverride> override) {
    Optional<ExchangeRate> tcmb = rates.tcmbRate(code, date);
    BigDecimal tcmbRate = tcmb.map(ExchangeRate::getRate).orElse(null);
    BigDecimal tcmbSelling = tcmb.map(ExchangeRate::getSellingRate).orElse(null);
    LocalDate tcmbDate = tcmb.map(ExchangeRate::getRateDate).orElse(null);
    if (override.isPresent()) {
      DailyRateOverride o = override.get();
      return new DailyRate(
          date,
          code,
          tcmbRate,
          tcmbSelling,
          tcmbDate,
          o.getRate(),
          o.getSetBy(),
          o.getSetAt(),
          o.getRate(),
          RateOrigin.DAILY_OVERRIDE);
    }
    return new DailyRate(
        date,
        code,
        tcmbRate,
        tcmbSelling,
        tcmbDate,
        null,
        null,
        null,
        tcmbRate,
        tcmbRate == null ? null : RateOrigin.TCMB);
  }

  private static String normalize(String currency) {
    String code = currency == null ? "" : currency.trim().toUpperCase(Locale.ROOT);
    if (!code.matches("[A-Z]{3}") || ExchangeRateService.LOCAL_CURRENCY.equals(code)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "RATE_CURRENCY_INVALID",
          "Günlük kur yalnız döviz (TL dışı, 3 harfli kod) için verilir.");
    }
    return code;
  }
}
