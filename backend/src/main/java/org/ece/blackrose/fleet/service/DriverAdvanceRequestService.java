package org.ece.blackrose.fleet.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.finance.domain.FinanceTypes.PaymentWarning;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementMethod;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementType;
import org.ece.blackrose.finance.domain.FundAccount;
import org.ece.blackrose.finance.domain.Settlement;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountTransactionRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.BalanceRow;
import org.ece.blackrose.finance.repository.FinanceRepositories.FundAccountRepository;
import org.ece.blackrose.finance.service.FundService;
import org.ece.blackrose.finance.service.LedgerDescriptions;
import org.ece.blackrose.finance.service.SecondApprovalGuard;
import org.ece.blackrose.finance.service.SettlementReversedEvent;
import org.ece.blackrose.finance.service.SettlementService;
import org.ece.blackrose.finance.web.FinanceDtos.SettlementRequest;
import org.ece.blackrose.fleet.domain.CompanySetting;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.DriverAdvanceRequest;
import org.ece.blackrose.fleet.domain.DriverAdvanceRequestEvent;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceAction;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceChannel;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceKind;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceStatus;
import org.ece.blackrose.fleet.repository.DriverAdvanceQuery;
import org.ece.blackrose.fleet.repository.DriverAdvanceQuery.Criteria;
import org.ece.blackrose.fleet.repository.DriverAdvanceQuery.FacetField;
import org.ece.blackrose.fleet.repository.DriverAdvanceQuery.FacetRow;
import org.ece.blackrose.fleet.repository.DriverAdvanceRepositories.CompanySettingRepository;
import org.ece.blackrose.fleet.repository.DriverAdvanceRepositories.DriverAdvanceRequestEventRepository;
import org.ece.blackrose.fleet.repository.DriverAdvanceRepositories.DriverAdvanceRequestRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.AdvanceEventResponse;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.AdvanceFacet;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.AdvanceFacetValue;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.AdvancePayRequest;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.AdvanceRequestResponse;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.AdvanceSettingRequest;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.AdvanceSettingResponse;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.DriverAccountSummaryResponse;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.DriverBalanceLine;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.MyAdvanceCreateRequest;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.MyAdvanceEventResponse;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.MyAdvanceRequestResponse;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.OfficeAdvanceCreateRequest;
import org.ece.blackrose.fleet.web.FleetDtos;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.domain.UserAccount;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserAccountRepository;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.Branch;
import org.ece.blackrose.organization.BranchRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.Company;
import org.ece.blackrose.organization.CompanyRepository;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sürücü avans talebi (P4b-B2a, karar 4 ve 9): sürücü (web) ya da ofis (telefon/ofis) talep açar,
 * yönetici finansa iletir, finans onaylar ve öder; ödeme yetkilisi eşik altında ya da finans onay
 * izniyle doğrudan öder. Para yalnız {@link SettlementService} ile çıkar (anahtar {@code
 * dar:{talep}:{n}}); ters kayıtta talep APPROVED'a döner. Sürücü uçları oturumdaki sürücüye
 * kilitlidir (başkasının kaydı 404, bağsız kullanıcı 403).
 */
@Service
public class DriverAdvanceRequestService {

  static final int FACET_LIMIT = 50;
  private static final int RECENT = 5;
  private static final String DRIVER_KEY = "drv:";
  private static final String OFFICE_KEY = "ofc:";
  private static final String CLIENT_INDEX = "driver_advance_request_client_uq";
  private static final String FINANCE_APPROVE = "FINANCE_APPROVE";
  private static final String FLEET_EDIT = "FLEET_EDIT";

  private static final Map<String, String> SORTS =
      Map.of(
          "requestedAt", "r.requested_at",
          "amount", "r.amount",
          "status", "r.status",
          "driverName", "lower(d.full_name)");

  /** Ofis listesi süzgeci; boş küme/null = süzgeç yok. */
  public record Filter(
      String search,
      Collection<AdvanceStatus> statuses,
      Collection<UUID> driverIds,
      Collection<UUID> branchIds,
      LocalDate from,
      LocalDate to) {}

  /** Bir sürücü adına açılan taleple ödenen settlement (eski {@code /advances} ucu). */
  public record DirectAdvance(UUID requestId, UUID settlementId) {}

