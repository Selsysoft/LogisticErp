package org.ece.blackrose.finance.service;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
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
import org.ece.blackrose.common.completeness.CompletenessService;
import org.ece.blackrose.common.completeness.CompletenessTypes.MissingItem;
import org.ece.blackrose.common.completeness.CompletenessTypes.Subject;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.driverapp.domain.DriverExpense;
import org.ece.blackrose.driverapp.repository.DriverAppRepositories.DriverExpenseRepository;
import org.ece.blackrose.driverapp.service.DriverExpenseReviewService;
import org.ece.blackrose.finance.domain.ApprovalTypes.ApprovalSource;
import org.ece.blackrose.finance.domain.ApprovalTypes.ApprovalStatus;
import org.ece.blackrose.finance.domain.FinanceTypes.PlanStatus;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementMethod;
import org.ece.blackrose.finance.domain.FundAccount;
import org.ece.blackrose.finance.domain.PaymentEvidence;
import org.ece.blackrose.finance.domain.PaymentPlan;
import org.ece.blackrose.finance.domain.RiskLimitApproval;
import org.ece.blackrose.finance.domain.Settlement;
import org.ece.blackrose.finance.repository.ApprovalInboxQuery;
import org.ece.blackrose.finance.repository.ApprovalInboxQuery.Criteria;
import org.ece.blackrose.finance.repository.ApprovalInboxQuery.FacetField;
import org.ece.blackrose.finance.repository.ApprovalInboxQuery.FacetRow;
import org.ece.blackrose.finance.repository.ApprovalInboxQuery.Row;
import org.ece.blackrose.finance.repository.FinanceRepositories.PaymentPlanRepository;
import org.ece.blackrose.finance.repository.PaymentEvidenceRepository;
import org.ece.blackrose.finance.web.ApprovalDtos.ApprovalFacetResponse;
import org.ece.blackrose.finance.web.ApprovalDtos.ApprovalFacetValueResponse;
import org.ece.blackrose.finance.web.ApprovalDtos.ApprovalInstructionRequest;
import org.ece.blackrose.finance.web.ApprovalDtos.ApprovalItemResponse;
import org.ece.blackrose.finance.web.ApprovalDtos.ApprovalPayRequest;
import org.ece.blackrose.finance.web.ApprovalDtos.ApprovalSettingRequest;
import org.ece.blackrose.finance.web.ApprovalDtos.ApprovalSettingResponse;
import org.ece.blackrose.finance.web.FinanceDtos.PayPlanRequest;
import org.ece.blackrose.finance.web.FinanceDtos.PaymentWarningResponse;
import org.ece.blackrose.fleet.domain.CompanySetting;
import org.ece.blackrose.fleet.domain.DriverAdvanceRequest;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceStatus;
import org.ece.blackrose.fleet.repository.DriverAdvanceRepositories.CompanySettingRepository;
import org.ece.blackrose.fleet.repository.DriverAdvanceRepositories.DriverAdvanceRequestRepository;
import org.ece.blackrose.fleet.service.DriverAdvanceRequestService;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.AdvancePayRequest;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.domain.UserAccount;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserAccountRepository;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.identity.security.PersonalDataProtector;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.Company;
import org.ece.blackrose.organization.CompanyRepository;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.context.event.EventListener;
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
 * Birleşik onay kutusu (P6-B5, DA 11.1/11.32). Yeni yazma modeli yoktur: kutu avans talebini,
 * sürücü masrafını, elle girilen ödeme planını (ödeme talebi) ve risk limiti onayını (P3 K7, {@link
 * RiskLimitService}; ödenmez, talimat almaz) tek sorguda toplar; onay, ret ve ödeme kaynağın kendi
 * servisine gider ({@link DriverAdvanceRequestService}, {@link DriverExpenseReviewService}, {@link
 * PaymentPlanService}). Kaynaktan türetilemeyen iz (ikinci onay düzeyinin ilk onaycısı, onaylayan,
 * talimat, ödeyen, dekont) {@link PaymentEvidence}'tadır.
 *
 * <p>Her işlem önce kaynağın satırını kilitler; eşzamanlı ikinci onay kilidi bekler ve değişmiş
 * durumu görür (409). Onaysız talep ödenemez (409 {@code PAYMENT_APPROVAL_REQUIRED}); tutar
 * şirketin eşiği altındaysa onaysız doğrudan ödenir (avansta avans eşiği, diğerlerinde onay kutusu
 * eşiği); patron ya da finans kendi girdiği talebi doğrudan öder (onaylayan = ödeyen).
 */
