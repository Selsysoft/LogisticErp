package org.ece.blackrose.finance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.ece.blackrose.finance.repository.FinanceRepositories.ExchangeRateRepository;
import org.ece.blackrose.finance.service.RateSource.FetchedRate;
import org.junit.jupiter.api.Test;

/** DA-20b P5b: eksik TCMB kurunun arşivden tamamlanması. */
class RateBackfillTest {

  /** 2026-12-04 Cuma. */
  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-12-04T12:00:00Z"), ZoneId.of("Europe/Istanbul"));

  private final RateSource source = mock(RateSource.class);
  private final ExchangeRateRepository rates = mock(ExchangeRateRepository.class);

  private RateBackfill backfill(boolean enabled) {
    return new RateBackfill(source, rates, enabled, CLOCK, null);
  }

  @Test
  void kurYoksaGunKuruArsivdenCekilir() {
    LocalDate day = LocalDate.of(2026, 10, 7);
    when(source.fetchOn(day))
        .thenReturn(List.of(new FetchedRate("USD", day, new BigDecimal("41"))));

    assertThat(backfill(true).ensure("USD", day, null)).isTrue();
    verify(rates, times(1)).save(any());
  }

  @Test
  void haftaSonuIcinOncekiCumaCekilirYayimsizGunBirKezDenenir() {
    LocalDate sunday = LocalDate.of(2026, 10, 11);
    LocalDate friday = LocalDate.of(2026, 10, 9);
    LocalDate thursday = LocalDate.of(2026, 10, 8);
    when(source.fetchOn(friday)).thenReturn(List.of());
    when(source.fetchOn(thursday))
        .thenReturn(List.of(new FetchedRate("USD", thursday, new BigDecimal("41"))));
    RateBackfill backfill = backfill(true);

    assertThat(backfill.ensure("USD", sunday, null)).isTrue();
    backfill.ensure("USD", sunday, LocalDate.of(2026, 10, 1));

    verify(source, never()).fetchOn(sunday);
    verify(source, times(1)).fetchOn(friday);
  }

  @Test
  void guncelKurVarsaVeyaKapaliysaCekilmez() {
    LocalDate day = LocalDate.of(2026, 10, 7);

    assertThat(backfill(true).ensure("USD", day, LocalDate.of(2026, 10, 6))).isFalse();
    assertThat(backfill(false).ensure("USD", day, null)).isFalse();
    verify(source, never()).fetchOn(any());
  }

  @Test
  void ileriTarihBugunuKullanirKaynakHatasiYutulur() {
    LocalDate today = LocalDate.of(2026, 12, 4);
    when(source.fetchOn(today)).thenThrow(new IllegalStateException("kapalı"));

    assertThat(backfill(true).ensure("USD", LocalDate.of(2027, 1, 10), today.minusDays(5)))
        .isFalse();
    verify(source, times(1)).fetchOn(today);
  }

  @Test
  void acilistaEksikIsGunleriTamamlanir() {
    when(rates.existsByCurrencyAndRateDate(any(), any())).thenReturn(true);
    LocalDate missing = LocalDate.of(2026, 11, 3);
    when(rates.existsByCurrencyAndRateDate("USD", missing)).thenReturn(false);
    when(source.fetchOn(missing))
        .thenReturn(List.of(new FetchedRate("EUR", missing, new BigDecimal("47"))));
    when(rates.existsByCurrencyAndRateDate("EUR", missing)).thenReturn(false);

    backfill(true).backfillOnStartup();

    verify(source, times(1)).fetchOn(any());
    verify(rates, times(1)).save(any());
  }
}
