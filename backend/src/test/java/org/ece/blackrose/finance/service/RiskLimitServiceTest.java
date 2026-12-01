package org.ece.blackrose.finance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.common.money.MoneyRounding;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.domain.AccountCompanyLimit;
import org.ece.blackrose.finance.domain.ApprovalTypes.RiskApprovalStatus;
import org.ece.blackrose.finance.domain.ApprovalTypes.RiskScope;
import org.ece.blackrose.finance.domain.ApprovalTypes.RiskSubject;
import org.ece.blackrose.finance.domain.RiskLimitApproval;
import org.ece.blackrose.finance.repository.AccountRepositories.AccountCompanyLimitRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.finance.repository.RiskLimitRepositories.RiskBalanceRow;
import org.ece.blackrose.finance.repository.RiskLimitRepositories.RiskLimitApprovalRepository;
import org.ece.blackrose.finance.service.RiskLimitService.Operation;
import org.ece.blackrose.finance.web.RiskLimitDtos.RiskLimitCheck;
import org.ece.blackrose.finance.web.RiskLimitDtos.RiskLimitSummary;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.tenant.TenantClock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * P3 K7 risk limiti: toplam (tüm şirketler) ve şirket kapsamı, kur çevirme, kur yokken
 * "bilinmiyor", limitsiz cari, onay kaydının kaynak başına tekliği, karar kuralları ve maske.
 */
class RiskLimitServiceTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);
  private static final UUID COMPANY_A = UUID.randomUUID();
  private static final UUID COMPANY_B = UUID.randomUUID();
  private static final UUID BRANCH_A = UUID.randomUUID();

  private AccountRepository accounts;
  private AccountCompanyLimitRepository companyLimits;
  private RiskLimitApprovalRepository approvals;
  private ExchangeRateService rates;
  private AccountAccess access;
  private BranchScopeService scope;
  private CompanyResolver companies;
  private RiskLimitService service;

  @BeforeEach
  void setUp() {
    accounts = mock(AccountRepository.class);
    companyLimits = mock(AccountCompanyLimitRepository.class);
    approvals = mock(RiskLimitApprovalRepository.class);
    rates = mock(ExchangeRateService.class);
    access = mock(AccountAccess.class);
    scope = mock(BranchScopeService.class);
    companies = mock(CompanyResolver.class);
    TenantClock clock = mock(TenantClock.class);
    when(clock.today()).thenReturn(TODAY);
    when(rates.currentRounding()).thenReturn(new MoneyRounding(2, RoundingMode.HALF_UP));
    when(rates.findRate(eq("TRY"), any())).thenReturn(Optional.of(BigDecimal.ONE));
    when(companies.companyOf(BRANCH_A)).thenReturn(COMPANY_A);
    when(approvals.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
    when(approvals.save(any())).thenAnswer(inv -> inv.getArgument(0));
    service =
        new RiskLimitService(
            accounts, companyLimits, approvals, rates, access, scope, companies, clock);
  }

  @AfterEach
  void clear() {
    SecurityContextHolder.clearContext();
  }

  // --- hesap

  @Test
  void limitsizCaridaBakiyeSorgulanmazVeUyariYok() {
    Account account = account(null, null);
    RiskLimitSummary summary = service.evaluate(account, COMPANY_A, money("500", "TRY"), "", null);
    assertThat(summary.limited()).isFalse();
    assertThat(summary.exceeded()).isFalse();
    assertThat(summary.checks()).isEmpty();
    assertThat(summary.amount()).isEqualByComparingTo("500");
    verify(approvals, never()).balances(any(), anyString(), any());
  }

  @Test
  void toplamKapsamTumSirketlerinBakiyesiyleKarsilastirilir() {
    Account account = account("1000", null);
    balances(account, row(COMPANY_A, "TRY", "700"), row(COMPANY_B, "TRY", "200"));

    RiskLimitSummary summary = service.evaluate(account, COMPANY_A, money("200", "TRY"), "", null);

    assertThat(summary.limited()).isTrue();
    assertThat(summary.exceeded()).isTrue();
    assertThat(summary.currency()).isEqualTo("TRY");
    assertThat(summary.checks()).hasSize(1);
    RiskLimitCheck total = summary.checks().get(0);
    assertThat(total.scope()).isEqualTo(RiskScope.TOTAL);
    assertThat(total.companyId()).isNull();
    assertThat(total.currentBalance()).isEqualByComparingTo("900");
    assertThat(total.projected()).isEqualByComparingTo("1100");
    assertThat(total.excess()).isEqualByComparingTo("100");

    // Sınırda (öngörü = limit) aşım yok.
    RiskLimitSummary edge = service.evaluate(account, COMPANY_A, money("100", "TRY"), "", null);
    assertThat(edge.exceeded()).isFalse();
    assertThat(edge.checks().get(0).excess()).isEqualByComparingTo("0");
  }

  @Test
  void sirketLimitiVarsaYalnizOSirketinBakiyesiAyricaDenetlenir() {
    Account account = account("10000", null);
    companyLimit(account, "500");
    balances(account, row(COMPANY_A, "TRY", "400"), row(COMPANY_B, "TRY", "3000"));

    RiskLimitSummary summary = service.evaluate(account, COMPANY_A, money("200", "TRY"), "", null);

    assertThat(summary.exceeded()).isTrue();
    assertThat(summary.checks())
        .extracting(RiskLimitCheck::scope)
        .containsExactly(RiskScope.TOTAL, RiskScope.COMPANY);
    RiskLimitCheck total = summary.checks().get(0);
    assertThat(total.exceeded()).isFalse();
    assertThat(total.currentBalance()).isEqualByComparingTo("3400");
    RiskLimitCheck company = summary.checks().get(1);
    assertThat(company.companyId()).isEqualTo(COMPANY_A);
    assertThat(company.currentBalance()).isEqualByComparingTo("400");
    assertThat(company.projected()).isEqualByComparingTo("600");
    assertThat(company.excess()).isEqualByComparingTo("100");
    assertThat(company.exceeded()).isTrue();
  }

  @Test
  void yalnizSirketLimitiVarsaToplamDenetimiYok() {
    Account account = account(null, null);
    companyLimit(account, "50");
    balances(account, row(COMPANY_B, "TRY", "9000"));

    RiskLimitSummary summary = service.evaluate(account, COMPANY_A, null, "", null);

    assertThat(summary.checks())
        .extracting(RiskLimitCheck::scope)
        .containsExactly(RiskScope.COMPANY);
    assertThat(summary.checks().get(0).currentBalance()).isEqualByComparingTo("0");
    assertThat(summary.amount()).isEqualByComparingTo("0");
    assertThat(summary.exceeded()).isFalse();
  }

  @Test
  void farkliParaBirimleriGununKuruylaLimitParaBirimineCevrilir() {
    Account account = account("120", "USD");
    when(rates.findRate(eq("USD"), eq(TODAY))).thenReturn(Optional.of(bd("30")));
    when(rates.findRate(eq("EUR"), eq(TODAY))).thenReturn(Optional.of(bd("33")));
    balances(account, row(COMPANY_A, "TRY", "3000"), row(COMPANY_A, "USD", "5"));

    RiskLimitSummary summary = service.evaluate(account, null, money("10", "EUR"), "", null);

    assertThat(summary.currency()).isEqualTo("USD");
    assertThat(summary.amount()).isEqualByComparingTo("11");
    RiskLimitCheck total = summary.checks().get(0);
    assertThat(total.currentBalance()).isEqualByComparingTo("105");
    assertThat(total.projected()).isEqualByComparingTo("116");
    assertThat(summary.exceeded()).isFalse();
    assertThat(summary.rateMissing()).isFalse();
  }

  @Test
  void kurYoksaHesapBilinmiyorVeAsimSayilmaz() {
    Account account = account("10", null);
    when(rates.findRate(eq("EUR"), any())).thenReturn(Optional.empty());
    balances(account, row(COMPANY_A, "EUR", "1000"), row(COMPANY_A, "TRY", "5"));

    RiskLimitSummary summary = service.evaluate(account, COMPANY_A, money("1", "TRY"), "", null);

    assertThat(summary.rateMissing()).isTrue();
    assertThat(summary.missingCurrencies()).containsExactly("EUR");
    assertThat(summary.exceeded()).isFalse();
    RiskLimitCheck total = summary.checks().get(0);
    assertThat(total.limit()).isEqualByComparingTo("10");
    assertThat(total.currentBalance()).isNull();
    assertThat(total.projected()).isNull();
    assertThat(total.excess()).isNull();
  }

  // --- işlem etkisi

  @Test
  void asimdaKaynakBasinaTekOnayKaydiAcilir() {
    login(UUID.randomUUID(), "FINANCIAL_VIEW");
    Account account = account("100", null);
    found(account);
    balances(account, row(COMPANY_A, "TRY", "90"));
    UUID invoice = UUID.randomUUID();
    Operation operation =
        new Operation(
            RiskSubject.FREIGHT_INVOICE,
            invoice,
            "NF-1",
            account.getId(),
            BRANCH_A,
            money("50", "TRY"),
            "FREIGHT_INVOICE");

    RiskLimitSummary first = service.guard(operation);

    assertThat(first.exceeded()).isTrue();
    assertThat(first.approvalId()).isNotNull();
    assertThat(first.checks().get(0).excess()).isEqualByComparingTo("40");
    verify(approvals).balances(account.getId(), "FREIGHT_INVOICE", invoice);
    var saved = org.mockito.ArgumentCaptor.forClass(RiskLimitApproval.class);
    verify(approvals).saveAndFlush(saved.capture());
    RiskLimitApproval approval = saved.getValue();
    assertThat(approval.getStatus()).isEqualTo(RiskApprovalStatus.PENDING);
    assertThat(approval.getCompanyId()).isEqualTo(COMPANY_A);
    assertThat(approval.getScope()).isEqualTo(RiskScope.TOTAL);
    assertThat(approval.getExcessAmount()).isEqualByComparingTo("40");
    assertThat(approval.getOperationAmount()).isEqualByComparingTo("50");
    assertThat(approval.getReferenceNo()).isEqualTo("NF-1");
    assertThat(approval.getDescription()).contains("tüm şirketler").contains("aşım 40");

    // İkinci denetim aynı kaydı döner; yeni kayıt açılmaz.
    when(approvals.findBySourceTypeAndSourceIdAndDeletedFalse(RiskSubject.FREIGHT_INVOICE, invoice))
        .thenReturn(Optional.of(approval));
    RiskLimitSummary second = service.guard(operation);
    assertThat(second.approvalId()).isEqualTo(approval.getId());
    verify(approvals, times(1)).saveAndFlush(any());
  }

  @Test
  void sirketAsimindaKayitSirketKapsaminiTasirVeMaskelenir() {
    login(UUID.randomUUID(), "SHIPMENT_DISPATCH");
    Account account = account(null, null);
    found(account);
    companyLimit(account, "10");
    balances(account, row(COMPANY_A, "TRY", "5"));

    RiskLimitSummary warning =
        service.guard(
            new Operation(
                RiskSubject.SHIPMENT,
                UUID.randomUUID(),
                "S-1",
                account.getId(),
                BRANCH_A,
                money("20", "TRY"),
                null));

    assertThat(warning.exceeded()).isTrue();
    assertThat(warning.amount()).isNull();
    assertThat(warning.checks().get(0).limit()).isNull();
    assertThat(warning.checks().get(0).excess()).isNull();
    assertThat(warning.checks().get(0).exceeded()).isTrue();
    verify(approvals).balances(eq(account.getId()), eq(""), any());
  }

  @Test
  void asilmayanKurYokVeCariYokDurumlarindaOnayAcilmaz() {
    Account account = account("1000", null);
    found(account);
    balances(account, row(COMPANY_A, "TRY", "10"));
    Operation fine =
        new Operation(
            RiskSubject.SHIPMENT,
            UUID.randomUUID(),
            "S-2",
            account.getId(),
            BRANCH_A,
            money("10", "TRY"),
            null);
    assertThat(service.guard(fine)).isNull();

    Operation foreign =
        new Operation(
            RiskSubject.SHIPMENT,
            UUID.randomUUID(),
            "S-3",
            account.getId(),
            BRANCH_A,
            money("10", "GBP"),
            null);
    when(rates.findRate(eq("GBP"), any())).thenReturn(Optional.empty());
    RiskLimitSummary unknown = service.guard(foreign);
    assertThat(unknown.rateMissing()).isTrue();
    assertThat(unknown.approvalId()).isNull();

    Account unlimited = account(null, null);
    found(unlimited);
    assertThat(
            service.guard(
                new Operation(
                    RiskSubject.SHIPMENT,
                    UUID.randomUUID(),
                    "S-4",
                    unlimited.getId(),
                    BRANCH_A,
                    money("10", "TRY"),
                    null)))
        .isNull();
    assertThat(
            service.guard(
                new Operation(
                    RiskSubject.SHIPMENT,
                    UUID.randomUUID(),
                    "S-5",
                    UUID.randomUUID(),
                    BRANCH_A,
                    money("10", "TRY"),
                    null)))
        .isNull();
    assertThat(
            service.guard(
                new Operation(
                    RiskSubject.SHIPMENT,
                    UUID.randomUUID(),
                    "S-6",
                    account.getId(),
                    BRANCH_A,
                    null,
                    null)))
        .isNull();
    verify(approvals, never()).saveAndFlush(any());
  }

  // --- bilgi ucu

  @Test
  void bilgiOzetiSirketKapsaminiDenetlerTutariDogrularVeMaskeler() {
    Account account = account("100", null);
    UUID accountId = account.getId();
    when(access.readable(accountId)).thenReturn(account);
    balances(account, row(COMPANY_A, "TRY", "80"));

    login(UUID.randomUUID(), "FINANCE_VIEW", "FINANCIAL_VIEW");
    RiskLimitSummary visible = service.summary(account.getId(), COMPANY_A, bd("30"), null);
    verify(scope).requireCompanyVisible(COMPANY_A);
    assertThat(visible.exceeded()).isTrue();
    assertThat(visible.checks().get(0).projected()).isEqualByComparingTo("110");
    verify(approvals).balances(account.getId(), "", BranchFilter.NONE);

    RiskLimitSummary noAmount = service.summary(account.getId(), null, null, null);
    assertThat(noAmount.exceeded()).isFalse();
    assertThat(noAmount.amount()).isEqualByComparingTo("0");

    login(UUID.randomUUID(), "SHIPMENT_DISPATCH");
    RiskLimitSummary masked = service.summary(account.getId(), null, bd("30"), "TRY");
    assertThat(masked.exceeded()).isTrue();
    assertThat(masked.amount()).isNull();
    assertThat(masked.checks().get(0).currentBalance()).isNull();
    assertThat(masked.checks().get(0).limit()).isNull();

    assertThatThrownBy(() -> service.summary(account.getId(), null, bd("-1"), null))
        .extracting(ex -> ((BusinessException) ex).getCode())
        .isEqualTo("RISK_AMOUNT_INVALID");
    assertThatThrownBy(() -> service.summary(account.getId(), null, bd("1"), "ZZZ"))
        .extracting(ex -> ((BusinessException) ex).getCode())
        .isEqualTo("CURRENCY_INVALID");
  }

  // --- karar

  @Test
  void kararKurallari() {
    UUID me = UUID.randomUUID();
    login(me, "FINANCE_APPROVE");
    RiskLimitApproval approval = approval();
    when(approvals.findForUpdate(approval.getId())).thenReturn(Optional.of(approval));
    assertThat(service.lock(approval.getId())).containsSame(approval);

    assertThatThrownBy(() -> service.decide(approval.getId(), false, "  "))
        .extracting(ex -> ((BusinessException) ex).getCode())
        .isEqualTo("REJECT_REASON_REQUIRED");

    RiskLimitApproval approved = service.decide(approval.getId(), true, " Tamam ");
    assertThat(approved.getStatus()).isEqualTo(RiskApprovalStatus.APPROVED);
    assertThat(approved.getDecidedBy()).isEqualTo(me);
    assertThat(approved.getDecidedAt()).isNotNull();
    assertThat(approved.getDecisionNote()).isEqualTo("Tamam");

    assertThatThrownBy(() -> service.decide(approval.getId(), false, "Geç"))
        .extracting(ex -> ((BusinessException) ex).getCode())
        .isEqualTo("APPROVAL_STATE_INVALID");

    RiskLimitApproval other = approval();
    when(approvals.findForUpdate(other.getId())).thenReturn(Optional.of(other));
    RiskLimitApproval rejected = service.decide(other.getId(), false, "Riskli");
    assertThat(rejected.getStatus()).isEqualTo(RiskApprovalStatus.REJECTED);
    assertThat(rejected.getDecisionNote()).isEqualTo("Riskli");

    UUID missing = UUID.randomUUID();
    when(approvals.findForUpdate(missing)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.decide(missing, true, null))
        .extracting(ex -> ((BusinessException) ex).getCode())
        .isEqualTo("APPROVAL_NOT_FOUND");
  }

  // --- yardımcılar

  private static Account account(String riskLimit, String currency) {
    Account account = mock(Account.class);
    UUID id = UUID.randomUUID();
    when(account.getId()).thenReturn(id);
    when(account.getRiskLimit()).thenReturn(riskLimit == null ? null : bd(riskLimit));
    when(account.getDefaultCurrency()).thenReturn(currency);
    return account;
  }

  private void found(Account account) {
    UUID id = account.getId();
    when(accounts.findById(id)).thenReturn(Optional.of(account));
  }

  private void companyLimit(Account account, String riskLimit) {
    UUID id = account.getId();
    AccountCompanyLimit limit = new AccountCompanyLimit(id, COMPANY_A, null, bd(riskLimit));
    when(companyLimits.findByAccountIdAndCompanyId(id, COMPANY_A)).thenReturn(Optional.of(limit));
  }

  private void balances(Account account, RiskBalanceRow... rows) {
    UUID id = account.getId();
    when(approvals.balances(eq(id), anyString(), any())).thenReturn(List.of(rows));
  }

  private static RiskBalanceRow row(UUID companyId, String currency, String balance) {
    return new RiskBalanceRow() {
      @Override
      public UUID getCompanyId() {
        return companyId;
      }

      @Override
      public String getCurrency() {
        return currency;
      }

      @Override
      public BigDecimal getBalance() {
        return bd(balance);
      }
    };
  }

  private static RiskLimitApproval approval() {
    return new RiskLimitApproval(
        new RiskLimitApproval.Source(
            RiskSubject.SHIPMENT, UUID.randomUUID(), "S-9", UUID.randomUUID(), COMPANY_A, BRANCH_A),
        new RiskLimitApproval.Breach(
            RiskScope.TOTAL,
            "TRY",
            bd("100"),
            bd("90"),
            bd("140"),
            bd("40"),
            bd("50"),
            "TRY",
            "Risk limiti aşıldı"),
        UUID.randomUUID(),
        Instant.now());
  }

  private static Money money(String amount, String currency) {
    return new Money(bd(amount), currency);
  }

  private static BigDecimal bd(String value) {
    return new BigDecimal(value);
  }

  private static void login(UUID id, String... permissions) {
    AuthenticatedUser user =
        new AuthenticatedUser(id, "u@test", UUID.randomUUID(), Instant.now().plusSeconds(60));
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                user,
                null,
                List.of(permissions).stream().map(SimpleGrantedAuthority::new).toList()));
  }
}
