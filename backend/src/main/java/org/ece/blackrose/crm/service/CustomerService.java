package org.ece.blackrose.crm.service;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.ListFilters;
import org.ece.blackrose.common.TurkishText;
import org.ece.blackrose.common.changelog.ChangeSubject;
import org.ece.blackrose.common.changelog.EntityChangeLogDtos.EntityChangeLogResponse;
import org.ece.blackrose.common.changelog.EntityChangeLogService;
import org.ece.blackrose.common.changelog.FieldSnapshot;
import org.ece.blackrose.common.completeness.CompletenessService;
import org.ece.blackrose.common.completeness.CompletenessTypes.MissingItem;
import org.ece.blackrose.common.completeness.CompletenessTypes.Subject;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.crm.domain.CrmProfile;
import org.ece.blackrose.crm.repository.CrmRepositories.CrmProfileRepository;
import org.ece.blackrose.crm.web.CrmDtos.CustomerResponse;
import org.ece.blackrose.crm.web.CrmDtos.SaveCustomerRequest;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.finance.service.AccountAccess;
import org.ece.blackrose.identity.domain.Permission;
import org.ece.blackrose.identity.security.PersonalDataProtector;
import org.ece.blackrose.identity.security.PersonalDataProtector.TaxIdentity;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finans carisiyle aynı kök kaydın CRM görünümü. Bakiye gibi finans bilgisi taşımaz. Personel
 * carileri izinsiz kullanıcıya görünmez ve tür kuralı finans kartıyla aynıdır (12.1 §3.2).
 */
@Service
public class CustomerService {

  private static final String PRICE_ADJUSTMENT_FIELD = "priceAdjustmentPercent";

  /** Boş iş yeri kümesinin yer tutucusu (hiçbir kartla eşleşmez). */
  private static final UUID NO_BRANCH = new UUID(0L, 0L);

  private final AccountRepository accounts;
  private final CrmProfileRepository profiles;
  private final AccountAccess access;
  private final PersonalDataProtector protector;

  private final CompletenessService completeness;
  private final EntityChangeLogService changeLog;
  private final BranchScopeService scope;

  public CustomerService(
      AccountRepository accounts,
      CrmProfileRepository profiles,
      AccountAccess access,
      PersonalDataProtector protector,
      CompletenessService completeness,
      EntityChangeLogService changeLog,
      BranchScopeService scope) {
    this.scope = scope;
    this.changeLog = changeLog;
    this.completeness = completeness;
    this.accounts = accounts;
    this.profiles = profiles;
    this.access = access;
    this.protector = protector;
  }

  /** CRM cari listesi süzgeci (Paket 4 düzeltmesi): boş liste "hepsi" demektir. */
  @Schema(name = "CustomerServiceListQuery")
  public record ListQuery(
      String search, List<AccountType> types, List<String> segments, List<String> tags) {}

  @Transactional(readOnly = true)
  public PageResponse<CustomerResponse> list(ListQuery query, Pageable pageable) {
    String term = TurkishText.fold(query.search());
    boolean employeeVisible = access.employeeVisible();
    // P9-B5 (1.36): kısıtlı kullanıcı yalnız ortak (şubesiz) ve kendi iş yerlerinin carilerini
    // görür.
    Set<UUID> allowed = scope.allowedOrNull();
    Page<Account> page =
        allowed == null && ListFilters.all(query.segments()) && ListFilters.all(query.tags())
            ? accounts.searchFiltered(term, query.types(), null, null, employeeVisible, pageable)
            : profiles.searchCustomers(
                term,
                ListFilters.all(query.types()),
                ListFilters.orPlaceholder(query.types(), AccountType.CUSTOMER),
                employeeVisible,
                ListFilters.all(query.segments()),
                ListFilters.orPlaceholder(query.segments(), ""),
                ListFilters.all(query.tags()),
                ListFilters.orPlaceholder(query.tags(), ""),
                allowed == null,
                allowed == null || allowed.isEmpty() ? List.of(NO_BRANCH) : allowed,
                pageable);
    Map<UUID, CrmProfile> byAccount =
        profiles.findAllById(page.getContent().stream().map(Account::getId).toList()).stream()
            .collect(Collectors.toMap(CrmProfile::getAccountId, Function.identity()));
    // P5-B5: eksikler sayfa kimlikleri için tek sorguda.
    Map<UUID, List<MissingItem>> missing =
        completeness.missing(
            Subject.ACCOUNT, page.getContent().stream().map(Account::getId).toList());
    return PageResponse.from(
        page,
        account ->
            toResponse(
                account,
                byAccount.get(account.getId()),
                false,
                missing.getOrDefault(account.getId(), List.of())));
  }

