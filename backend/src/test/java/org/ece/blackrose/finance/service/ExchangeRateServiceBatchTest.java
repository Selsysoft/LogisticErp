package org.ece.blackrose.finance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.ece.blackrose.finance.domain.DailyRateOverride;
import org.ece.blackrose.finance.domain.ExchangeRate;
import org.ece.blackrose.finance.repository.DailyRateOverrideRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.ExchangeRateRepository;
import org.ece.blackrose.tenant.TenantSettings;
import org.junit.jupiter.api.Test;

/**
 * D-28: toplu kur çözümü {@link ExchangeRateService#findRates} her gün için tekil {@link
 * ExchangeRateService#findRate} ile aynı sonucu verir (elle kur > TCMB'nin gün ya da öncesindeki
 * son kuru > yok).
 */
class ExchangeRateServiceBatchTest {

  private static final LocalDate D1 = LocalDate.of(2026, 3, 1);
  private static final LocalDate D2 = LocalDate.of(2026, 3, 2);
  private static final LocalDate D3 = LocalDate.of(2026, 3, 3);
  private static final LocalDate D5 = LocalDate.of(2026, 3, 5);

  private final ExchangeRateRepository rates = mock(ExchangeRateRepository.class);
  private final DailyRateOverrideRepository overrides = mock(DailyRateOverrideRepository.class);
  private final ExchangeRateService service =
      new ExchangeRateService(rates, overrides, mock(TenantSettings.class));

  @Test
  void manualOverridesThenLatestTcmbOnOrBeforeEachDay() {
    DailyRateOverride manual = new DailyRateOverride(D3, "EUR");
    manual.set(new BigDecimal("40"), "test", Instant.EPOCH);
    when(overrides.findByCurrencyAndRateDateBetween("EUR", D1, D5)).thenReturn(List.of(manual));
    when(rates.findFirstByCurrencyAndRateDateLessThanEqualOrderByRateDateDesc("EUR", D1))
        .thenReturn(
            Optional.of(new ExchangeRate("EUR", D1.minusDays(3), new BigDecimal("30"), "T")));
    when(rates.findByCurrencyAndRateDateBetween("EUR", D1, D5))
        .thenReturn(List.of(new ExchangeRate("EUR", D2, new BigDecimal("32"), "T")));

    Map<LocalDate, Optional<BigDecimal>> result = service.findRates("EUR", Set.of(D1, D2, D3, D5));

    // D1: aralık öncesindeki son kur; D2: o günün kuru; D3: elle kur; D5: D2'den kalan kur.
    assertThat(result.get(D1)).contains(new BigDecimal("30"));
    assertThat(result.get(D2)).contains(new BigDecimal("32"));
    assertThat(result.get(D3)).contains(new BigDecimal("40"));
    assertThat(result.get(D5)).contains(new BigDecimal("32"));
  }

  @Test
  void noRateBeforeDayIsEmpty() {
    when(overrides.findByCurrencyAndRateDateBetween(any(), any(), any())).thenReturn(List.of());
    when(rates.findFirstByCurrencyAndRateDateLessThanEqualOrderByRateDateDesc("USD", D1))
        .thenReturn(Optional.empty());
    when(rates.findByCurrencyAndRateDateBetween("USD", D1, D2))
        .thenReturn(List.of(new ExchangeRate("USD", D2, new BigDecimal("33"), "T")));

    Map<LocalDate, Optional<BigDecimal>> result = service.findRates("USD", Set.of(D1, D2));

    assertThat(result.get(D1)).isEmpty();
    assertThat(result.get(D2)).contains(new BigDecimal("33"));
  }

  @Test
  void localCurrencyAndEmptyDaysNeedNoQuery() {
    assertThat(service.findRates("TRY", Set.of(D1, D2)))
        .containsEntry(D1, Optional.of(BigDecimal.ONE))
        .containsEntry(D2, Optional.of(BigDecimal.ONE));
    assertThat(service.findRates("EUR", Set.of())).isEmpty();
    verifyNoInteractions(rates, overrides);
  }
}