  private final DriverAdvanceRequestRepository requests;
  private final DriverAdvanceRequestEventRepository events;
  private final CompanySettingRepository settings;
  private final DriverAdvanceQuery query;
  private final DriverRepository drivers;
  private final UserAccountRepository users;
  private final BranchRepository branches;
  private final CompanyRepository companies;
  private final CompanyResolver companyResolver;
  private final BranchScopeService scope;
  private final FundService funds;
  private final FundAccountRepository fundAccounts;
  private final SettlementService settlements;
  private final AccountTransactionRepository transactions;
  private final AuditService audit;
  private final TenantClock clock;
  private final ApplicationEventPublisher publisher;
  private final CurrentDriver currentDriver;

  @SuppressWarnings("java:S107")
  public DriverAdvanceRequestService(
      DriverAdvanceRequestRepository requests,
      DriverAdvanceRequestEventRepository events,
      CompanySettingRepository settings,
      DriverAdvanceQuery query,
      DriverRepository drivers,
      UserAccountRepository users,
      BranchRepository branches,
      CompanyRepository companies,
      CompanyResolver companyResolver,
      BranchScopeService scope,
      FundService funds,
      FundAccountRepository fundAccounts,
      SettlementService settlements,
      AccountTransactionRepository transactions,
      AuditService audit,
      TenantClock clock,
      ApplicationEventPublisher publisher,
      CurrentDriver currentDriver) {
    this.currentDriver = currentDriver;
    this.requests = requests;
    this.events = events;
    this.settings = settings;
    this.query = query;
    this.drivers = drivers;
    this.users = users;
    this.branches = branches;
    this.companies = companies;
    this.companyResolver = companyResolver;
    this.scope = scope;
    this.funds = funds;
    this.fundAccounts = fundAccounts;
    this.settlements = settlements;
    this.transactions = transactions;
    this.audit = audit;
    this.clock = clock;
    this.publisher = publisher;
  }

  // --- sürücü (oturumdaki sürücüye kilitli)

  @Transactional
  public MyAdvanceRequestResponse submitMine(MyAdvanceCreateRequest request) {
    Driver driver = currentDriver.require();
    String key = request.clientId() == null ? null : DRIVER_KEY + request.clientId().trim();
    if (key != null) {
      DriverAdvanceRequest existing = requests.findByClientKey(key).orElse(null);
      if (existing != null) {
        if (!existing.getDriverId().equals(driver.getId())) {
          throw new BusinessException(
              HttpStatus.CONFLICT, "CLIENT_ID_CONFLICT", "İşlem anahtarı başka bir sürücüye ait.");
        }
        return mine(List.of(existing)).get(0);
      }
    }
    if (request.shipmentId() != null) {
      currentDriver.requireOwnTrip(driver, request.shipmentId());
    }
    DriverAdvanceRequest saved =
        open(
            driver,
            request.kind(),
            request.shipmentId(),
            request.money(),
            request.reason(),
            AdvanceChannel.DRIVER_WEB,
            key);
    return mine(List.of(saved)).get(0);
  }

  @Transactional(readOnly = true)
  public List<MyAdvanceRequestResponse> myRequests() {
    Driver driver = currentDriver.require();
    return mine(requests.findByDriverIdAndDeletedFalseOrderByCreatedAtDesc(driver.getId()));
  }

  /**
   * Şoförün kendi talebinin durum geçmişi (SFR-F06-004): kim yaptı adı verilmez (ofis/şoför ayrımı
   * eylemden anlaşılır); not yalnız sunucunun yazdığı açıklamadır (ters kayıt gerekçesi).
   */
  @Transactional(readOnly = true)
  public List<MyAdvanceEventResponse> myEvents(UUID id) {
    Driver driver = currentDriver.require();
    DriverAdvanceRequest request =
        requests
            .findById(id)
            .filter(r -> r.getDriverId().equals(driver.getId()) && !r.isDeleted())
            .orElseThrow(DriverAdvanceRequestService::notFound);
    return events.findByRequestIdOrderByCreatedAtAsc(request.getId()).stream()
        .map(
            e ->
                new MyAdvanceEventResponse(
                    e.getAction(), e.getToStatus(), e.getNote(), e.getCreatedAt()))
        .toList();
  }

