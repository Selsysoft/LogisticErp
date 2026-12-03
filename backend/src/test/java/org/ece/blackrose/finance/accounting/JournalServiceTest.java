package org.ece.blackrose.finance.accounting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.accounting.AccountingDtos.Journal;
import org.ece.blackrose.finance.accounting.AccountingDtos.JournalLine;
import org.ece.blackrose.finance.accounting.AccountingRepositories.AccountingMappingRepository;
import org.ece.blackrose.finance.accounting.JournalQuery.ExpenseRow;
import org.ece.blackrose.finance.accounting.JournalQuery.PurchaseRow;
import org.ece.blackrose.finance.accounting.JournalQuery.SalesRow;
import org.ece.blackrose.finance.accounting.JournalQuery.SettlementRow;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** DA 13.1/13.10 fiş kuralları: döviz, tevkifat, karşı hesaplar, kur eksikliği, dönem. */
class JournalServiceTest {

  private static final UUID COMPANY = UUID.randomUUID();
  private static final LocalDate DAY = LocalDate.of(2026, 12, 1);

  private JournalQuery query;
  private ExchangeRateService rates;
  private AccountingMappingRepository mappings;
  private JournalService service;

  @BeforeEach
  void setUp() {
    query = mock(JournalQuery.class);
    rates = mock(ExchangeRateService.class);
    mappings = mock(AccountingMappingRepository.class);
    BranchScopeService scope = mock(BranchScopeService.class);
    when(scope.filter(COMPANY, null)).thenReturn(BranchFilter.all(COMPANY));
    when(rates.tlAt(any(), any()))
        .thenAnswer(
            inv ->
                ((BigDecimal) inv.getArgument(0))
                    .multiply(inv.getArgument(1))
                    .setScale(2, RoundingMode.HALF_UP));
    AccountingAccountMapping bank = new AccountingAccountMapping(COMPANY, "BANK");
    bank.update("BANK", "102.01", "Banka");
    when(mappings.findByCompanyIdOrderBySourceKind(COMPANY)).thenReturn(List.of(bank));
    service = new JournalService(query, mappings, rates, scope);
  }