  @Transactional(readOnly = true)
  public CustomerResponse get(UUID id) {
    Account account = visible(id);
    return toResponse(
        account,
        profiles.findById(id).orElse(null),
        true,
        completeness.missing(Subject.ACCOUNT, List.of(id)).getOrDefault(id, List.of()));
  }

  @Transactional
  public CustomerResponse create(SaveCustomerRequest request) {
    Account.requireNotReserved(request.type());
    access.requireCanOpen(request.type());
    if (accounts.findByCode(request.code()).isPresent()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "ACCOUNT_CODE_TAKEN", "Bu cari kodu kullanımda.");
    }
    TaxIdentity tax = protector.taxIdentity(request.taxNumber());
    Account account =
        new Account(request.code(), request.name(), request.type(), tax.plain(), null);
    account.applyTaxIdentity(tax);
    accounts.save(account);
    return toResponse(account, saveProfile(account.getId(), request), true, List.of());
  }

  @Transactional
  public CustomerResponse update(UUID id, SaveCustomerRequest request) {
    Account account = visible(id);
    account.requireNotIntercompany();
    Account.requireNotReserved(request.type());
    access.requireTypeChange(account, request.type());
    TaxIdentity tax = taxIdentity(account, request.taxNumber());
    account.update(request.name(), request.type(), tax.plain(), account.getBranchId());
    account.applyTaxIdentity(tax);
    return toResponse(account, saveProfile(id, request), true, List.of());
  }

  /**
   * P9-B4: müşteri fiyat çarpanı (işaretli yüzde; boş/sıfır = yok). Değişiklik müşteri kartının
   * alan günlüğüne mali alan olarak yazılır; aynı değer günlük satırı üretmez.
   */
  @Transactional
  public CustomerResponse changePriceAdjustment(UUID id, BigDecimal percent) {
    Account account = visible(id);
    CrmProfile profile = profiles.findById(id).orElseGet(() -> new CrmProfile(id));
    BigDecimal before = profile.getPriceAdjustmentPercent();
    profile.changePriceAdjustment(percent);
    profiles.save(profile);
    changeLog.record(
        ChangeSubject.CUSTOMER,
        id,
        FieldSnapshot.create().financial(PRICE_ADJUSTMENT_FIELD, before),
        FieldSnapshot.create()
            .financial(PRICE_ADJUSTMENT_FIELD, profile.getPriceAdjustmentPercent()));
    return toResponse(
        account,
        profile,
        true,
        completeness.missing(Subject.ACCOUNT, List.of(id)).getOrDefault(id, List.of()));
  }

  /** Müşteri kartının alan günlüğü (P9-B4); mali değerler mali izne bağlı. */
  @Transactional(readOnly = true)
  public List<EntityChangeLogResponse> changeLogOf(UUID id) {
    visible(id);
    return changeLog.list(ChangeSubject.CUSTOMER, id);
  }

  /**
   * Aday, teklif kabul edilince müşteriye dönüşür. Sistem dönüşümüdür (türetilmiş akış): tür kilidi
   * ({@code ACCOUNT_TYPE_LOCKED}) uygulanmaz, personel türü söz konusu değildir.
   */
  @Transactional
  public void promoteLead(UUID id) {
    Account account = access.readable(id);
    if (account.getType() == AccountType.LEAD) {
      account.update(
          account.getName(), AccountType.CUSTOMER, account.getTaxNumber(), account.getBranchId());
    }
  }

  /**
   * CRM kartı okunabilir mi (P9-B5): kısıtlı kullanıcıya başka iş yerinin carisi 404 {@code
   * ACCOUNT_NOT_FOUND} (varlık sızdırılmaz); şubesiz kart herkese açık.
   */
  private Account visible(UUID id) {
    Account account = access.readable(id);
    Set<UUID> allowed = scope.allowedOrNull();
    if (allowed != null
        && account.getBranchId() != null
        && !allowed.contains(account.getBranchId())) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Cari bulunamadı.");
    }
    return account;
  }

  /**
   * Cari var ve kullanıcının iş yeri kapsamında mı (P9-B5): kısıtlı kullanıcıya başka iş yerinin
   * carisi 404 {@code ACCOUNT_NOT_FOUND}; şubesiz cari herkese açık. CRM'in cari kimliği alan
   * uçları (kişi, etkinlik, fırsat) bunu kullanır.
   */
  public Account findInScope(UUID id) {
    Account account = find(id);
    if (!inScope(account)) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Cari bulunamadı.");
    }
    return account;
  }

  /** Cari kapsamda mı; bulunamayan cari kapsam dışı sayılır. */
  public boolean inScope(UUID accountId) {
    return accounts.findById(accountId).map(this::inScope).orElse(false);
  }

  private boolean inScope(Account account) {
    Set<UUID> allowed = scope.allowedOrNull();
    return allowed == null
        || account.getBranchId() == null
        || allowed.contains(account.getBranchId());
  }

  /** Kısıtlı kullanıcının izinli iş yerleri; ALL ise {@code null}. */
  public Set<UUID> allowedBranchesOrNull() {
    return scope.allowedOrNull();
  }

  public Account find(UUID id) {
    return accounts
        .findById(id)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Cari bulunamadı."));
  }

  /** Saklı maske geri gönderilirse vergi numarası değişmez (MUI düzenleme formu). */
  private TaxIdentity taxIdentity(Account account, String raw) {
    String value = raw == null ? null : raw.trim();
    if (value != null && value.equals(account.getTaxNumberMasked())) {
      return new TaxIdentity(
          null,
          account.getTaxNumberEnc(),
          account.getTaxNumberHash(),
          account.getTaxNumberMasked());
    }
    return protector.taxIdentity(value);
  }

  private CrmProfile saveProfile(UUID accountId, SaveCustomerRequest request) {
    CrmProfile profile = profiles.findById(accountId).orElseGet(() -> new CrmProfile(accountId));
    Set<String> tags = request.tags() == null ? Set.of() : request.tags();
    profile.update(request.segment(), List.copyOf(tags));
    return profiles.save(profile);
  }

  /** TCKN listede maskeli; detayda yalnız CRM_EDIT sahibine açık. */
  private CustomerResponse toResponse(
      Account account, CrmProfile profile, boolean detail, List<MissingItem> missing) {
    String taxNumber = account.getTaxNumber();
    boolean masked = false;
    if (taxNumber == null && account.getTaxNumberEnc() != null) {
      if (detail && AccountAccess.hasAuthority(Permission.CRM_EDIT.name())) {
        taxNumber = protector.decrypt(account.getTaxNumberEnc());
      } else {
        taxNumber = account.getTaxNumberMasked();
        masked = true;
      }
    }
    return new CustomerResponse(
        account.getId(),
        account.getCode(),
        account.getName(),
        account.getType(),
        taxNumber,
        masked,
        profile == null ? null : profile.getSegment(),
        profile == null ? Set.of() : Set.copyOf(profile.getTags()),
        missing,
        profile == null ? null : FinancialMask.value(profile.getPriceAdjustmentPercent()));
  }
}
