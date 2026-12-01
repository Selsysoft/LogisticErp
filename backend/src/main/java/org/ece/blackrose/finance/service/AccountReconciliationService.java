package org.ece.blackrose.finance.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.domain.AccountReconciliation;
import org.ece.blackrose.finance.domain.AccountReconciliation.Status;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.repository.AccountReconciliationRepositories.AccountReconciliationRepository;
import org.ece.blackrose.finance.repository.AccountReconciliationRepositories.CurrencyBalance;
import org.ece.blackrose.finance.web.AccountReconciliationDtos.AnswerRequest;
import org.ece.blackrose.finance.web.AccountReconciliationDtos.CreateRequest;
import org.ece.blackrose.finance.web.AccountReconciliationDtos.Response;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.identity.service.AccountMailer;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.Company;
import org.ece.blackrose.organization.CompanyIdentityService;
import org.ece.blackrose.organization.CompanyRepository;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cari mutabakat formu (P3 K8, DA 11.11). Bakiye yalnız cari defterinden ve şirket kırılımında
 * hesaplanır (elden / kayıt dışı tutarlar defterde yoktur; personel carileri mutabakata konmaz) ve
 * oluşturma anında belgeye dondurulur. Akış: taslak, PDF ekli e-posta, ofiste elle "mutabık /
 * değil" işareti. Her işlem kayıt şirketinin kapsamını ister (LIMITED kullanıcı için 403).
 */
@Service
public class AccountReconciliationService {

  private static final Pattern EMAIL = Pattern.compile("^[^\\s@,;]+@[^\\s@,;]+\\.[^\\s@,;]+$");
  private static final String PDF_TYPE = "application/pdf";

  private final AccountReconciliationRepository reconciliations;
  private final AccountAccess access;
  private final BranchScopeService scope;
  private final CompanyRepository companies;
  private final CompanyIdentityService identities;
  private final AccountMailer mailer;
  private final AuditService audit;
  private final TenantClock clock;

  @SuppressWarnings("java:S107")
  public AccountReconciliationService(
      AccountReconciliationRepository reconciliations,
      AccountAccess access,
      BranchScopeService scope,
      CompanyRepository companies,
      CompanyIdentityService identities,
      AccountMailer mailer,
      AuditService audit,
      TenantClock clock) {
    this.reconciliations = reconciliations;
    this.access = access;
    this.scope = scope;
    this.companies = companies;
    this.identities = identities;
    this.mailer = mailer;
    this.audit = audit;
    this.clock = clock;
  }