  @Test
  void dovizliBelgelerTlyeCevrilirKurYoksaUyariVeHerFisDengeli() {
    when(query.sales(any(), eq(DAY), eq(DAY)))
        .thenReturn(
            List.of(
                new SalesRow(
                    UUID.randomUUID(),
                    "NF-1",
                    DAY,
                    "Müşteri",
                    "EUR",
                    bd("100"),
                    bd("20"),
                    bd("4"),
                    bd("3500")),
                new SalesRow(
                    UUID.randomUUID(),
                    "NF-2",
                    DAY,
                    "Müşteri",
                    "GBP",
                    bd("0"),
                    bd("0"),
                    bd("0"),
                    null)));
    when(rates.findRate("GBP", DAY)).thenReturn(Optional.empty());
    when(rates.findRate("USD", DAY)).thenReturn(Optional.of(bd("40")));
    when(query.purchases(any(), eq(DAY), eq(DAY)))
        .thenReturn(
            List.of(
                new PurchaseRow(
                    UUID.randomUUID(), "AF-1", DAY, "Tedarikçi", "USD", bd("10"), bd("2")),
                new PurchaseRow(
                    UUID.randomUUID(), "AF-2", DAY, "Tedarikçi", "CHF", bd("10"), bd("2"))));
    when(rates.findRate("CHF", DAY)).thenReturn(Optional.empty());
    when(query.expenses(any(), eq(DAY), eq(DAY)))
        .thenReturn(
            List.of(
                new ExpenseRow(
                    UUID.randomUUID(),
                    null,
                    DAY,
                    "kırt-1",
                    "Kırtasiye",
                    "CASH",
                    null,
                    "TRY",
                    BigDecimal.ONE,
                    bd("50"),
                    bd("10"),
                    bd("2"),
                    bd("1"),
                    "kalem")));
    when(query.settlements(any(), eq(DAY), eq(DAY)))
        .thenReturn(
            List.of(
                new SettlementRow(
                    UUID.randomUUID(),
                    "PAYMENT",
                    "CHECK",
                    "CK-1",
                    DAY,
                    null,
                    false,
                    null,
                    "USD",
                    bd("5"),
                    null,
                    null),
                new SettlementRow(
                    UUID.randomUUID(),
                    "COLLECTION",
                    "BANK",
                    null,
                    DAY,
                    null,
                    false,
                    null,
                    "TRY",
                    bd("7"),
                    bd("7"),
                    null),
                new SettlementRow(
                    UUID.randomUUID(),
                    "PAYMENT",
                    "CASH",
                    null,
                    DAY,
                    null,
                    false,
                    "YAKIT",
                    "XAU",
                    bd("1"),
                    null,
                    null)));
    when(rates.findRate("XAU", DAY)).thenReturn(Optional.empty());

    Journal j = service.build(COMPANY, DAY, DAY);

    assertThat(j.warnings()).hasSize(3);
    assertThat(j.debitTotal()).isEqualByComparingTo(j.creditTotal());
    // Satış: oran 35; KDV 20*35 - tevkifat 4*35 = 560; müşteri 3500 + 560.
    assertThat(line(j, "CUSTOMER_ACCOUNT").debit()).isEqualByComparingTo("4060");
    assertThat(line(j, "VAT_OUT").credit()).isEqualByComparingTo("560");
    assertThat(line(j, "PURCHASE_INVOICE").debit()).isEqualByComparingTo("400");
    assertThat(line(j, "EXPENSE_KIRT_1").debit()).isEqualByComparingTo("51");
    assertThat(line(j, "CASH").credit()).isEqualByComparingTo("59");
    assertThat(line(j, "OTHER_EXPENSE").debit()).isEqualByComparingTo("200");
    assertThat(line(j, "CHECK").credit()).isEqualByComparingTo("200");
    assertThat(line(j, "OTHER_INCOME").credit()).isEqualByComparingTo("7");
    JournalLine bank = line(j, "BANK");
    assertThat(bank.accountCode()).isEqualTo("102.01");
    assertThat(j.missingKinds()).doesNotContain("BANK").contains("CUSTOMER_ACCOUNT");
    assertThat(j.voucherCount()).isEqualTo(5);
  }

  @Test
  void donemVeSirketDogrulanir() {
    assertThatThrownBy(() -> service.build(null, DAY, DAY))
        .isInstanceOf(BusinessException.class)
        .hasFieldOrPropertyWithValue("code", "COMPANY_REQUIRED");
    assertThatThrownBy(() -> service.build(COMPANY, DAY, DAY.minusDays(1)))
        .hasFieldOrPropertyWithValue("code", "PERIOD_INVALID");
    assertThatThrownBy(() -> service.build(COMPANY, null, DAY))
        .hasFieldOrPropertyWithValue("code", "PERIOD_INVALID");
    assertThatThrownBy(() -> service.build(COMPANY, DAY.minusDays(366), DAY))
        .hasFieldOrPropertyWithValue("code", "PERIOD_TOO_LONG");
  }

  @Test
  void yardimcilar() {
    assertThat(JournalService.kindPart(null)).isEqualTo("OTHER");
    assertThat(JournalService.kindPart("mk-001")).isEqualTo("MK_001");
    assertThat(JournalService.fundKind("CHECK")).isEqualTo("CHECK");
    assertThat(JournalService.fundKind("BANK")).isEqualTo("BANK");
    assertThat(JournalService.expenseCounter("ACCOUNT")).isEqualTo("SUPPLIER_ACCOUNT");
    assertThat(JournalService.expenseCounter("BANK")).isEqualTo("BANK");
  }

  private static JournalLine line(Journal j, String kind) {
    return j.lines().stream().filter(l -> l.sourceKind().equals(kind)).findFirst().orElseThrow();
  }

  private static BigDecimal bd(String value) {
    return new BigDecimal(value);
  }
}
