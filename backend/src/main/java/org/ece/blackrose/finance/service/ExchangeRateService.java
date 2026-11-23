package org.ece.blackrose.finance.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.common.money.MoneyRounding;
import org.ece.blackrose.finance.domain.DailyRateOverride;
import org.ece.blackrose.finance.domain.ExchangeRate;
import org.ece.blackrose.finance.domain.RateOrigin;
import org.ece.blackrose.finance.repository.DailyRateOverrideRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.ExchangeRateRepository;
import org.ece.blackrose.tenant.TenantContext;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class ExchangeRateService {

  public static final String LOCAL_CURRENCY = "TRY";

  /**
   * Hareketin TL karşılığı; kayda yazılır ve sonradan değişmez. {@code origin} kurun kaynağıdır (TL
   * için boş).
   */
  public record Conversion(
      BigDecimal rate, LocalDate rateDate, BigDecimal tlAmount, RateOrigin origin) {

    public Conversion(BigDecimal rate, LocalDate rateDate, BigDecimal tlAmount) {
      this(rate, rateDate, tlAmount, null);
    }
  }

  private final ExchangeRateRepository rates;
  private final DailyRateOverrideRepository overrides;
  private final TenantRepository tenants;

  public ExchangeRateService(
      ExchangeRateRepository rates,
      DailyRateOverrideRepository overrides,
      TenantRepository tenants) {
    this.rates = rates;
    this.overrides = overrides;
    this.tenants = tenants;
  }

  /**
   * Tek kur çözümleyici (P5-B2). Kayıtta elle verilen kur önceliklidir ({@code MANUAL_LINE}); yoksa
   * o günün kiracı genelindeki elle kuru ({@code DAILY_OVERRIDE}); o da yoksa TCMB'nin işlem günü
   * ya da öncesindeki son kuru ({@code TCMB}). Hiç kur yoksa kullanıcıdan kur girmesi istenir.
   */
  public Conversion convert(Money money, LocalDate date, BigDecimal manualRate) {
    if (LOCAL_CURRENCY.equals(money.currency())) {
      return new Conversion(BigDecimal.ONE, date, round(money.amount()));
    }
    if (manualRate != null) {
      if (manualRate.signum() <= 0) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "RATE_INVALID", "Kur sıfırdan büyük olmalıdır.");
      }
      return new Conversion(
          manualRate, date, round(money.amount().multiply(manualRate)), RateOrigin.MANUAL_LINE);
    }
    Optional<DailyRateOverride> daily = overrides.findByRateDateAndCurrency(date, money.currency());
    if (daily.isPresent()) {
      BigDecimal rate = daily.get().getRate();
      return new Conversion(
          rate, date, round(money.amount().multiply(rate)), RateOrigin.DAILY_OVERRIDE);
    }
    ExchangeRate rate =
        rates
            .findFirstByCurrencyAndRateDateLessThanEqualOrderByRateDateDesc(money.currency(), date)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "RATE_MISSING",
                        money.currency() + " için kur bulunamadı. Lütfen kuru elle girin."));
    return new Conversion(
        rate.getRate(),
        rate.getRateDate(),
        round(money.amount().multiply(rate.getRate())),
        RateOrigin.TCMB);
  }

  /**
   * Salt okuma: {@link #convert}'in kullanacağı kur (tarih ya da öncesindeki son kur); TL için 1.
   * İstisna fırlatmaz — işlem içinde kur yokluğunu yazımdan önce denetlemek için (12.2 §3.3.1 F7).
   */
  public Optional<BigDecimal> findRate(String currency, LocalDate date) {
    if (LOCAL_CURRENCY.equals(currency)) {
      return Optional.of(BigDecimal.ONE);
    }
    Optional<DailyRateOverride> daily = overrides.findByRateDateAndCurrency(date, currency);
    if (daily.isPresent()) {
      return Optional.of(daily.get().getRate());
    }
    return tcmbRate(currency, date).map(ExchangeRate::getRate);
  }

  /** TCMB kuru: tarih ya da öncesindeki son kur (elle kur dikkate alınmaz). */
  public Optional<ExchangeRate> tcmbRate(String currency, LocalDate date) {
    return rates.findFirstByCurrencyAndRateDateLessThanEqualOrderByRateDateDesc(currency, date);
  }

  /**
   * Verilen kurla TL karşılığı; {@link #convert} ile aynı kiracı yuvarlaması (12.8 §3.2.5). Kur
   * farkı raporu ve kesimi farkı aynı yuvarlamayla hesaplar.
   */
  public BigDecimal tlAt(BigDecimal amount, BigDecimal rate) {
    return round(amount.multiply(rate));
  }

  private BigDecimal round(BigDecimal value) {
    return rounding().apply(value);
  }

  /**
   * Kiracının para yuvarlaması (her çağrıda kiracı kaydı okunur). Satır başına {@link #tlAt} yerine
   * çok satırlı raporlar bunu bir kez alıp uygular (P6-B6: kur farkı raporunda N+1).
   */
  public MoneyRounding currentRounding() {
    return rounding();
  }

  private MoneyRounding rounding() {
    return tenants
        .findByCode(TenantContext.currentCode().orElseThrow())
        .orElseThrow()
        .moneyRounding();
  }
}