  /** Para birimi başına bir taslak kayıt; hareketi olmayan şirket/para birimi için 422. */
  @Transactional
  public List<Response> create(UUID accountId, CreateRequest request) {
    Account account = access.readable(accountId);
    if (account.getType() == AccountType.EMPLOYEE) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "RECONCILIATION_EMPLOYEE_ACCOUNT",
          "Personel carisi için mutabakat formu düzenlenmez.");
    }
    scope.requireCompanyVisible(request.companyId());
    LocalDate asOf = request.asOfDate() == null ? clock.today() : request.asOfDate();
    if (asOf.isAfter(clock.today())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "RECONCILIATION_DATE_FUTURE",
          "Mutabakat tarihi bugünden ileri olamaz.");
    }
    List<CurrencyBalance> rows =
        reconciliations.balances(accountId, request.companyId(), asOf, request.currency());
    if (rows.isEmpty()) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "RECONCILIATION_NO_ACTIVITY",
          "Bu cari için seçilen şirkette ve tarihte hareket yok.");
    }
    List<AccountReconciliation> saved =
        rows.stream()
            .map(
                row ->
                    reconciliations.save(
                        new AccountReconciliation(
                            accountId,
                            request.companyId(),
                            asOf,
                            row.getCurrency(),
                            row.getBalance())))
            .toList();
    return toResponses(account, saved);
  }

  /** Carinin mutabakat kayıtları; LIMITED kullanıcı yalnız kapsamındaki şirketleri görür. */
  @Transactional(readOnly = true)
  public List<Response> list(UUID accountId) {
    Account account = access.readable(accountId);
    List<AccountReconciliation> rows =
        scope.limited()
            ? reconciliations
                .findByAccountIdAndCompanyIdInAndDeletedFalseOrderByAsOfDateDescCreatedAtDesc(
                    accountId, scope.visibleCompanyIds())
            : reconciliations.findByAccountIdAndDeletedFalseOrderByAsOfDateDescCreatedAtDesc(
                accountId);
    return toResponses(account, rows);
  }

  /** Belgenin PDF'i (dondurulmuş tutarla). */
  @Transactional(readOnly = true)
  public Pdf pdf(UUID id) {
    AccountReconciliation row = find(id);
    return new Pdf(fileName(row), render(row, access.readable(row.getAccountId())));
  }

  /** E-postayla gönder: adres boşsa carinin e-postası; yoksa 422. Gönderim başarısızsa 502. */
  @Transactional
  public Response send(UUID id, String requestedEmail) {
    AccountReconciliation row = find(id);
    if (row.getStatus() == Status.AGREED || row.getStatus() == Status.DISAGREED) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "RECONCILIATION_ALREADY_ANSWERED",
          "Yanıtlanmış mutabakat yeniden gönderilemez; yeni form düzenleyin.");
    }
    Account account = access.readable(row.getAccountId());
    String email = recipient(requestedEmail, account);
    byte[] content = render(row, account);
    String subject = "Cari mutabakat - " + row.getAsOfDate() + " (" + row.getCurrency() + ")";
    String text =
        "Sayın "
            + account.getName().replaceAll("[\r\n]+", " ")
            + ",\n\n"
            + row.getAsOfDate()
            + " tarihi itibarıyla cari hesap mutabakat mektubumuz ektedir. Mutabık olup"
            + " olmadığınızı bildirmenizi rica ederiz.";
    boolean sent =
        mailer.sendNoticeWithAttachment(
            email, subject, text, new AccountMailer.Attachment(fileName(row), PDF_TYPE, content));
    if (!sent) {
      throw new BusinessException(
          HttpStatus.BAD_GATEWAY,
          "RECONCILIATION_MAIL_FAILED",
          "E-posta gönderilemedi; ayarları denetleyip yeniden deneyin.");
    }
    row.markSent(email, Instant.now());
    reconciliations.save(row);
    audit.record(
        AuditEvent.ACCOUNT_RECONCILIATION_SENT,
        "ACCOUNT:" + row.getAccountId(),
        "Mutabakat "
            + row.getId()
            + " "
            + row.getAsOfDate()
            + " "
            + row.getCurrency()
            + " -> "
            + email);
    return toResponses(account, List.of(row)).get(0);
  }

  /** Ofiste elle işaret: mutabık / değil; taslak yanıtlanamaz, "değil"de not zorunlu. */
  @Transactional
  public Response answer(UUID id, AnswerRequest request) {
    if (request.status() != Status.AGREED && request.status() != Status.DISAGREED) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "RECONCILIATION_STATUS_INVALID",
          "Yanıt yalnız AGREED ya da DISAGREED olabilir.");
    }
    AccountReconciliation row = find(id);
    if (row.getStatus() == Status.DRAFT) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "RECONCILIATION_NOT_SENT", "Önce mutabakat formunu gönderin.");
    }
    String note =
        request.note() == null || request.note().isBlank() ? null : request.note().strip();
    if (request.status() == Status.DISAGREED && note == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "RECONCILIATION_NOTE_REQUIRED",
          "Mutabık değilse gerekçe yazın.");
    }
    row.answer(
        request.status(),
        note,
        AuthenticatedUser.current().map(AuthenticatedUser::id).orElse(null),
        Instant.now());
    reconciliations.save(row);
    audit.record(
        AuditEvent.ACCOUNT_RECONCILIATION_ANSWERED,
        "ACCOUNT:" + row.getAccountId(),
        "Mutabakat " + row.getId() + " " + request.status() + (note == null ? "" : ": " + note));
    return toResponses(access.readable(row.getAccountId()), List.of(row)).get(0);
  }

  /** PDF baytları ve dosya adı. */
  public record Pdf(String fileName, byte[] content) {}

  // --- yardımcılar

  private AccountReconciliation find(UUID id) {
    AccountReconciliation row =
        reconciliations
            .findById(id)
            .filter(r -> !r.isDeleted())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "RECONCILIATION_NOT_FOUND",
                        "Mutabakat kaydı bulunamadı."));
    scope.requireCompanyVisible(row.getCompanyId());
    return row;
  }

  private String recipient(String requested, Account account) {
    String email =
        requested != null && !requested.isBlank() ? requested.strip() : account.getEmail();
    if (email == null || email.isBlank()) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "RECONCILIATION_EMAIL_REQUIRED",
          "Cari kartında e-posta yok; bir e-posta adresi girin.");
    }
    if (!EMAIL.matcher(email.strip()).matches()) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "RECONCILIATION_EMAIL_INVALID",
          "E-posta adresi geçersiz: " + email);
    }
    return email.strip();
  }

  private byte[] render(AccountReconciliation row, Account account) {
    return AccountReconciliationPdf.render(
        identities.of(row.getCompanyId()),
        new AccountReconciliationPdf.Party(
            account.getCode(), account.getName(), account.getTaxNumber()),
        row.getAsOfDate(),
        row.getCurrency(),
        row.getBalance());
  }

  private static String fileName(AccountReconciliation row) {
    return "mutabakat-" + row.getAsOfDate() + "-" + row.getCurrency() + ".pdf";
  }

  private List<Response> toResponses(Account account, List<AccountReconciliation> rows) {
    Map<UUID, String> titles =
        companies
            .findAllById(rows.stream().map(AccountReconciliation::getCompanyId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(Company::getId, Company::getTitle, (a, b) -> a));
    boolean money = FinancialMask.visible();
    return rows.stream()
        .map(
            row ->
                new Response(
                    row.getId(),
                    account.getId(),
                    account.getCode(),
                    account.getName(),
                    row.getCompanyId(),
                    titles.get(row.getCompanyId()),
                    row.getAsOfDate(),
                    row.getCurrency(),
                    money ? row.getBalance() : null,
                    money ? side(row.getBalance()) : null,
                    row.getStatus(),
                    row.getSentAt(),
                    row.getSentTo(),
                    row.getResponseNote(),
                    row.getRespondedAt(),
                    row.getRespondedBy(),
                    row.getCreatedBy(),
                    row.getCreatedAt()))
        .toList();
  }

  private static String side(BigDecimal balance) {
    return balance.signum() == 0 ? "ZERO" : balance.signum() > 0 ? "DEBIT" : "CREDIT";
  }
}