  /** Sürücü yalnız henüz onaylanmamış kendi talebini iptal eder. */
  @Transactional
  public MyAdvanceRequestResponse cancelMine(UUID id) {
    Driver driver = currentDriver.require();
    DriverAdvanceRequest request =
        requests
            .findForUpdate(id)
            .filter(r -> r.getDriverId().equals(driver.getId()))
            .orElseThrow(DriverAdvanceRequestService::notFound);
    requireStatus(request, AdvanceStatus.SUBMITTED, AdvanceStatus.SENT_TO_FINANCE);
    AdvanceStatus from = request.getStatus();
    request.cancel();
    log(request, AdvanceAction.CANCELLED, from, null);
    audit.record(
        AuditEvent.DRIVER_ADVANCE_CANCELLED,
        "DRIVER_ADVANCE:" + request.getId(),
        request.getRequestNo());
    return mine(List.of(request)).get(0);
  }

  /** Açık avans (cari bakiye; artı = sürücünün borcu) ve son talepler. */
  @Transactional(readOnly = true)
  public DriverAccountSummaryResponse accountSummary() {
    Driver driver = currentDriver.require();
    List<DriverBalanceLine> balances = new ArrayList<>();
    if (driver.getAccountId() != null) {
      for (BalanceRow row :
          transactions.balances(
              List.of(driver.getAccountId()), true, null, true, List.of(new UUID(0, 0)))) {
        balances.add(
            new DriverBalanceLine(
                row.getCurrency(), row.getDebit().subtract(row.getCredit()), row.getTlBalance()));
      }
    }
    List<DriverAdvanceRequest> all =
        requests.findByDriverIdAndDeletedFalseOrderByCreatedAtDesc(driver.getId());
    int open = (int) all.stream().filter(r -> AdvanceStatus.OPEN.contains(r.getStatus())).count();
    return new DriverAccountSummaryResponse(
        balances, open, mine(all.subList(0, Math.min(RECENT, all.size()))));
  }

  // --- ofis

