package org.ece.blackrose.finance.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.domain.AccountFxConversion;
import org.ece.blackrose.finance.domain.AccountTransaction;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.ece.blackrose.finance.repository.AccountFxConversionRepository;
import org.ece.blackrose.finance.service.LedgerService.Posting;
import org.ece.blackrose.finance.web.AccountFxConversionDtos.ConversionRequest;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cari döviz çevirme (P9-B7, 11.35): carinin bir dövizdeki şirket bakiyesi seçilen kurla TL'ye ya
 * da başka dövize çevrilir. İki bacak, yalnız {@link LedgerService} ile: eski dövizde bakiyeyi
 * kapatan satır ({@link #SOURCE_OUT}) ve yeni dövizde açan satır ({@link #SOURCE_IN}); ikisinin
 * kaynağı belge kimliğidir. TL karşılıkları eşittir (yeni döviz TRY ise eski bacağın kuru {@code
 * rate}; çapraz çevirmede eski bacak {@code tlRate}/günlük kurla, yeni bacağın kuru TL
 * karşılığından türetilir). İptal iki bacağın ters kaydıdır.
 */
@Service
public class AccountFxConversionService {

  /** Eski dövizde kapatan bacak. */
  public static final String SOURCE_OUT = "FX_CONVERSION_OUT";

  /** Yeni dövizde açan bacak. */
  public static final String SOURCE_IN = "FX_CONVERSION_IN";

  /** {@code pg_advisory_xact_lock} ad alanı: aynı carinin eşzamanlı çevirmeleri sıraya girer. */
  static final int LOCK_SPACE = 0x5E77_0084;

  private static final String TRY = "TRY";
  private static final String TARGET = "ACCOUNT_FX_CONVERSION:";

  @PersistenceContext private EntityManager entityManager;

  private final AccountFxConversionRepository conversions;
  private final LedgerService ledger;
  private final AccountAccess access;
  private final CompanyIdentityRule identityRule;
  private final CompanyResolver companies;
  private final BranchScopeService scope;
  private final AuditService audit;
  private final TenantClock clock;

  @SuppressWarnings("java:S107")
  public AccountFxConversionService(
      AccountFxConversionRepository conversions,
      LedgerService ledger,
      AccountAccess access,
      CompanyIdentityRule identityRule,
      CompanyResolver companies,
      BranchScopeService scope,
      AuditService audit,
      TenantClock clock) {
    this.conversions = conversions;
    this.ledger = ledger;
    this.access = access;
    this.identityRule = identityRule;
    this.companies = companies;
    this.scope = scope;
    this.audit = audit;
    this.clock = clock;
  }

  /**
   * Belge + iki defter satırı. Aynı {@code Idempotency-Key} ile tekrar ilk belgeyi döner (başka
   * carinin anahtarı 422 {@code IDEMPOTENCY_KEY_REUSED}, kapsam dışı belgenin anahtarı 403). İş
   * yeri kapsamı denetleyicide ({@code requireNew}).
   */
  @Transactional
  public AccountFxConversion create(UUID accountId, ConversionRequest request, String key) {
    Optional<AccountFxConversion> replay = replay(accountId, key);
    if (replay.isPresent()) {
      return replay.get();
    }
    Account account = access.usableLocked(accountId);
    serialize(accountId);
    replay = replay(accountId, key);
    if (replay.isPresent()) {
      return replay.get();
    }
    UUID companyId = companies.companyOf(request.branchId());
    identityRule.require(account, companyId);
    String from = request.fromCurrency().toUpperCase(Locale.ROOT);
    String to = request.toCurrency().toUpperCase(Locale.ROOT);
    if (from.equals(to)) {
      throw unprocessable(
          "FX_CONVERSION_SAME_CURRENCY", "Çevrilecek döviz ile hedef döviz aynı olamaz.");
    }
    BigDecimal balance = conversions.balance(accountId, companyId, from);
    if (balance.signum() == 0) {
      throw unprocessable(
          "FX_CONVERSION_NO_BALANCE", "Carinin bu şirkette " + from + " bakiyesi yok.");
    }
    if (request.amount().compareTo(balance.abs()) > 0) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "FX_CONVERSION_EXCEEDS_BALANCE",
          "Çevrilecek tutar " + from + " bakiyesini aşıyor.",
          List.of("max=" + balance.abs().stripTrailingZeros().toPlainString()));
    }
    Money source = new Money(request.amount(), from);
    BigDecimal targetAmount = targetAmount(request.amount(), request.rate());
    if (targetAmount.signum() <= 0) {
      // R-BE ORTA-3: iki haneye yuvarlanınca sıfır olan tutar karşı kuru sıfıra böler (500) ya da
      // tutar kısıtına takılırdı (genel 409).
      throw unprocessable(
          "FX_CONVERSION_AMOUNT_TOO_SMALL",
          "Çevrilen tutar yeni dövizde 0,01'in altında kalıyor; tutarı ya da kuru büyütün.");
    }
    Money target = new Money(targetAmount, to);
    AccountFxConversion conversion =
        conversions.save(
            new AccountFxConversion(
                accountId,
                companyId,
                request.branchId(),
                request.date(),
                source,
                target,
                request.rate(),
                blankToNull(request.description()),
                key));
    String text =
        LedgerDescriptions.fit(
            "Döviz çevirme · "
                + from
                + " → "
                + to
                + (conversion.getDescription() == null ? "" : " · " + conversion.getDescription()));
    Direction close = closingDirection(balance);
    BigDecimal sourceRate = TRY.equals(to) ? request.rate() : request.tlRate();
    AccountTransaction out =
        ledger.post(
            new Posting(
                accountId,
                request.branchId(),
                close,
                source,
                request.date(),
                text,
                SOURCE_OUT,
                conversion.getId(),
                sourceRate));
    ledger.post(
        new Posting(
            accountId,
            request.branchId(),
            close.opposite(),
            target,
            request.date(),
            text,
            SOURCE_IN,
            conversion.getId(),
            TRY.equals(to) ? null : counterRate(out.getTlAmount(), target.amount())));
    return conversion;
  }

  /** Tek belge; kapsam dışı 403, izinsiz personel carisi ve yok 404. */
  @Transactional(readOnly = true)
  public AccountFxConversion get(UUID id) {
    AccountFxConversion conversion =
        conversions.findByIdAndDeletedFalse(id).orElseThrow(this::notFound);
    requireAccess(conversion);
    return conversion;
  }

  /**
   * İptal: iki bacak verilen tarihle ters kayıt (silme yok). İptal edilmiş belge 409 {@code
   * FX_CONVERSION_REVERSED}; tarih belge tarihinden önce 422. Denetim {@code
   * ACCOUNT_DOCUMENT_CANCELLED} (hedef {@code ACCOUNT_FX_CONVERSION:id}).
   */
  @Transactional
  public AccountFxConversion reverse(UUID id, LocalDate date, String reason) {
    AccountFxConversion conversion = conversions.findForUpdate(id).orElseThrow(this::notFound);
    requireAccess(conversion);
    if (conversion.getStatus() == AccountFxConversion.Status.REVERSED) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "FX_CONVERSION_REVERSED", "Bu döviz çevirme zaten iptal edilmiş.");
    }
    LocalDate on = date == null ? clock.today() : date;
    if (on.isBefore(conversion.getConversionDate())) {
      throw unprocessable(
          "FX_CONVERSION_REVERSE_DATE_INVALID",
          "İptal tarihi döviz çevirme tarihinden önce olamaz.");
    }
    String text = LedgerDescriptions.fit("Döviz çevirme iptali");
    ledger.reverseSource(SOURCE_IN, id, on, text);
    ledger.reverseSource(SOURCE_OUT, id, on, text);
    String why = blankToNull(reason);
    conversion.reverse(on, why);
    audit.record(
        AuditEvent.ACCOUNT_DOCUMENT_CANCELLED,
        TARGET + id,
        "fx-conversion " + conversion.getFrom().currency() + "->" + conversion.getTo().currency());
    return conversion;
  }

  // --- saf kurallar (AccountFxConversionRulesTest)

  /** Yeni dövizdeki tutar: {@code amount × rate}, 2 hane. */
  static BigDecimal targetAmount(BigDecimal amount, BigDecimal rate) {
    return amount.multiply(rate).setScale(2, RoundingMode.HALF_UP);
  }

  /** Borç bakiyesi (pozitif) alacakla, alacak bakiyesi borçla kapanır. */
  static Direction closingDirection(BigDecimal balance) {
    return balance.signum() > 0 ? Direction.CREDIT : Direction.DEBIT;
  }

  /** Yeni bacağın TL kuru: eski bacağın TL karşılığı / yeni tutar (6 hane). */
  static BigDecimal counterRate(BigDecimal tlAmount, BigDecimal targetAmount) {
    return tlAmount.divide(targetAmount, 6, RoundingMode.HALF_UP);
  }

  // --- yardımcılar

  private Optional<AccountFxConversion> replay(UUID accountId, String key) {
    if (key == null) {
      return Optional.empty();
    }
    return conversions
        .findByIdempotencyKey(key)
        .map(
            found -> {
              scope.requireVisible(found.getBranchId());
              if (!found.getAccountId().equals(accountId)) {
                throw unprocessable(
                    "IDEMPOTENCY_KEY_REUSED",
                    "Bu işlem anahtarı başka bir kayıt için kullanılmış.");
              }
              return found;
            });
  }

  private void requireAccess(AccountFxConversion conversion) {
    scope.requireVisible(conversion.getBranchId());
    access.readable(conversion.getAccountId());
  }

  private void serialize(UUID accountId) {
    entityManager
        .createNativeQuery("select 1 from (select pg_advisory_xact_lock(:space, :key)) l")
        .setParameter("space", LOCK_SPACE)
        .setParameter("key", accountId.hashCode())
        .getSingleResult();
  }

  private BusinessException notFound() {
    return new BusinessException(
        HttpStatus.NOT_FOUND, "FX_CONVERSION_NOT_FOUND", "Döviz çevirme belgesi bulunamadı.");
  }

  private static BusinessException unprocessable(String code, String message) {
    return new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, code, message);
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
