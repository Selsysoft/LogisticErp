package org.ece.blackrose.finance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.domain.DailyRateOverride;
import org.ece.blackrose.finance.domain.ExchangeRate;
import org.ece.blackrose.finance.domain.RateOrigin;
import org.ece.blackrose.finance.repository.DailyRateOverrideRepository;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.junit.jupiter.api.Test;

class DailyRateServiceTest {

  private static final LocalDate DAY = LocalDate.of(2026, 11, 20);
  private static final Instant NOW = Instant.parse("2026-11-20T09:00:00Z");

  private final DailyRateOverrideRepository overrides = mock(DailyRateOverrideRepository.class);
  private final ExchangeRateService rates = mock(ExchangeRateService.class);
  private final AuditService audit = mock(AuditService.class);
  private final DailyRateService service =
      new DailyRateService(overrides, rates, audit, Clock.fixed(NOW, ZoneOffset.UTC));

  @Test
  void elleKurYokkenTcmbGecerli() {
    when(overrides.findByRateDateAndCurrency(DAY, "USD")).thenReturn(Optional.empty());
    when(rates.tcmbRate("USD", DAY))
        .thenReturn(
            Optional.of(new ExchangeRate("USD", DAY.minusDays(1), new BigDecimal("34"), "TCMB")));

    var view = service.get(DAY, " usd ");

    assertThat(view.currency()).isEqualTo("USD");
    assertThat(view.tcmbRate()).isEqualByComparingTo("34");
    assertThat(view.tcmbRateDate()).isEqualTo(DAY.minusDays(1));
    assertThat(view.overrideRate()).isNull();
    assertThat(view.effectiveRate()).isEqualByComparingTo("34");
    assertThat(view.effectiveSource()).isEqualTo(RateOrigin.TCMB);
  }

  @Test
  void hicKurYoksaGecerliKurBos() {
    when(overrides.findByRateDateAndCurrency(DAY, "EUR")).thenReturn(Optional.empty());
    when(rates.tcmbRate("EUR", DAY)).thenReturn(Optional.empty());

    var view = service.get(DAY, "EUR");

    assertThat(view.tcmbRate()).isNull();
    assertThat(view.tcmbRateDate()).isNull();
    assertThat(view.effectiveRate()).isNull();
    assertThat(view.effectiveSource()).isNull();
  }

  @Test
  void yeniElleKurKaydedilirVeDenetlenir() {
    when(overrides.findByRateDateAndCurrency(DAY, "USD")).thenReturn(Optional.empty());
    when(rates.tcmbRate("USD", DAY)).thenReturn(Optional.empty());

    var view = service.set(DAY, "USD", new BigDecimal("35.5"));

    assertThat(view.overrideRate()).isEqualByComparingTo("35.5");
    assertThat(view.effectiveSource()).isEqualTo(RateOrigin.DAILY_OVERRIDE);
    assertThat(view.setBy()).isEqualTo("system");
    assertThat(view.setAt()).isEqualTo(NOW);
    verify(overrides).save(any(DailyRateOverride.class));
    verify(audit).record(AuditEvent.DAILY_RATE_SET, "USD:" + DAY, "- -> 35.5");
  }

  @Test
  void degisenKurEskiDegerleDenetlenirAyniKurYazilmaz() {
    DailyRateOverride existing = new DailyRateOverride(DAY, "USD");
    existing.set(new BigDecimal("35"), "a@b.test", NOW.minusSeconds(60));
    when(overrides.findByRateDateAndCurrency(DAY, "USD")).thenReturn(Optional.of(existing));
    when(rates.tcmbRate("USD", DAY)).thenReturn(Optional.empty());

    service.set(DAY, "USD", new BigDecimal("35.000"));
    verify(audit, never()).record(any(), anyString(), anyString());

    service.set(DAY, "USD", new BigDecimal("36"));
    verify(audit).record(AuditEvent.DAILY_RATE_SET, "USD:" + DAY, "35 -> 36");
    assertThat(existing.getRate()).isEqualByComparingTo("36");
    assertThat(existing.getRateDate()).isEqualTo(DAY);
    assertThat(existing.getCurrency()).isEqualTo("USD");
    assertThat(existing.getId()).isNotNull();
  }

  @Test
  void gecersizKurVeParaBirimiReddedilir() {
    assertThatThrownBy(() -> service.set(DAY, "USD", BigDecimal.ZERO))
        .isInstanceOfSatisfying(
            BusinessException.class, e -> assertThat(e.getCode()).isEqualTo("RATE_INVALID"));
    assertThatThrownBy(() -> service.set(DAY, "USD", null)).isInstanceOf(BusinessException.class);
    for (String bad : new String[] {"TRY", "US", null, "U5D"}) {
      assertThatThrownBy(() -> service.get(DAY, bad))
          .isInstanceOfSatisfying(
              BusinessException.class,
              e -> assertThat(e.getCode()).isEqualTo("RATE_CURRENCY_INVALID"));
    }
  }
}
