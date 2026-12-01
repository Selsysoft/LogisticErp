package org.ece.blackrose.finance.service;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.common.money.MoneyRounding;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.domain.AccountCompanyLimit;
import org.ece.blackrose.finance.domain.ApprovalTypes.RiskApprovalStatus;
import org.ece.blackrose.finance.domain.ApprovalTypes.RiskScope;
import org.ece.blackrose.finance.domain.ApprovalTypes.RiskSubject;
import org.ece.blackrose.finance.domain.RiskLimitApproval;
import org.ece.blackrose.finance.domain.RiskLimitApproval.Breach;
import org.ece.blackrose.finance.repository.AccountRepositories.AccountCompanyLimitRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.finance.repository.RiskLimitRepositories.RiskBalanceRow;
import org.ece.blackrose.finance.repository.RiskLimitRepositories.RiskLimitApprovalRepository;
import org.ece.blackrose.finance.web.RiskLimitDtos.RiskLimitCheck;
import org.ece.blackrose.finance.web.RiskLimitDtos.RiskLimitSummary;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Risk limitinin işlem etkisi (P3 K7, DA 11.7 + 11.33). Limit carinin kart risk limitidir ve
 * carinin TÜM şirketlerdeki toplam bakiyesiyle karşılaştırılır; şirkete özel risk limiti ({@link
 * AccountCompanyLimit}) varsa o şirketin bakiyesi ayrıca denetlenir. Limit para birimi carinin
 * varsayılan para birimidir (yoksa TRY); farklı para birimindeki bakiye ve işlem tutarı günün
 * kuruyla ({@link ExchangeRateService#findRate}) çevrilir. Kur yoksa hesap "bilinmiyor" sayılır:
 * uyarı döner ama onay kaydı açılmaz.
 *
 * <p>Saklı bakiye yoktur; bakiye her denetimde defterden tek sorguyla hesaplanır. Limit aşımı
 * işlemi ENGELLEMEZ: sefer/fatura kaydedilir, kaynak başına tek {@link RiskLimitApproval} açılır ve
 * onay kutusunda yönetici onaylar ya da gerekçeyle reddeder (ret işlemi geri almaz).
 */
@Service
public class RiskLimitService {

  /** Hariç tutulacak kaynak yokken sorguya verilen nöbetçi tür. */
  private static final String NO_SOURCE = "";

  private final AccountRepository accounts;
  private final AccountCompanyLimitRepository companyLimits;
  private final RiskLimitApprovalRepository approvals;
  private final ExchangeRateService rates;
  private final AccountAccess access;
  private final BranchScopeService scope;
  private final CompanyResolver companies;
  private final TenantClock clock;

  @SuppressWarnings("java:S107")
  public RiskLimitService(
      AccountRepository accounts,
      AccountCompanyLimitRepository companyLimits,
      RiskLimitApprovalRepository approvals,
      ExchangeRateService rates,
      AccountAccess access,
      BranchScopeService scope,
      CompanyResolver companies,
      TenantClock clock) {
    this.accounts = accounts;
    this.companyLimits = companyLimits;
    this.approvals = approvals;
    this.rates = rates;
    this.access = access;
    this.scope = scope;
    this.companies = companies;
    this.clock = clock;
  }

  /** İşlem kaynağı: onay kaydının kimliği ve defter satırında hariç tutulacak kaynak türü. */
  @Schema(name = "RiskLimitOperation")
  public record Operation(
      RiskSubject subject,
      UUID sourceId,
      String referenceNo,
      UUID accountId,
      UUID branchId,
      Money amount,
      String ledgerSourceType) {}

  // --- bilgi ucu

  /**
   * Yeni sefer formunun bilgi özeti: cari (404 yoksa), isteğe bağlı şirket (kapsam dışı 403) ve
   * eklenecek tutar (para birimi boşsa limit para birimi). {@code FINANCIAL_VIEW} yoksa tutarlar
   * boş.
   */
  @Transactional(readOnly = true)
  public RiskLimitSummary summary(
      UUID accountId, UUID companyId, BigDecimal amount, String currency) {
    Account account = access.readable(accountId);
    if (companyId != null) {
      scope.requireCompanyVisible(companyId);
    }
    if (amount != null && amount.signum() < 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "RISK_AMOUNT_INVALID", "Tutar eksi olamaz.");
    }
    String limitCurrency = limitCurrency(account);
    Money money = null;
    if (amount != null) {
      try {
        money =
            new Money(amount, currency == null || currency.isBlank() ? limitCurrency : currency);
      } catch (IllegalArgumentException e) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "CURRENCY_INVALID", "Para birimi geçersiz: " + currency);
      }
    }
    return masked(evaluate(account, companyId, money, NO_SOURCE, BranchFilter.NONE));
  }

  // --- işlem etkisi

  /**
   * Sefer açılışı / fatura kesimi sonrası (aynı işlem içinde) denetim. Limit yoksa ya da
   * aşılmadıysa boş; kur yoksa onaysız "bilinmiyor" özeti; aşıldıysa kaynağın onay kaydı (yoksa
   * açılır, varsa aynısı) ile özet. Yanıt {@code FINANCIAL_VIEW}'e göre maskelenir.
   */
  @Transactional
  public RiskLimitSummary guard(Operation operation) {
    Optional<Account> found = accounts.findById(operation.accountId());
    if (found.isEmpty() || operation.amount() == null) {
      return null;
    }
    Account account = found.get();
    UUID companyId = companies.companyOf(operation.branchId());
    RiskLimitSummary summary =
        evaluate(
            account,
            companyId,
            operation.amount(),
            operation.ledgerSourceType() == null ? NO_SOURCE : operation.ledgerSourceType(),
            operation.sourceId());
    if (!summary.limited() || !(summary.exceeded() || summary.rateMissing())) {
      return null;
    }
    if (!summary.exceeded()) {
      return masked(summary);
    }
    RiskLimitApproval approval =
        approvals
            .findBySourceTypeAndSourceIdAndDeletedFalse(operation.subject(), operation.sourceId())
            .orElseGet(() -> approvals.saveAndFlush(open(operation, companyId, summary)));
    return masked(summary.withApproval(approval.getId()));
  }

  // --- onay kutusu

  /** Onay kaydı satır kilidiyle; yoksa boş (çağıran 404 verir). */
  @Transactional
  public Optional<RiskLimitApproval> lock(UUID id) {
    return approvals.findForUpdate(id);
  }

  /** Onay ya da ret (ret gerekçesi zorunlu); karar verilmiş kayıt 409. İşlem geri alınmaz. */
  @Transactional
  public RiskLimitApproval decide(UUID id, boolean approved, String note) {
    RiskLimitApproval approval =
        approvals
            .findForUpdate(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "APPROVAL_NOT_FOUND", "Onay talebi bulunamadı."));
    if (approval.getStatus() != RiskApprovalStatus.PENDING) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "APPROVAL_STATE_INVALID",
          "Talep bu işlem için uygun durumda değil.");
    }
    String text = note == null || note.isBlank() ? null : note.trim();
    if (!approved && text == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "REJECT_REASON_REQUIRED", "Ret gerekçesi yazılmalıdır.");
    }
    approval.decide(approved, AuthenticatedUser.require().id(), Instant.now(), text);
    return approvals.save(approval);
  }

  // --- hesap

  /**
   * Özet (maskesiz). Bakiye tek sorguyla şirket × para birimi gelir; toplam kapsam tüm satırlar,
   * şirket kapsamı yalnız o şirketin satırları. {@code excludeSourceId} kaynağının defter satırı
   * bakiyeye girmez (tutarı {@code amount} olarak eklenir).
   */
  RiskLimitSummary evaluate(
      Account account,
      UUID companyId,
      Money amount,
      String excludeSourceType,
      UUID excludeSourceId) {
    String currency = limitCurrency(account);
    BigDecimal totalLimit = account.getRiskLimit();
    BigDecimal companyLimit =
        companyId == null
            ? null
            : companyLimits
                .findByAccountIdAndCompanyId(account.getId(), companyId)
                .map(AccountCompanyLimit::getRiskLimit)
                .orElse(null);
    if (totalLimit == null && companyLimit == null) {
      return new RiskLimitSummary(
          account.getId(),
          companyId,
          currency,
          amount == null ? null : amount.amount(),
          false,
          false,
          false,
          List.of(),
          List.of(),
          null);
    }
    Converter converter = new Converter(currency, clock.today(), rates.currentRounding());
    BigDecimal added = amount == null ? BigDecimal.ZERO : converter.convert(amount);
    BigDecimal total = BigDecimal.ZERO;
    BigDecimal ofCompany = BigDecimal.ZERO;
    for (RiskBalanceRow row :
        approvals.balances(account.getId(), excludeSourceType, excludeSourceId)) {
      BigDecimal converted = converter.convert(new Money(row.getBalance(), row.getCurrency()));
      total = add(total, converted);
      if (row.getCompanyId().equals(companyId)) {
        ofCompany = add(ofCompany, converted);
      }
    }
    boolean missing = !converter.missing.isEmpty();
    List<RiskLimitCheck> checks = new ArrayList<>();
    if (totalLimit != null) {
      checks.add(check(RiskScope.TOTAL, null, totalLimit, missing ? null : total, added));
    }
    if (companyLimit != null) {
      checks.add(
          check(RiskScope.COMPANY, companyId, companyLimit, missing ? null : ofCompany, added));
    }
    return new RiskLimitSummary(
        account.getId(),
        companyId,
        currency,
        added,
        true,
        checks.stream().anyMatch(RiskLimitCheck::exceeded),
        missing,
        List.copyOf(converter.missing),
        List.copyOf(checks),
        null);
  }

  private static RiskLimitCheck check(
      RiskScope scope, UUID companyId, BigDecimal limit, BigDecimal balance, BigDecimal added) {
    if (balance == null || added == null) {
      return new RiskLimitCheck(scope, companyId, limit, null, null, null, false);
    }
    BigDecimal projected = balance.add(added);
    BigDecimal excess = projected.subtract(limit);
    boolean exceeded = excess.signum() > 0;
    return new RiskLimitCheck(
        scope, companyId, limit, balance, projected, exceeded ? excess : BigDecimal.ZERO, exceeded);
  }

  private RiskLimitApproval open(Operation operation, UUID companyId, RiskLimitSummary summary) {
    RiskLimitCheck worst =
        summary.checks().stream()
            .filter(RiskLimitCheck::exceeded)
            .reduce((a, b) -> b.excess().compareTo(a.excess()) > 0 ? b : a)
            .orElseThrow();
    String description =
        "Risk limiti aşıldı ("
            + (worst.scope() == RiskScope.TOTAL ? "tüm şirketler" : "şirket")
            + "): limit "
            + worst.limit().toPlainString()
            + ", bakiye "
            + worst.currentBalance().toPlainString()
            + ", aşım "
            + worst.excess().toPlainString()
            + " "
            + summary.currency();
    return new RiskLimitApproval(
        new RiskLimitApproval.Source(
            operation.subject(),
            operation.sourceId(),
            operation.referenceNo(),
            operation.accountId(),
            companyId,
            operation.branchId()),
        new Breach(
            worst.scope(),
            summary.currency(),
            worst.limit(),
            worst.currentBalance(),
            worst.projected(),
            worst.excess(),
            operation.amount().amount(),
            operation.amount().currency(),
            description),
        AuthenticatedUser.current().map(AuthenticatedUser::id).orElse(null),
        Instant.now());
  }

  static RiskLimitSummary masked(RiskLimitSummary summary) {
    return FinancialMask.visible() ? summary : summary.masked();
  }

  private static String limitCurrency(Account account) {
    String currency = account.getDefaultCurrency();
    return currency == null || currency.isBlank() ? ExchangeRateService.LOCAL_CURRENCY : currency;
  }

  private static BigDecimal add(BigDecimal sum, BigDecimal value) {
    return sum == null || value == null ? null : sum.add(value);
  }

  /** Günün kuruyla limit para birimine çevirir; kur yoksa boş döner ve para birimini not eder. */
  private final class Converter {
    private final String target;
    private final LocalDate day;
    private final MoneyRounding rounding;
    private final Map<String, Optional<BigDecimal>> cache = new HashMap<>();
    private final TreeSet<String> missing = new TreeSet<>();

    Converter(String target, LocalDate day, MoneyRounding rounding) {
      this.target = target;
      this.day = day;
      this.rounding = rounding;
    }

    BigDecimal convert(Money money) {
      if (money.currency().equals(target)) {
        return money.amount();
      }
      Optional<BigDecimal> from = rate(money.currency());
      Optional<BigDecimal> to = rate(target);
      if (from.isEmpty() || to.isEmpty()) {
        return null;
      }
      return rounding.apply(
          money.amount().multiply(from.get()).divide(to.get(), 10, RoundingMode.HALF_UP));
    }

    private Optional<BigDecimal> rate(String currency) {
      Optional<BigDecimal> rate = cache.computeIfAbsent(currency, c -> rates.findRate(c, day));
      if (rate.isEmpty()) {
        missing.add(currency);
      }
      return rate;
    }
  }
}
