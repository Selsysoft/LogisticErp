package org.ece.blackrose.fleet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.service.LedgerSupport.Period;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

class LedgerSupportTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 11, 23);

  @Test
  void turSuzgeciBosHepsiGiderTekTurGecersiz() {
    assertThat(LedgerEntryType.parse(null)).containsAll(List.of(LedgerEntryType.values()));
    assertThat(LedgerEntryType.parse(" ")).hasSize(LedgerEntryType.values().length);
    assertThat(LedgerEntryType.parse("expense"))
        .contains(LedgerEntryType.FUEL, LedgerEntryType.TRIP_COST)
        .doesNotContain(
            LedgerEntryType.TRIP, LedgerEntryType.COST_SHARE, LedgerEntryType.DRIVER_ADVANCE);
    assertThat(LedgerEntryType.parse("fuel")).containsExactly(LedgerEntryType.FUEL);
    assertThatThrownBy(() -> LedgerEntryType.parse("YOK"))
        .isInstanceOfSatisfying(
            BusinessException.class,
            ex -> assertThat(ex.getCode()).isEqualTo("LEDGER_TYPE_INVALID"));
  }

  @Test
  void donemVarsayilanSonOnikiAyTersAralikHata() {
    Period period = LedgerSupport.period(null, null, TODAY);
    assertThat(period.to()).isEqualTo(TODAY);
    assertThat(period.from()).isEqualTo(TODAY.minusDays(365));
    assertThat(LedgerSupport.period(TODAY.minusDays(3), TODAY.minusDays(1), TODAY).to())
        .isEqualTo(TODAY.minusDays(1));
    assertThatThrownBy(() -> LedgerSupport.period(TODAY, TODAY.minusDays(1), TODAY))
        .isInstanceOfSatisfying(
            BusinessException.class, ex -> assertThat(ex.getCode()).isEqualTo("PERIOD_INVALID"));
  }

  @Test
  void siralamaEnYeniOnceSayfaSinirlariVeGiderToplami() {
    List<LedgerEntry> entries =
        List.of(
            entry(TODAY.minusDays(2), LedgerEntryType.FUEL, "100"),
            entry(TODAY, LedgerEntryType.TRIP, null),
            entry(TODAY.minusDays(1), LedgerEntryType.COST_SHARE, "40"),
            entry(TODAY.minusDays(1), LedgerEntryType.MAINTENANCE, "25"));
    var first = LedgerSupport.page(entries, PageRequest.of(0, 3));
    assertThat(first.getContent())
        .extracting(r -> r.type().name())
        .containsExactly("TRIP", "MAINTENANCE", "COST_SHARE");
    var second = LedgerSupport.page(entries, PageRequest.of(1, 3));
    assertThat(second.getContent()).hasSize(1);
    assertThat(LedgerSupport.page(entries, PageRequest.of(5, 3)).getContent()).isEmpty();
    // Yalnız gider türleri toplanır; tutarsız satır atlanır.
    assertThat(LedgerSupport.expenseTotal(entries)).isEqualByComparingTo("125");
  }

  private static LedgerEntry entry(LocalDate date, LedgerEntryType type, String tl) {
    return new LedgerEntry(
        date,
        type,
        UUID.randomUUID(),
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        tl == null ? null : new BigDecimal(tl),
        null);
  }
}