@Service
public class ApprovalInboxService {

  static final int FACET_LIMIT = 50;
  private static final String FINANCE_APPROVE = "FINANCE_APPROVE";
  private static final Map<String, String> SORTS =
      Map.of(
          "requestedAt", "x.requested_at",
          "amount", "x.amount",
          "status", "x.status",
          "sourceType", "x.source_type");

  /** Kutu süzgeci; boş küme/null = süzgeç yok. {@code from}/{@code to} talep günü (dahil). */
  @Schema(name = "ApprovalInboxFilter")
  public record Filter(
      String search,
      Collection<ApprovalSource> sourceTypes,
      Collection<ApprovalStatus> statuses,
      Collection<UUID> branchIds,
      Collection<UUID> companyIds,
      LocalDate from,
      LocalDate to) {}

  /** Kilitli kaynağın işlem için gereken özeti. */
  private record Source(
      ApprovalSource type,
      UUID id,
      UUID companyId,
      UUID branchId,
      BigDecimal amount,
      String currency,
      UUID requesterId,
      UUID fallbackApprover,
      Instant fallbackApprovedAt) {}

  private final ApprovalInboxQuery query;
  private final PaymentEvidenceRepository evidences;
  private final DriverAdvanceRequestService advances;
  private final DriverAdvanceRequestRepository advanceRequests;
  private final DriverExpenseReviewService expenseReview;
  private final DriverExpenseRepository expenses;
  private final PaymentPlanService plans;
  private final PaymentPlanRepository planRepository;
  private final CompanySettingRepository settings;
  private final CompanyRepository companies;
  private final BranchScopeService scope;
  private final UserAccountRepository users;
  private final CompletenessService completeness;
  private final PersonalDataProtector protector;
  private final FundService funds;
  private final AuditService audit;
  private final TenantClock clock;
  private final RiskLimitService risks;

  @SuppressWarnings("java:S107")
  public ApprovalInboxService(
      ApprovalInboxQuery query,
      PaymentEvidenceRepository evidences,
      DriverAdvanceRequestService advances,
      DriverAdvanceRequestRepository advanceRequests,
      DriverExpenseReviewService expenseReview,
      DriverExpenseRepository expenses,
      PaymentPlanService plans,
      PaymentPlanRepository planRepository,
      CompanySettingRepository settings,
      CompanyRepository companies,
      BranchScopeService scope,
      UserAccountRepository users,
      CompletenessService completeness,
      PersonalDataProtector protector,
      FundService funds,
      AuditService audit,
      TenantClock clock,
      RiskLimitService risks) {
    this.query = query;
    this.evidences = evidences;
    this.advances = advances;
    this.advanceRequests = advanceRequests;
    this.expenseReview = expenseReview;
    this.expenses = expenses;
    this.plans = plans;
    this.planRepository = planRepository;
    this.settings = settings;
    this.companies = companies;
    this.scope = scope;
    this.users = users;
    this.completeness = completeness;
    this.protector = protector;
    this.funds = funds;
    this.audit = audit;
    this.clock = clock;
    this.risks = risks;
  }

  // --- okuma

  @Transactional(readOnly = true)
  public Page<ApprovalItemResponse> list(Filter filter, Pageable pageable) {
    Criteria criteria = criteria(filter);
    List<Row> rows =
        query.page(
            criteria, orderBy(pageable.getSort()), pageable.getPageSize(), pageable.getOffset());
    return new PageImpl<>(items(rows), pageable, query.count(criteria));
  }

