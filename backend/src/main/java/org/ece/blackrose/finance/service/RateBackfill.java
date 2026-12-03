package org.ece.blackrose.finance.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.ece.blackrose.finance.domain.ExchangeRate;
import org.ece.blackrose.finance.repository.FinanceRepositories.ExchangeRateRepository;
import org.ece.blackrose.finance.service.RateSource.FetchedRate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Eksik TCMB kurlarını arşivden tamamlar (DA-20b P5b). Uygulama yalnız açık olduğu günlerin kurunu
 * çektiği için geçmiş tarihli bir masrafta kur bulunamıyordu; yönetici elle kur girmediyse o günün
 * TCMB kuru otomatik bulunur.
 *
 * <p>Kur kaydı çağıranın işleminden bağımsız yazılır (REQUIRES_NEW): çağıran işlem geri alınsa da
 * çekilen kur kalır, kayıt çakışması çağıranı bozmaz. Yayım olmayan günler (hafta sonu, tatil)
 * süreç boyunca bir kez denenir.
 */
@Component
public class RateBackfill {

  /** Kur tarihi işlem tarihinden bu kadar gün gerideyse arada eksik yayım günü aranır. */
  static final int STALE_DAYS = 3;

  /** Bir günün kuru bulunurken en çok bu kadar gün geriye gidilir. */
  static final int WALK_BACK_DAYS = 7;

  /** Açılışta tamamlanan geçmiş gün sayısı. */
  static final int STARTUP_DAYS = 60;

  private static final ZoneId ISTANBUL = ZoneId.of("Europe/Istanbul");
  private static final String PROBE_CURRENCY = "USD";
  private static final Logger log = LoggerFactory.getLogger(RateBackfill.class);

  private final RateSource source;
  private final ExchangeRateRepository rates;
  private final boolean enabled;
  private final Clock clock;
  private final TransactionTemplate requiresNew;
  private final Set<LocalDate> attempted = ConcurrentHashMap.newKeySet();

  @Autowired
  public RateBackfill(
      RateSource source,
      ExchangeRateRepository rates,
      @Value("${app.finance.tcmb.enabled}") boolean enabled,
      PlatformTransactionManager transactions) {
    this(source, rates, enabled, Clock.system(ISTANBUL), transactions);
  }

  RateBackfill(
      RateSource source,
      ExchangeRateRepository rates,
      boolean enabled,
      Clock clock,
      PlatformTransactionManager transactions) {
    this.source = source;
    this.rates = rates;
    this.enabled = enabled;
    this.clock = clock;
    if (transactions == null) {
      this.requiresNew = null;
    } else {
      this.requiresNew = new TransactionTemplate(transactions);
      this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }
  }

  /** Açılışta son {@value #STARTUP_DAYS} günün eksik iş günlerini tamamlar. */
  @Async
  @EventListener(ApplicationReadyEvent.class)
  public void backfillOnStartup() {
    if (!enabled) {
      return;
    }
    LocalDate today = LocalDate.now(clock);
    int added = 0;
    for (int i = STARTUP_DAYS; i >= 1; i--) {
      LocalDate day = today.minusDays(i);
      if (isBusinessDay(day) && !rates.existsByCurrencyAndRateDate(PROBE_CURRENCY, day)) {
        added += fetchDay(day);
      }
    }
    if (added > 0) {
      log.info("Geçmiş TCMB kurları tamamlandı: {} yeni kayıt", added);
    }
  }

  /**
   * {@code date} günü için kullanılacak TCMB kuru yoksa ya da {@value #STALE_DAYS} günden eskiyse
   * arşivden o güne en yakın yayımlanmış günün kurlarını çeker. Bir şey eklendiyse true.
   */
  public boolean ensure(String currency, LocalDate date, LocalDate foundRateDate) {
    if (!enabled || date == null) {
      return false;
    }
    LocalDate today = LocalDate.now(clock);
    LocalDate target = date.isAfter(today) ? today : date;
    if (foundRateDate != null && !foundRateDate.isBefore(target.minusDays(STALE_DAYS))) {
      return false;
    }
    for (int i = 0; i < WALK_BACK_DAYS; i++) {
      LocalDate day = target.minusDays(i);
      if (foundRateDate != null && !day.isAfter(foundRateDate)) {
        return false;
      }
      if (!isBusinessDay(day) || attempted.contains(day)) {
        continue;
      }
      if (rates.existsByCurrencyAndRateDate(currency, day)) {
        return false;
      }
      if (fetchDay(day) > 0) {
        return true;
      }
    }
    return false;
  }

  private int fetchDay(LocalDate day) {
    List<FetchedRate> fetched;
    try {
      fetched = source.fetchOn(day);
    } catch (RuntimeException ex) {
      log.warn("{} tarihli TCMB kuru çekilemedi", day, ex);
      return 0;
    }
    if (fetched.isEmpty()) {
      // Bugün henüz yayımlanmamış olabilir; yalnız geçmiş gün "yayım yok" diye hatırlanır.
      if (day.isBefore(LocalDate.now(clock))) {
        attempted.add(day);
      }
      return 0;
    }
    attempted.add(day);
    Integer saved =
        requiresNew == null ? save(fetched) : requiresNew.execute(status -> save(fetched));
    return saved == null ? 0 : saved;
  }

  private int save(List<FetchedRate> fetched) {
    int added = 0;
    for (FetchedRate rate : fetched) {
      if (!rates.existsByCurrencyAndRateDate(rate.currency(), rate.date())) {
        rates.save(
            new ExchangeRate(
                rate.currency(), rate.date(), rate.rate(), rate.sellingRate(), "TCMB"));
        added++;
      }
    }
    return added;
  }

  private static boolean isBusinessDay(LocalDate day) {
    DayOfWeek dow = day.getDayOfWeek();
    return dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY;
  }
}
