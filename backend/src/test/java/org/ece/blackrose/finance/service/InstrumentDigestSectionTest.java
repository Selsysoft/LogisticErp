package org.ece.blackrose.finance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.domain.FinanceTypes.InstrumentDirection;
import org.ece.blackrose.finance.domain.FinanceTypes.InstrumentKind;
import org.ece.blackrose.finance.domain.FinanceTypes.InstrumentStatus;
import org.ece.blackrose.finance.domain.Instrument;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.finance.service.InstrumentDigestSection.DueInstrumentRepository;
import org.ece.blackrose.notification.DigestSection.Content;
import org.ece.blackrose.notification.NotificationTopic;
import org.ece.blackrose.organization.BranchFilter;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

/** Çek/senet vadesi özet bölümü: başlık, gecikme ve personel carisi adının gizlenmesi. */
class InstrumentDigestSectionTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 11, 26);

  private final DueInstrumentRepository instruments = mock(DueInstrumentRepository.class);
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final InstrumentDigestSection section =
      new InstrumentDigestSection(instruments, accounts);

  @Test
  void bosIseBolumYok() {
    stub(List.of(), 0);
    assertThat(section.topic()).isEqualTo(NotificationTopic.INSTRUMENT_DUE);
    assertThat(section.build(TODAY, BranchFilter.all(null))).isEmpty();
  }

  @Test
  void geciktirilenVePersonelCarisiAyriGosterilir() {
    Account employee = mock(Account.class);
    UUID employeeId = UUID.randomUUID();
    when(employee.getId()).thenReturn(employeeId);
    when(employee.getName()).thenReturn("Ali Personel");
    when(employee.getType()).thenReturn(AccountType.EMPLOYEE);
    Instrument late =
        instrument(InstrumentKind.NOTE, InstrumentDirection.ISSUED, employeeId, TODAY.minusDays(2));
    Instrument soon =
        instrument(
            InstrumentKind.CHECK,
            InstrumentDirection.RECEIVED,
            UUID.randomUUID(),
            TODAY.plusDays(5));
    stub(List.of(late, soon), 1);
    when(accounts.findAllById(any())).thenReturn(List.of(employee));

    Optional<Content> hidden = section.build(TODAY, BranchFilter.all(null), false);
    assertThat(hidden).isPresent();
    assertThat(hidden.get().title()).isEqualTo("Vadesi yaklaşan çek/senet: 2, 1 tanesi gecikmiş");
    assertThat(hidden.get().path()).isEqualTo("/finance/instruments");
    assertThat(hidden.get().lines())
        .containsExactly(
            "Verilen senet N1 — Cari — 10 TRY, vade 24.11.2026 (GECİKMİŞ)",
            "Alınan çek N1 — Cari — 10 TRY, vade 01.12.2026");

    assertThat(section.build(TODAY, BranchFilter.all(null)).orElseThrow().lines().get(0))
        .contains("Ali Personel");
  }

  @Test
  void etiketler() {
    assertThat(InstrumentDigestSection.label(InstrumentKind.CHECK, InstrumentDirection.ISSUED))
        .isEqualTo("Verilen çek");
    assertThat(InstrumentDigestSection.label(InstrumentKind.NOTE, InstrumentDirection.RECEIVED))
        .isEqualTo("Alınan senet");
  }

  private void stub(List<Instrument> rows, long overdue) {
    Page<Instrument> page = new PageImpl<>(rows);
    when(instruments.dueBefore(
            eq(TODAY.plusDays(8)),
            any(),
            any(),
            anyCollection(),
            anyCollection(),
            any(),
            anyBoolean(),
            anyCollection(),
            any(Pageable.class)))
        .thenReturn(page);
    when(instruments.countDueBefore(
            eq(TODAY),
            any(),
            any(),
            anyCollection(),
            anyCollection(),
            any(),
            anyBoolean(),
            anyCollection()))
        .thenReturn(overdue);
  }

  private static Instrument instrument(
      InstrumentKind kind, InstrumentDirection direction, UUID account, LocalDate due) {
    return new Instrument(
        kind,
        direction,
        "N1",
        "Banka",
        account,
        UUID.randomUUID(),
        UUID.randomUUID(),
        new Money(BigDecimal.TEN, "TRY"),
        due,
        direction == InstrumentDirection.RECEIVED
            ? InstrumentStatus.PORTFOLIO
            : InstrumentStatus.ISSUED);
  }
}
