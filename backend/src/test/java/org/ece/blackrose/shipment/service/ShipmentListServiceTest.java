package org.ece.blackrose.shipment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.ece.blackrose.common.completeness.CompletenessService;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.finance.service.ExchangeRateService.Conversion;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.shipment.repository.ShipmentListQuery;
import org.ece.blackrose.shipment.repository.ShipmentListQuery.Estimate;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.tenant.TenantClock;
import org.junit.jupiter.api.Test;

/** P4-B1b: liste alt toplamında faturasız sefer geliri yükleme günü kuruyla tahmin edilir. */
class ShipmentListServiceTest {

  private static final LocalDate DAY = LocalDate.of(2026, 11, 20);
  private static final Instant AT = Instant.parse("2026-11-20T09:00:00Z");

  private final ShipmentListQuery query = mock(ShipmentListQuery.class);
  private final BranchScopeService scope = mock(BranchScopeService.class);
  private final TenantClock clock = mock(TenantClock.class);
  private final ExchangeRateService rates = mock(ExchangeRateService.class);
  private final ShipmentListService service =
      new ShipmentListService(
          query,
          mock(ShipmentRepository.class),
          scope,
          clock,
          rates,
          mock(CompletenessService.class));

  @Test
  void estimatesForeignCurrencyAtPickupDayRateAndCountsUnpriced() {
    when(scope.filter(null, null)).thenReturn(new BranchFilter(null, true, List.of()));
    when(clock.dateOf(AT)).thenReturn(DAY);
    when(query.totals(any()))
        .thenReturn(
            new ShipmentListQuery.Totals(
                new BigDecimal("500"),
                new BigDecimal("300"),
                List.of(
                    new Estimate("EUR", new BigDecimal("10"), AT),
                    new Estimate("EUR", new BigDecimal("20"), AT),
                    new Estimate("USD", new BigDecimal("99"), AT))));
    when(rates.findRates("EUR", Set.of(DAY)))
        .thenReturn(Map.of(DAY, Optional.of(new BigDecimal("35"))));
    when(rates.findRates("USD", Set.of(DAY))).thenReturn(Map.of(DAY, Optional.empty()));
    when(rates.convert(any(Money.class), eq(DAY), eq(new BigDecimal("35"))))
        .thenAnswer(
            inv -> {
              Money money = inv.getArgument(0);
              return new Conversion(
                  new BigDecimal("35"), DAY, money.amount().multiply(new BigDecimal("35")));
            });

    ShipmentListService.Totals totals =
        service.totals(
            new ShipmentListService.Filter(
                null, null, null, null, null, null, null, null, null, null, null));

    // 500 fatura + (10 + 20) × 35 = 1550; USD kuru yok → gelire katılmaz, sayılır.
    assertThat(totals.revenueTl()).isEqualByComparingTo("1550");
    assertThat(totals.costTl()).isEqualByComparingTo("300");
    assertThat(totals.marginTl()).isEqualByComparingTo("1250");
    assertThat(totals.unpricedShipments()).isEqualTo(1);
    // D-28: kur para birimi başına bir kez, toplu okunur; tekil okuma yok.
    verify(rates, times(1)).findRates("EUR", Set.of(DAY));
    verify(rates, never()).findRate(any(), any());
  }
}