  /** Ofisin sürücü adına kaydı (karar 9): kanal yalnız telefon ya da ofis. */
  @Transactional
  public AdvanceRequestResponse createForDriver(UUID driverId, OfficeAdvanceCreateRequest request) {
    if (request.channel() != AdvanceChannel.PHONE && request.channel() != AdvanceChannel.OFFICE) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "CHANNEL_INVALID",
          "Ofisten yalnız telefon ya da ofis kanalıyla talep kaydedilir.");
    }
    Driver driver = visibleDriver(driverId);
    if (request.shipmentId() != null) {
      UUID branch = query.shipmentBranch(request.shipmentId());
      if (branch == null) {
        throw new BusinessException(
            HttpStatus.NOT_FOUND, "SHIPMENT_NOT_FOUND", "Sefer bulunamadı.");
      }
      scope.requireVisible(branch);
    }
    return office(
            List.of(
                open(
                    driver,
                    request.kind(),
                    request.shipmentId(),
                    request.money(),
                    request.reason(),
                    request.channel(),
                    null)))
        .get(0);
  }

  @Transactional(readOnly = true)
  public Page<AdvanceRequestResponse> list(Filter filter, Pageable pageable) {
    Criteria criteria = criteria(filter);
    List<UUID> ids =
        query.ids(
            criteria, orderBy(pageable.getSort()), pageable.getPageSize(), pageable.getOffset());
    Map<UUID, DriverAdvanceRequest> byId =
        requests.findAllById(ids).stream()
            .collect(Collectors.toMap(DriverAdvanceRequest::getId, Function.identity()));
    List<DriverAdvanceRequest> ordered =
        ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    return new PageImpl<>(office(ordered), pageable, query.count(criteria));
  }

  @Transactional(readOnly = true)
  public List<AdvanceFacet> facets(Filter filter, String facet, String q) {
    Criteria criteria = criteria(filter);
    List<FacetField> fields;
    if (facet == null || facet.isBlank()) {
      fields = List.of(FacetField.values());
    } else {
      FacetField field = FacetField.ofKey(facet);
      if (field == null) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "FACET_INVALID", "Bilinmeyen süzgeç alanı: " + facet);
      }
      fields = List.of(field);
    }
    List<AdvanceFacet> result = new ArrayList<>();
    for (FacetField field : fields) {
      List<FacetRow> rows = query.facet(field, criteria, q, FACET_LIMIT + 1);
      boolean truncated = rows.size() > FACET_LIMIT;
      List<FacetRow> kept = truncated ? rows.subList(0, FACET_LIMIT) : rows;
      result.add(
          new AdvanceFacet(
              field.key(),
              kept.stream()
                  .map(row -> new AdvanceFacetValue(row.value(), row.label(), row.count()))
                  .toList(),
              truncated));
    }
    return result;
  }

  @Transactional(readOnly = true)
  public AdvanceRequestResponse get(UUID id) {
    return office(List.of(visible(id))).get(0);
  }

  @Transactional(readOnly = true)
  public List<AdvanceRequestResponse> forDriver(UUID driverId) {
    Driver driver = visibleDriver(driverId);
    return office(requests.findByDriverIdAndDeletedFalseOrderByCreatedAtDesc(driver.getId()));
  }

  @Transactional(readOnly = true)
  public List<AdvanceEventResponse> events(UUID id) {
    DriverAdvanceRequest request = visible(id);
    List<DriverAdvanceRequestEvent> rows =
        events.findByRequestIdOrderByCreatedAtAsc(request.getId());
    Map<UUID, String> names =
        names(rows.stream().map(DriverAdvanceRequestEvent::getUserId).toList());
    return rows.stream()
        .map(
            e ->
                new AdvanceEventResponse(
                    e.getAction(),
                    e.getFromStatus(),
                    e.getToStatus(),
                    e.getNote(),
                    names.get(e.getUserId()),
                    e.getCreatedAt()))
        .toList();
  }

  /** Yönetici talebi finansa iletir. */
  @Transactional
  public AdvanceRequestResponse forward(UUID id) {
    DriverAdvanceRequest request = lockedVisible(id);
    requireStatus(request, AdvanceStatus.SUBMITTED);
    request.forward(currentUserId());
    log(request, AdvanceAction.FORWARDED, AdvanceStatus.SUBMITTED, null);
    return office(List.of(request)).get(0);
  }

  /** Finans onayı (iletilmiş ya da doğrudan gelen talep). */
  @Transactional
  public AdvanceRequestResponse approve(UUID id) {
    DriverAdvanceRequest request = lockedVisible(id);
    requireStatus(request, AdvanceStatus.SUBMITTED, AdvanceStatus.SENT_TO_FINANCE);
    AdvanceStatus from = request.getStatus();
    request.approve(currentUserId());
    log(request, AdvanceAction.APPROVED, from, null);
    return office(List.of(request)).get(0);
  }

  /**
   * Ret (neden zorunlu): yönetici yalnız iletilmemiş talebi, finansa iletilmiş ya da onaylanmış
   * talebi yalnız finans onaycısı reddeder (403 {@code ADVANCE_FINANCE_DECISION}).
   */
  @Transactional
  public AdvanceRequestResponse reject(UUID id, String reason) {
    DriverAdvanceRequest request = lockedVisible(id);
    requireStatus(
        request, AdvanceStatus.SUBMITTED, AdvanceStatus.SENT_TO_FINANCE, AdvanceStatus.APPROVED);
    boolean financeStage = request.getStatus() != AdvanceStatus.SUBMITTED;
    if (financeStage ? !has(FINANCE_APPROVE) : !(has(FLEET_EDIT) || has(FINANCE_APPROVE))) {
      throw new BusinessException(
          HttpStatus.FORBIDDEN,
          "ADVANCE_FINANCE_DECISION",
          "Finansa iletilmiş talep yalnız finans onayıyla reddedilir.");
    }
    AdvanceStatus from = request.getStatus();
    request.reject(currentUserId(), reason.trim());
    log(request, AdvanceAction.REJECTED, from, null);
    audit.record(
        AuditEvent.DRIVER_ADVANCE_REJECTED,
        "DRIVER_ADVANCE:" + request.getId(),
        request.getRequestNo());
    return office(List.of(request)).get(0);
  }

  /**
   * Ödeme. Onaylı talep ödenir; onaylanmamış talep doğrudan ödenir: tutar şirketin eşiği altında
   * ise onaysız, üstünde ödeyende finans onay izni varsa onay da kaydedilir, yoksa 403 {@code
   * ADVANCE_APPROVAL_REQUIRED}. İkinci ödeme 409 {@code ADVANCE_ALREADY_PAID}.
   */
  @Transactional
  public AdvanceRequestResponse pay(UUID id, AdvancePayRequest body) {
    DriverAdvanceRequest request = lockedVisible(id);
    paySettlement(request, body);
    return office(List.of(request)).get(0);
  }

  /**
   * Onay kutusunun ödemesi (P6-B5): {@link #pay} ile aynı kurallar; kayıt öncesi uyarılar (P6-B7)
   * eklenmiş ödeme kaydını döner.
   */
  @Transactional
  public Settlement payFromInbox(UUID id, AdvancePayRequest body) {
    return paySettlement(lockedVisible(id), body);
  }

  private Settlement paySettlement(DriverAdvanceRequest request, AdvancePayRequest body) {
    if (request.getStatus() == AdvanceStatus.PAID) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "ADVANCE_ALREADY_PAID", "Bu avans talebi zaten ödendi.");
    }
    requireStatus(
        request, AdvanceStatus.SUBMITTED, AdvanceStatus.SENT_TO_FINANCE, AdvanceStatus.APPROVED);
    Driver driver = drivers.findById(request.getDriverId()).orElseThrow();
    return payOut(
        request, driver, body.fundAccountId(), body.date(), body.exchangeRate(), body.note());
  }

  /**
   * Eski {@code POST /fleet/drivers/{id}/advances}: ofis kanallı talep açılır ve aynı işlemde
   * doğrudan ödenir (eşik kuralı geçerli). İş yeri sürücüden türetilir; farklıysa 422 {@code
   * DRIVER_BRANCH_MISMATCH}. {@code Idempotency-Key} aynı talebi döner.
   */
  @Transactional
  public DirectAdvance giveDirect(
      UUID driverId, FleetDtos.DriverAdvanceRequest body, String idempotencyKey) {
    Driver driver = visibleDriver(driverId);
    if (!driver.getBranchId().equals(body.branchId())) {
      throw branchMismatch();
    }
    String key = idempotencyKey == null ? null : OFFICE_KEY + idempotencyKey;
    if (key != null) {
      DriverAdvanceRequest existing = requests.findByClientKey(key).orElse(null);
      if (existing != null) {
        scope.requireVisible(existing.getBranchId());
        if (!existing.getDriverId().equals(driverId)) {
          throw new BusinessException(
              HttpStatus.UNPROCESSABLE_ENTITY,
              "IDEMPOTENCY_KEY_REUSED",
              "Bu işlem anahtarı başka bir kayıt için kullanılmış.");
        }
        return new DirectAdvance(existing.getId(), existing.getSettlementId());
      }
    }
    AdvanceKind kind = body.kind() == null ? AdvanceKind.SALARY : body.kind();
    if (kind == AdvanceKind.TRIP && body.shipmentId() == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "ADVANCE_TRIP_REQUIRES_SHIPMENT",
          "Sefere özel avans için sefer seçilmelidir.");
    }
    DriverAdvanceRequest request =
        insert(
            driver,
            kind,
            kind == AdvanceKind.TRIP ? body.shipmentId() : null,
            body.money(),
            body.description(),
            AdvanceChannel.OFFICE,
            key,
            false);
    payOut(request, driver, body.fundAccountId(), body.date(), body.exchangeRate(), null);
    return new DirectAdvance(request.getId(), request.getSettlementId());
  }

  // --- eşik ayarı

  @Transactional(readOnly = true)
  public List<AdvanceSettingResponse> settings() {
    List<UUID> visible = scope.visibleCompanyIds();
    Map<UUID, CompanySetting> byCompany =
        settings.findAllById(visible).stream()
            .collect(Collectors.toMap(CompanySetting::getCompanyId, Function.identity()));
    return companies.findAllById(visible).stream()
        .map(company -> setting(company, byCompany.get(company.getId())))
        .toList();
  }

  @Transactional
  public AdvanceSettingResponse saveSetting(UUID companyId, AdvanceSettingRequest body) {
    scope.requireCompanyVisible(companyId);
    if (body.autoLimit() != null && body.currency() == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "CURRENCY_REQUIRED", "Eşik için para birimi seçilmelidir.");
    }
    CompanySetting setting =
        settings.findById(companyId).orElseGet(() -> new CompanySetting(companyId));
    setting.setDriverAdvanceLimit(body.autoLimit(), body.currency());
    settings.save(setting);
    audit.record(
        AuditEvent.DRIVER_ADVANCE_LIMIT_CHANGED,
        "COMPANY:" + companyId,
        body.autoLimit() == null
            ? "limit=none"
            : "limit=" + body.autoLimit() + " " + body.currency());
    return setting(companies.findById(companyId).orElseThrow(), setting);
  }

  // --- ters kayıt

  /** Ödemenin settlement'ı ters çevrildi: talep APPROVED'a döner, yeniden ödenebilir. */
  @EventListener
  public void onSettlementReversed(SettlementReversedEvent event) {
    requests
        .findBySettlementId(event.settlementId())
        .ifPresent(
            request -> {
              request.paymentReversed();
              requests.save(request);
              log(request, AdvanceAction.PAYMENT_REVERSED, AdvanceStatus.PAID, event.reason());
            });
  }

  // --- iç

  private DriverAdvanceRequest open(
      Driver driver,
      AdvanceKind kind,
      UUID shipmentId,
      Money money,
      String reason,
      AdvanceChannel channel,
      String key) {
    DriverAdvanceRequest request =
        insert(driver, kind, shipmentId, money, reason, channel, key, true);
    publisher.publishEvent(
        new DriverAdvanceRequestedEvent(
            request.getId(),
            request.getRequestNo(),
            driver.getFullName(),
            request.getBranchId(),
            money,
            channel,
            AuthenticatedUser.current().map(AuthenticatedUser::email).orElse(null)));
    return request;
  }

  /** Aynı sürücü satırı kilitlenir; aynı türde açık talep varsa 409. */
  private DriverAdvanceRequest insert(
      Driver driver,
      AdvanceKind kind,
      UUID shipmentId,
      Money money,
      String reason,
      AdvanceChannel channel,
      String key,
      boolean checkOpen) {
    if (money.amount().signum() <= 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "AMOUNT_INVALID", "Tutar sıfırdan büyük olmalıdır.");
    }
    requests.lockDriver(driver.getId());
    if (checkOpen
        && requests.existsByDriverIdAndKindAndStatusInAndDeletedFalse(
            driver.getId(), kind, AdvanceStatus.OPEN)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "ADVANCE_REQUEST_OPEN",
          "Bu türde açık bir avans talebi var; önce o sonuçlanmalı.");
    }
    DriverAdvanceRequest request =
        new DriverAdvanceRequest(
            "AV-%06d".formatted(requests.nextNumber()),
            driver,
            companyResolver.companyOf(driver.getBranchId()),
            kind,
            shipmentId,
            money,
            blankToNull(reason),
            channel,
            key,
            currentUserId());
    try {
      requests.saveAndFlush(request);
    } catch (DataIntegrityViolationException ex) {
      if (String.valueOf(ex.getMostSpecificCause().getMessage()).contains(CLIENT_INDEX)) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "IDEMPOTENCY_IN_PROGRESS",
            "İstek işleniyor; lütfen tekrar deneyin.");
      }
      throw ex;
    }
    log(request, AdvanceAction.SUBMITTED, null, null);
    return request;
  }

  private Settlement payOut(
      DriverAdvanceRequest request,
      Driver driver,
      UUID fundId,
      LocalDate date,
      BigDecimal rate,
      String note) {
    if (!driver.getBranchId().equals(request.getBranchId())) {
      throw branchMismatch();
    }
    if (request.getStatus() != AdvanceStatus.APPROVED) {
      requireDirectPayment(request);
    }
    FundAccount fund = funds.findVisible(fundId);
    FundService.requireActive(fund);
    fundAccounts.lockAll(List.of(fund.getId()));
    UUID payer = currentUserId();
    SettlementRequest payment =
        new SettlementRequest(
            SettlementMethod.valueOf(fund.getKind().name()),
            driver.getAccountId(),
            request.getBranchId(),
            fund.getId(),
            null,
            null,
            null,
            request.getMoney(),
            date,
            description(request, driver, payer),
            rate);
    // P6-B7: normal ödeme ve plan ödemesiyle aynı uyarılar (engel değildir).
    List<PaymentWarning> advisories = settlements.advise(SettlementType.PAYMENT, payment);
    Settlement settlement =
        settlements.create(
            SettlementType.PAYMENT,
            payment,
            "dar:" + request.getId() + ":" + request.nextPayAttempt(),
            null);
    settlement.setWarnings(advisories);
    request.paid(settlement.getId(), payer, blankToNull(note));
    requests.save(request);
    log(request, AdvanceAction.PAID, null, null);
    return settlement;
  }

  private void requireDirectPayment(DriverAdvanceRequest request) {
    CompanySetting setting = settings.findById(request.getCompanyId()).orElse(null);
    boolean withinLimit =
        setting != null
            && setting.getDriverAdvanceAutoLimit() != null
            && request.getCurrency().equals(setting.getDriverAdvanceCurrency())
            && request.getAmount().compareTo(setting.getDriverAdvanceAutoLimit()) <= 0;
    if (withinLimit) {
      return;
    }
    if (setting != null && setting.isSecondApproval()) {
      throw SecondApprovalGuard.inboxRequired();
    }
    if (!has(FINANCE_APPROVE)) {
      throw new BusinessException(
          HttpStatus.FORBIDDEN,
          "ADVANCE_APPROVAL_REQUIRED",
          "Bu tutar onaysız ödeme eşiğinin üstünde; önce finans onayı gerekir.");
    }
    AdvanceStatus from = request.getStatus();
    request.approve(currentUserId());
    log(request, AdvanceAction.APPROVED, from, "Doğrudan ödemede onay");
  }

  /** "Sürücü avansı #no · sürücü · sefer · ödeyen: ad" (kullanıcı kararı 4). */
  private String description(DriverAdvanceRequest request, Driver driver, UUID payer) {
    StringBuilder text =
        new StringBuilder("Sürücü avansı #")
            .append(request.getRequestNo())
            .append(" · ")
            .append(driver.getFullName());
    if (request.getShipmentId() != null) {
      String number =
          query.shipmentNumbers(List.of(request.getShipmentId())).get(request.getShipmentId());
      if (number != null) {
        text.append(" · sefer ").append(number);
      }
    }
    text.append(" · ödeyen: ").append(names(List.of(payer)).getOrDefault(payer, "—"));
    return LedgerDescriptions.fit(text.toString());
  }

  private void log(
      DriverAdvanceRequest request, AdvanceAction action, AdvanceStatus from, String note) {
    events.save(
        new DriverAdvanceRequestEvent(
            request.getId(),
            action,
            from,
            request.getStatus(),
            blankToNull(note),
            currentUserIdOrNull()));
    publisher.publishEvent(
        new DriverAdvanceChangedEvent(
            request.getId(),
            request.getDriverId(),
            request.getRequestNo(),
            action,
            request.getStatus(),
            request.getRejectReason()));
  }

  private Driver visibleDriver(UUID driverId) {
    Driver driver =
        drivers
            .findById(driverId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı."));
    scope.requireVisible(driver.getBranchId());
    return driver;
  }

  private DriverAdvanceRequest visible(UUID id) {
    DriverAdvanceRequest request =
        requests
            .findById(id)
            .filter(r -> !r.isDeleted())
            .orElseThrow(DriverAdvanceRequestService::notFound);
    scope.requireVisible(request.getBranchId());
    return request;
  }

  private DriverAdvanceRequest lockedVisible(UUID id) {
    DriverAdvanceRequest request =
        requests.findForUpdate(id).orElseThrow(DriverAdvanceRequestService::notFound);
    scope.requireVisible(request.getBranchId());
    return request;
  }

  private static void requireStatus(DriverAdvanceRequest request, AdvanceStatus... allowed) {
    for (AdvanceStatus status : allowed) {
      if (request.getStatus() == status) {
        return;
      }
    }
    throw new BusinessException(
        HttpStatus.CONFLICT, "ADVANCE_STATUS_INVALID", "Talep bu işlem için uygun durumda değil.");
  }

  private Criteria criteria(Filter filter) {
    return new Criteria(
        scope.allowedOrNull(),
        filter.search() == null || filter.search().isBlank()
            ? null
            : filter.search().trim().toLowerCase(),
        filter.statuses() == null ? null : filter.statuses().stream().map(Enum::name).toList(),
        filter.driverIds(),
        filter.branchIds(),
        filter.from() == null ? null : clock.startOf(filter.from()),
        filter.to() == null ? null : clock.startOf(filter.to().plusDays(1)));
  }

  private static String orderBy(Sort sort) {
    if (sort == null || sort.isUnsorted()) {
      return "r.requested_at desc";
    }
    List<String> parts = new ArrayList<>();
    for (Sort.Order order : sort) {
      String column = SORTS.get(order.getProperty());
      if (column == null) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "SORT_INVALID", "Bu alana göre sıralanamaz.");
      }
      parts.add(column + (order.isAscending() ? " asc" : " desc"));
    }
    return String.join(", ", parts);
  }

  private List<MyAdvanceRequestResponse> mine(List<DriverAdvanceRequest> rows) {
    Map<UUID, String> numbers = shipmentNumbers(rows);
    return rows.stream()
        .map(
            r ->
                new MyAdvanceRequestResponse(
                    r.getId(),
                    r.getRequestNo(),
                    r.getKind(),
                    r.getShipmentId(),
                    numbers.get(r.getShipmentId()),
                    r.getAmount(),
                    r.getCurrency(),
                    r.getReason(),
                    r.getStatus(),
                    r.getRejectReason(),
                    r.getChannel(),
                    r.getRequestedAt(),
                    r.getDecidedAt(),
                    r.getPaidAt()))
        .toList();
  }

  private List<AdvanceRequestResponse> office(List<DriverAdvanceRequest> rows) {
    Map<UUID, String> numbers = shipmentNumbers(rows);
    Set<UUID> userIds = new HashSet<>();
    rows.forEach(
        r -> {
          userIds.add(r.getRequestedByUserId());
          userIds.add(r.getForwardedByUserId());
          userIds.add(r.getDecidedByUserId());
          userIds.add(r.getPaidByUserId());
        });
    Map<UUID, String> names = names(userIds);
    Map<UUID, Driver> driverById =
        drivers
            .findAllById(rows.stream().map(DriverAdvanceRequest::getDriverId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(Driver::getId, Function.identity()));
    Map<UUID, String> branchNames =
        branches
            .findAllById(rows.stream().map(DriverAdvanceRequest::getBranchId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(Branch::getId, Branch::getName));
    return rows.stream()
        .map(
            r -> {
              Driver driver = driverById.get(r.getDriverId());
              return new AdvanceRequestResponse(
                  r.getId(),
                  r.getRequestNo(),
                  r.getDriverId(),
                  driver == null ? null : driver.getCode(),
                  driver == null ? null : driver.getFullName(),
                  r.getCompanyId(),
                  r.getBranchId(),
                  branchNames.get(r.getBranchId()),
                  r.getKind(),
                  r.getShipmentId(),
                  numbers.get(r.getShipmentId()),
                  r.getAmount(),
                  r.getCurrency(),
                  r.getReason(),
                  r.getStatus(),
                  r.getRejectReason(),
                  r.getChannel(),
                  r.getRequestedAt(),
                  names.get(r.getRequestedByUserId()),
                  r.getForwardedAt(),
                  names.get(r.getForwardedByUserId()),
                  r.getDecidedAt(),
                  names.get(r.getDecidedByUserId()),
                  r.getPaidAt(),
                  names.get(r.getPaidByUserId()),
                  r.getPaymentNote(),
                  r.getSettlementId());
            })
        .toList();
  }

  private Map<UUID, String> shipmentNumbers(List<DriverAdvanceRequest> rows) {
    return query.shipmentNumbers(
        rows.stream()
            .map(DriverAdvanceRequest::getShipmentId)
            .filter(Objects::nonNull)
            .distinct()
            .toList());
  }

  private Map<UUID, String> names(Collection<UUID> ids) {
    List<UUID> wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
    Map<UUID, String> result = new HashMap<>();
    if (!wanted.isEmpty()) {
      for (UserAccount user : users.findAllById(wanted)) {
        result.put(user.getId(), user.getFullName());
      }
    }
    return result;
  }

  private static AdvanceSettingResponse setting(Company company, CompanySetting setting) {
    String name = company.getShortName() != null ? company.getShortName() : company.getTitle();
    return new AdvanceSettingResponse(
        company.getId(),
        name,
        setting == null ? null : setting.getDriverAdvanceAutoLimit(),
        setting == null ? null : setting.getDriverAdvanceCurrency());
  }

  /** Oturumdaki kullanıcının izni (SpEL dışı ikincil kural). */
  static boolean has(String authority) {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null) {
      return false;
    }
    for (GrantedAuthority granted : authentication.getAuthorities()) {
      if (authority.equals(granted.getAuthority())) {
        return true;
      }
    }
    return false;
  }

  private static UUID currentUserId() {
    return AuthenticatedUser.require().id();
  }

  private static UUID currentUserIdOrNull() {
    return AuthenticatedUser.current().map(AuthenticatedUser::id).orElse(null);
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  static BusinessException branchMismatch() {
    return new BusinessException(
        HttpStatus.UNPROCESSABLE_ENTITY,
        "DRIVER_BRANCH_MISMATCH",
        "İş yeri sürücünün iş yerinden farklı olamaz.");
  }

  private static BusinessException notFound() {
    return new BusinessException(
        HttpStatus.NOT_FOUND, "ADVANCE_REQUEST_NOT_FOUND", "Avans talebi bulunamadı.");
  }
}