  @Transactional(readOnly = true)
  public List<ApprovalFacetResponse> facets(Filter filter, String facet, String q) {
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
    List<ApprovalFacetResponse> result = new ArrayList<>();
    for (FacetField field : fields) {
      List<FacetRow> rows = query.facet(field, criteria, q, FACET_LIMIT + 1);
      boolean truncated = rows.size() > FACET_LIMIT;
      List<FacetRow> kept = truncated ? rows.subList(0, FACET_LIMIT) : rows;
      result.add(
          new ApprovalFacetResponse(
              field.key(),
              kept.stream()
                  .map(row -> new ApprovalFacetValueResponse(row.value(), row.label(), row.count()))
                  .toList(),
              truncated));
    }
    return result;
  }

  /** Tek talep; yoksa 404, iş yeri kapsam dışıysa 403. */
  @Transactional(readOnly = true)
  public ApprovalItemResponse get(ApprovalSource type, UUID id) {
    Row row = row(type, id);
    scope.requireVisible(row.branchId());
    return items(List.of(row)).get(0);
  }

  // --- işlemler (kaynağın kendi servisine gider)

  /**
   * Onay. İkinci onay düzeyi açıksa ilk onay yalnız izde tutulur (durum Onay Bekliyor), aynı kişi
   * ikinci kez onaylayamaz (409 {@code SECOND_APPROVER_REQUIRED}); ikinci kişinin onayı kaynağa
   * gider.
   */
  @Transactional
  public ApprovalItemResponse approve(
      ApprovalSource type, UUID id, String note, boolean withoutTrip) {
    Source source = lock(type, id);
    if (!status(type, id).undecided()) {
      throw stateInvalid();
    }
    if (type == ApprovalSource.RISK_LIMIT) {
      // P3 K7: risk onayı ödeme izi ve ikinci onay düzeyi kullanmaz; işlem zaten kaydedilmiştir.
      risks.decide(id, true, note);
      return current(type, id);
    }
    PaymentEvidence evidence = evidence(source);
    UUID me = currentUserId();
    CompanySetting setting = settings.findById(source.companyId()).orElse(null);
    if (setting != null && setting.isSecondApproval()) {
      if (me.equals(source.requesterId())) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "APPROVER_IS_REQUESTER",
            "İkinci onay düzeyi açık; talebi giren kişi onaylayamaz.");
      }
      if (evidence.getFirstApprovedBy() == null) {
        evidence.firstApproval(me, Instant.now());
        evidences.save(evidence);
        return current(type, id);
      }
      if (evidence.getFirstApprovedBy().equals(me)) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "SECOND_APPROVER_REQUIRED",
            "İkinci onay düzeyi açık; talebi başka bir yetkili onaylamalıdır.");
      }
    }
    switch (type) {
      case ADVANCE_REQUEST -> advances.approve(id);
      case DRIVER_EXPENSE -> expenseReview.approve(id, withoutTrip);
      case PAYMENT_REQUEST -> {
        submitDraft(id);
        plans.approve(id, note);
      }
      case RISK_LIMIT -> throw stateInvalid();
    }
    evidence.approved(me, Instant.now());
    evidences.save(evidence);
    return current(type, id);
  }

  /** Ret (neden zorunlu) kaynağın kendi ret yoluna gider. */
  @Transactional
  public ApprovalItemResponse reject(ApprovalSource type, UUID id, String reason) {
    lock(type, id);
    if (!status(type, id).undecided()) {
      throw stateInvalid();
    }
    String text = reason.trim();
    switch (type) {
      case ADVANCE_REQUEST -> advances.reject(id, text);
      case DRIVER_EXPENSE -> expenseReview.reject(id, text);
      case PAYMENT_REQUEST -> {
        submitDraft(id);
        plans.reject(id, text);
      }
      // P3 K7: ret yalnız kayıt düşer (gerekçeyle); sefer/fatura geri alınmaz.
      case RISK_LIMIT -> risks.decide(id, false, text);
    }
    audit.record(AuditEvent.APPROVAL_REJECTED, "APPROVAL:" + type + ":" + id, null);
    return current(type, id);
  }

  /** Talimat: onaylı talebe alıcı hesap (IBAN şifreli + maskeli) ya da "kendim gireceğim". */
  @Transactional
  public ApprovalItemResponse instruct(
      ApprovalSource type, UUID id, ApprovalInstructionRequest request) {
    Source source = lock(type, id);
    if (!status(type, id).payable()) {
      throw stateInvalid();
    }
    boolean self = Boolean.TRUE.equals(request.self());
    String iban =
        request.iban() == null || request.iban().isBlank()
            ? null
            : PersonalDataProtector.normalizeIban(request.iban());
    if (iban == null && !self) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "INSTRUCTION_TARGET_REQUIRED",
          "Alıcı IBAN yazılmalı ya da \"kendim gireceğim\" seçilmelidir.");
    }
    if (iban != null && !PersonalDataProtector.isValidIban(iban)) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "IBAN_INVALID", "IBAN geçersiz.");
    }
    PaymentEvidence evidence = evidence(source);
    evidence.instruct(
        currentUserId(),
        Instant.now(),
        self,
        iban == null ? null : protector.encrypt(iban),
        PersonalDataProtector.maskIban(iban),
        blankToNull(request.holder()),
        blankToNull(request.note()));
    evidences.save(evidence);
    return current(type, id);
  }

  /**
   * Ödeme kaynağın kendi servisiyle (para yalnız SettlementService); açıklamada ödeyenin adı.
   * İkinci ödeme 409 {@code APPROVAL_ALREADY_PAID}; onaysız talep eşik altında ya da
   * patron/finansın kendi talebinde doğrudan, diğerlerinde 409 {@code PAYMENT_APPROVAL_REQUIRED}.
   */
  @Transactional
  public ApprovalItemResponse pay(ApprovalSource type, UUID id, ApprovalPayRequest request) {
    Source source = lock(type, id);
    if (type == ApprovalSource.RISK_LIMIT) {
      throw stateInvalid();
    }
    ApprovalStatus status = status(type, id);
    if (status == ApprovalStatus.COMPLETED) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "APPROVAL_ALREADY_PAID", "Bu talep zaten ödendi.");
    }
    if (status == ApprovalStatus.REJECTED) {
      throw stateInvalid();
    }
    PaymentEvidence evidence = evidence(source);
    UUID me = currentUserId();
    boolean approved = status.payable();
    if (!approved) {
      if (withinLimit(source)) {
        approveSilently(type, id);
      } else if (me.equals(source.requesterId())
          && has(FINANCE_APPROVE)
          && !secondApprovalOn(source.companyId())) {
        approveSilently(type, id);
        evidence.approved(me, Instant.now());
      } else {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "PAYMENT_APPROVAL_REQUIRED",
            "Talep onaylanmadan ödenemez; tutar onaysız ödeme eşiğinin üstünde.");
      }
    }
    String payer = users.findById(me).map(UserAccount::getFullName).orElse("—");
    List<PaymentWarningResponse> warnings = new ArrayList<>();
    UUID settlementId =
        switch (type) {
          case ADVANCE_REQUEST -> {
            Settlement paid =
                advances.payFromInbox(
                    id,
                    new AdvancePayRequest(
                        request.fundAccountId(),
                        request.date(),
                        request.note(),
                        request.exchangeRate()));
            // P6-B7: normal ödeme ve plan ödemesiyle aynı uyarı kodları (üç yol).
            addWarnings(paid, warnings);
            yield paid.getId();
          }
          case DRIVER_EXPENSE -> {
            Settlement paid =
                expenseReview.pay(
                    id,
                    request.fundAccountId(),
                    request.date(),
                    request.exchangeRate(),
                    payer,
                    "pev:" + evidence.getId() + ":" + evidence.nextPayAttempt());
            addWarnings(paid, warnings);
            yield paid.getId();
          }
          case PAYMENT_REQUEST -> {
            FundAccount fund = funds.findVisible(request.fundAccountId());
            Settlement paid =
                plans.pay(
                    id,
                    new PayPlanRequest(
                        SettlementMethod.valueOf(fund.getKind().name()),
                        fund.getId(),
                        request.date(),
                        request.exchangeRate()),
                    payer);
            // P6-B7: normal ödeme ve plan ödemesiyle aynı uyarı kodları.
            addWarnings(paid, warnings);
            yield paid.getId();
          }
          case RISK_LIMIT -> throw stateInvalid();
        };
    evidence.paid(me, Instant.now(), settlementId);
    evidences.save(evidence);
    return current(type, id).withWarnings(List.copyOf(warnings));
  }

  // --- firma ayarı

  @Transactional(readOnly = true)
  public List<ApprovalSettingResponse> settings() {
    List<UUID> visible = scope.visibleCompanyIds();
    Map<UUID, CompanySetting> byCompany =
        settings.findAllById(visible).stream()
            .collect(Collectors.toMap(CompanySetting::getCompanyId, Function.identity()));
    return companies.findAllById(visible).stream()
        .map(company -> setting(company, byCompany.get(company.getId())))
        .toList();
  }

  @Transactional
  public ApprovalSettingResponse saveSetting(UUID companyId, ApprovalSettingRequest body) {
    scope.requireCompanyVisible(companyId);
    if (body.autoLimit() != null && body.currency() == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "CURRENCY_REQUIRED", "Eşik için para birimi seçilmelidir.");
    }
    CompanySetting setting =
        settings.findById(companyId).orElseGet(() -> new CompanySetting(companyId));
    boolean second = Boolean.TRUE.equals(body.secondApproval());
    setting.setApproval(body.autoLimit(), body.currency(), second);
    settings.save(setting);
    audit.record(
        AuditEvent.APPROVAL_SETTINGS_CHANGED,
        "COMPANY:" + companyId,
        (body.autoLimit() == null
                ? "limit=none"
                : "limit=" + body.autoLimit() + " " + body.currency())
            + " second="
            + second);
    return setting(companies.findById(companyId).orElseThrow(), setting);
  }

  // --- ters kayıt

  /** Ödemenin settlement'ı ters çevrildi: izdeki ödeme silinir (talep yeniden ödenebilir). */
  @EventListener
  public void onSettlementReversed(SettlementReversedEvent event) {
    evidences
        .findBySettlementIdAndDeletedFalse(event.settlementId())
        .ifPresent(
            evidence -> {
              evidence.paymentReversed();
              evidences.save(evidence);
            });
  }

  // --- iç

  /** Kaynağın satırını kilitler (eşzamanlı işlemler sıraya girer); kapsam dışı 403, yok 404. */
  private Source lock(ApprovalSource type, UUID id) {
    Source source =
        switch (type) {
          case ADVANCE_REQUEST -> {
            DriverAdvanceRequest r = advanceRequests.findForUpdate(id).orElseThrow(this::notFound);
            boolean decided =
                r.getStatus() == AdvanceStatus.APPROVED || r.getStatus() == AdvanceStatus.PAID;
            yield new Source(
                type,
                id,
                r.getCompanyId(),
                r.getBranchId(),
                r.getAmount(),
                r.getCurrency(),
                r.getRequestedByUserId(),
                decided ? r.getDecidedByUserId() : null,
                decided ? r.getDecidedAt() : null);
          }
          case DRIVER_EXPENSE -> {
            DriverExpense e =
                expenses.findForUpdate(id).filter(x -> !x.isDeleted()).orElseThrow(this::notFound);
            yield new Source(
                type,
                id,
                e.getCompanyId(),
                e.getBranchId(),
                e.getAmount(),
                e.getCurrency(),
                userIdByEmail(e.getCreatedBy()),
                null,
                null);
          }
          case PAYMENT_REQUEST -> {
            PaymentPlan p =
                planRepository
                    .findForUpdate(id)
                    .filter(PaymentPlan::isManual)
                    .orElseThrow(this::notFound);
            boolean decided =
                p.getStatus() == PlanStatus.APPROVED || p.getStatus() == PlanStatus.PAID;
            yield new Source(
                type,
                id,
                p.getCompanyId(),
                p.getBranchId(),
                p.getMoney().amount(),
                p.getMoney().currency(),
                userIdByEmail(p.getCreatedBy()),
                decided ? query.planApprover(id) : null,
                null);
          }
          case RISK_LIMIT -> {
            RiskLimitApproval k = risks.lock(id).orElseThrow(this::notFound);
            yield new Source(
                type,
                id,
                k.getCompanyId(),
                k.getBranchId(),
                k.getOperationAmount(),
                k.getOperationCurrency(),
                k.getRequestedBy(),
                null,
                null);
          }
        };
    scope.requireVisible(source.branchId());
    return source;
  }

  private ApprovalStatus status(ApprovalSource type, UUID id) {
    return ApprovalStatus.valueOf(row(type, id).status());
  }

  private Row row(ApprovalSource type, UUID id) {
    return query.one(type.name(), id).orElseThrow(this::notFound);
  }

  private ApprovalItemResponse current(ApprovalSource type, UUID id) {
    return items(List.of(row(type, id))).get(0);
  }

  /** Kaynağın izi; yoksa açılır. Eski uçtan onaylanmış kaynakta onaylayan kaynaktan alınır. */
  private PaymentEvidence evidence(Source source) {
    return evidences
        .findBySourceTypeAndSourceIdAndDeletedFalse(source.type(), source.id())
        .orElseGet(
            () -> {
              PaymentEvidence created =
                  new PaymentEvidence(
                      source.type(), source.id(), source.companyId(), source.branchId());
              if (source.fallbackApprover() != null) {
                created.approved(source.fallbackApprover(), source.fallbackApprovedAt());
              }
              return evidences.saveAndFlush(created);
            });
  }

  private static void addWarnings(Settlement paid, List<PaymentWarningResponse> warnings) {
    if (paid.getWarnings() != null) {
      paid.getWarnings()
          .forEach(w -> warnings.add(new PaymentWarningResponse(w.code(), w.message())));
    }
  }

  private boolean secondApprovalOn(UUID companyId) {
    CompanySetting setting = settings.findById(companyId).orElse(null);
    return setting != null && setting.isSecondApproval();
  }

  /** Doğrudan ödemede kaynağın onaylı duruma geçmesi (onaylayan izde ayrıca yazılır). */
  private void approveSilently(ApprovalSource type, UUID id) {
    switch (type) {
      case ADVANCE_REQUEST -> {
        // Avans servisi eşik altında onaysız öder; patronun kendi talebinde onay kaydedilir.
        if (!withinAdvanceLimit(id)) {
          advances.approve(id);
        }
      }
      case DRIVER_EXPENSE -> expenseReview.approve(id, false);
      case PAYMENT_REQUEST -> plans.approveForDirectPayment(id);
      case RISK_LIMIT -> throw stateInvalid();
    }
  }

  private boolean withinAdvanceLimit(UUID id) {
    DriverAdvanceRequest request = advanceRequests.findById(id).orElseThrow(this::notFound);
    CompanySetting setting = settings.findById(request.getCompanyId()).orElse(null);
    return setting != null
        && within(
            setting.getDriverAdvanceAutoLimit(),
            setting.getDriverAdvanceCurrency(),
            request.getAmount(),
            request.getCurrency());
  }

  private boolean withinLimit(Source source) {
    if (source.type() == ApprovalSource.ADVANCE_REQUEST) {
      return withinAdvanceLimit(source.id());
    }
    CompanySetting setting = settings.findById(source.companyId()).orElse(null);
    return setting != null
        && within(
            setting.getApprovalAutoLimit(),
            setting.getApprovalCurrency(),
            source.amount(),
            source.currency());
  }

  private static boolean within(
      BigDecimal limit, String limitCurrency, BigDecimal amount, String currency) {
    return limit != null && currency.equals(limitCurrency) && amount.compareTo(limit) <= 0;
  }

  /** Taslak ödeme talebi önce onaya gönderilir (plan akışı: taslak → onay bekliyor → karar). */
  private void submitDraft(UUID planId) {
    PaymentPlan plan = planRepository.findById(planId).orElseThrow(this::notFound);
    if (plan.getStatus() == PlanStatus.DRAFT) {
      plans.submit(planId);
    }
  }

  private List<ApprovalItemResponse> items(List<Row> rows) {
    List<UUID> evidenceIds = rows.stream().map(Row::evidenceId).filter(Objects::nonNull).toList();
    Map<UUID, PaymentEvidence> byId =
        evidenceIds.isEmpty()
            ? Map.of()
            : evidences.findAllById(evidenceIds).stream()
                .collect(Collectors.toMap(PaymentEvidence::getId, Function.identity()));
    Set<UUID> receipts = query.withReceipt(evidenceIds);
    Map<UUID, List<MissingItem>> missing =
        completeness.missing(Subject.PAYMENT_EVIDENCE, evidenceIds);
    Set<UUID> userIds = new HashSet<>();
    rows.forEach(
        r -> {
          userIds.add(r.approverId());
          userIds.add(r.payerId());
        });
    byId.values().forEach(e -> userIds.add(e.getFirstApprovedBy()));
    Map<UUID, String> names = names(userIds);
    List<ApprovalItemResponse> result = new ArrayList<>();
    for (Row r : rows) {
      PaymentEvidence e = r.evidenceId() == null ? null : byId.get(r.evidenceId());
      result.add(
          new ApprovalItemResponse(
              ApprovalSource.valueOf(r.sourceType()),
              r.sourceId(),
              r.referenceNo(),
              ApprovalStatus.valueOf(r.status()),
              r.companyId(),
              r.companyName(),
              r.branchId(),
              r.branchName(),
              r.requestedAt(),
              r.amount(),
              r.currency(),
              r.requesterName(),
              r.subjectName(),
              r.description(),
              e == null ? null : names.get(e.getFirstApprovedBy()),
              names.get(r.approverId()),
              e == null || r.approverId() == null ? null : e.getApprovedAt(),
              e == null ? null : e.getInstructedAt(),
              e != null && e.isInstructionSelf(),
              e == null ? null : e.getInstructionIbanMasked(),
              e == null ? null : e.getInstructionHolder(),
              e == null ? null : e.getInstructionNote(),
              names.get(r.payerId()),
              e == null ? null : e.getPaidAt(),
              e == null ? null : e.getSettlementId(),
              r.evidenceId(),
              r.evidenceId() != null && receipts.contains(r.evidenceId()),
              r.evidenceId() == null ? List.of() : missing.getOrDefault(r.evidenceId(), List.of()),
              List.of()));
    }
    return result;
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

  private UUID userIdByEmail(String email) {
    return email == null ? null : users.findByEmail(email).map(UserAccount::getId).orElse(null);
  }

  private Criteria criteria(Filter filter) {
    return new Criteria(
        scope.allowedOrNull(),
        filter.search() == null || filter.search().isBlank()
            ? null
            : filter.search().trim().toLowerCase(),
        filter.sourceTypes() == null
            ? null
            : filter.sourceTypes().stream().map(Enum::name).toList(),
        filter.statuses() == null ? null : filter.statuses().stream().map(Enum::name).toList(),
        filter.branchIds(),
        filter.companyIds(),
        filter.from() == null ? null : clock.startOf(filter.from()),
        filter.to() == null ? null : clock.startOf(filter.to().plusDays(1)));
  }

  private static String orderBy(Sort sort) {
    if (sort == null || sort.isUnsorted()) {
      return "x.requested_at desc";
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

  private static ApprovalSettingResponse setting(Company company, CompanySetting setting) {
    String name = company.getShortName() != null ? company.getShortName() : company.getTitle();
    return new ApprovalSettingResponse(
        company.getId(),
        name,
        setting == null ? null : setting.getApprovalAutoLimit(),
        setting == null ? null : setting.getApprovalCurrency(),
        setting != null && setting.isSecondApproval());
  }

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

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private static BusinessException stateInvalid() {
    return new BusinessException(
        HttpStatus.CONFLICT, "APPROVAL_STATE_INVALID", "Talep bu işlem için uygun durumda değil.");
  }

  private BusinessException notFound() {
    return new BusinessException(
        HttpStatus.NOT_FOUND, "APPROVAL_NOT_FOUND", "Onay talebi bulunamadı.");
  }
}
