package org.ece.blackrose.finance.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.common.money.MoneyRounding;
import org.ece.blackrose.finance.domain.DailyRateOverride;
import org.ece.blackrose.finance.domain.ExchangeRate;
import org.ece.blackrose.finance.domain.RateOrigin;
import org.ece.blackrose.finance.repository.DailyRateOverrideRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.ExchangeRateRepository;
import org.ece.blackrose.tenant.TenantSettings;
import org.springframework.beans.factory.annotation.Autowired;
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
  private final TenantSettings settings;

  public ExchangeRateService(
      ExchangeRateRepository rates,
      DailyRateOverrideRepository overrides,
      TenantSettings settings) {
    this.rates = rates;
    this.overrides = overrides;
    this.settings = settings;
  }

  /** DA-20b P5b: eksik TCMB kurunu arşivden tamamlar; yoksa (birim testleri) tamamlama yapılmaz. */
  private RateBackfill backfill;

  @Autowired(required = false)
  void setBackfill(RateBackfill backfill) {
    this.backfill = backfill;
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
        tcmbRate(money.currency(), date)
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

  /**
   * {@link #findRate}'in toplu hâli (D-28): bir para biriminin verilen günlerindeki kurlar, gün
   * sayısından bağımsız en çok üç sorguyla (aralıktaki elle kurlar, aralıktaki TCMB kurları ve
   * aralık öncesindeki son TCMB kuru). Her gün için sonuç {@link #findRate} ile aynıdır.
   */
  public Map<LocalDate, Optional<BigDecimal>> findRates(
      String currency, Collection<LocalDate> days) {
    Map<LocalDate, Optional<BigDecimal>> result = new HashMap<>();
    if (days.isEmpty()) {
      return result;
    }
    if (LOCAL_CURRENCY.equals(currency)) {
      days.forEach(day -> result.put(day, Optional.of(BigDecimal.ONE)));
      return result;
    }
    LocalDate from = Collections.min(days);
    LocalDate to = Collections.max(days);
    Map<LocalDate, BigDecimal> daily = new HashMap<>();
    overrides
        .findByCurrencyAndRateDateBetween(currency, from, to)
        .forEach(override -> daily.put(override.getRateDate(), override.getRate()));
    NavigableMap<LocalDate, BigDecimal> tcmb = new TreeMap<>();
    tcmbRate(currency, from).ifPresent(rate -> tcmb.put(rate.getRateDate(), rate.getRate()));
    rates
        .findByCurrencyAndRateDateBetween(currency, from, to)
        .forEach(rate -> tcmb.put(rate.getRateDate(), rate.getRate()));
    for (LocalDate day : days) {
      BigDecimal manual = daily.get(day);
      if (manual != null) {
        result.put(day, Optional.of(manual));
      } else {
        Map.Entry<LocalDate, BigDecimal> last = tcmb.floorEntry(day);
        result.put(day, last == null ? Optional.empty() : Optional.of(last.getValue()));
      }
    }
    return result;
  }

  /**
   * TCMB kuru: tarih ya da öncesindeki son kur (elle kur dikkate alınmaz). Kur yoksa ya da tarihten
   * birkaç gün eskiyse eksik gün TCMB arşivinden çekilir (DA-20b P5b).
   */
  public Optional<ExchangeRate> tcmbRate(String currency, LocalDate date) {
    Optional<ExchangeRate> found =
        rates.findFirstByCurrencyAndRateDateLessThanEqualOrderByRateDateDesc(currency, date);
    if (backfill != null
        && date != null
        && backfill.ensure(currency, date, found.map(ExchangeRate::getRateDate).orElse(null))) {
      return rates.findFirstByCurrencyAndRateDateLessThanEqualOrderByRateDateDesc(currency, date);
    }
    return found;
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
   * Kiracının para yuvarlaması; kiracı kaydı istek/işlem başına bir kez okunur ({@link
   * org.ece.blackrose.tenant.TenantSettings}, D-28). Çok satırlı raporlar bunu bir kez alıp uygular
   * (P6-B6).
   */
  public MoneyRounding currentRounding() {
    return rounding();
  }

  private MoneyRounding rounding() {
    return settings.current().rounding();
  }
}
