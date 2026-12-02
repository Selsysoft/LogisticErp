package org.ece.blackrose.finance.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.domain.DensityThreshold;
import org.ece.blackrose.finance.domain.FinanceSettings;
import org.ece.blackrose.finance.domain.FinanceTypes.HeatmapPeriod;
import org.ece.blackrose.finance.domain.FinanceTypes.PaymentWarning;
import org.ece.blackrose.finance.domain.FinanceTypes.PlanStatus;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementMethod;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementType;
import org.ece.blackrose.finance.domain.PaymentPlan;
import org.ece.blackrose.finance.domain.PaymentPlanEvent;
import org.ece.blackrose.finance.domain.Settlement;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.DensityThresholdRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.FinanceSettingsRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.PaymentPlanEventRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.PaymentPlanRepository;
import org.ece.blackrose.finance.web.FinanceDtos.CreatePlanRequest;
import org.ece.blackrose.finance.web.FinanceDtos.CurrencyTotal;
import org.ece.blackrose.finance.web.FinanceDtos.DashboardResponse;
import org.ece.blackrose.finance.web.FinanceDtos.HeatmapCell;
import org.ece.blackrose.finance.web.FinanceDtos.PayPlanRequest;
import org.ece.blackrose.finance.web.FinanceDtos.PostponePlanRequest;
import org.ece.blackrose.finance.web.FinanceDtos.SaveThresholdRequest;
import org.ece.blackrose.finance.web.FinanceDtos.SettlementRequest;
import org.ece.blackrose.finance.web.FinanceMapper;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Taslak → onaya gönderildi → onaylandı/reddedildi → ödendi. Onaysız plan ödenemez. */
@Service
public class PaymentPlanService {

  private static final Set<PlanStatus> OPEN_STATUSES =
      Set.of(PlanStatus.DRAFT, PlanStatus.PENDING, PlanStatus.APPROVED);
  private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy-MM");
  private static final int WEEK_DAYS = 7;
  private static final int UPCOMING_LIMIT = 10;
  private static final String DIRECT_NOTE = "Doğrudan ödemede onay";

  private final PaymentPlanRepository plans;
  private final PaymentPlanEventRepository events;
  private final DensityThresholdRepository thresholds;
  private final AccountRepository accounts;
  private final SettlementService settlements;
  private final FinanceMapper mapper;
  private final FinanceSettingsRepository settingsRepository;
  private final AuditService audit;
  private final ApplicationEventPublisher publisher;
  private final CompanyResolver companies;
  private final BranchScopeService scope;
  private final AccountAccess access;
  private final CompanyIdentityRule identityRule;

  @SuppressWarnings("java:S107")
  public PaymentPlanService(
      PaymentPlanRepository plans,
      PaymentPlanEventRepository events,
      DensityThresholdRepository thresholds,
      AccountRepository accounts,
      SettlementService settlements,
      FinanceMapper mapper,
      FinanceSettingsRepository settingsRepository,
      AuditService audit,
      ApplicationEventPublisher publisher,
      CompanyResolver companies,
      BranchScopeService scope,
      AccountAccess access,
      CompanyIdentityRule identityRule) {
    this.scope = scope;
    this.access = access;
    this.identityRule = identityRule;
    this.companies = companies;
    this.publisher = publisher;
    this.settingsRepository = settingsRepository;
    this.audit = audit;
    this.plans = plans;
    this.events = events;
    this.thresholds = thresholds;
    this.accounts = accounts;
    this.settlements = settlements;
    this.mapper = mapper;
  }

  /**
   * Plan listesi süzgeçleri (12.2a §3.9): {@code statuses} boşsa tüm durumlar, {@code accountId}
   * {@code null} ise tüm cariler, {@code companyId} {@code null} ise konsolide.
   */
  public record PlanSearch(List<PlanStatus> statuses, UUID accountId, UUID companyId) {}

  @Transactional(readOnly = true)
  public Page<PaymentPlan> list(PlanStatus status, UUID companyId, Pageable pageable) {
    return list(
        new PlanSearch(status == null ? List.of() : List.of(status), null, companyId), pageable);
  }

  /** Cari verilmişse okunabilir olmalı (izinsiz kullanıcıya personel carisi 404). */
  @Transactional(readOnly = true)
  public Page<PaymentPlan> list(PlanSearch search, Pageable pageable) {
    if (search.accountId() != null) {
      access.readable(search.accountId());
    }
    List<PlanStatus> statuses =
        search.statuses() == null ? List.of() : search.statuses().stream().distinct().toList();
    return plans.search(
        statuses, search.accountId(), scope.filter(search.companyId(), null), pageable);
  }

  @Transactional(readOnly = true)
  public List<PaymentPlanEvent> history(UUID id) {
    plans.findById(id).ifPresent(plan -> scope.requireVisible(plan.getBranchId()));
    return events.findByPlanIdOrderByCreatedAt(id);
  }

  /**
   * Kullanıcı girişli elle plan: pasif cari 422, cari–şirket kimlik kuralı. Fatura ve sefer
   * kapanışının açtığı planlar {@link #create} ile türetilir ve bu kurala girmez (12.1 §3.1). Elle
   * plan ödeme talebidir ve onay kutusunda görünür (P6-B5, karar 8).
   */
  @Transactional
  public PaymentPlan createManual(CreatePlanRequest request) {
    identityRule.require(
        access.usableLocked(request.accountId()), companies.companyOf(request.branchId()));
    PaymentPlan plan = create(request, null);
    plan.markManual();
    return plan;
  }

  @Transactional
  public PaymentPlan create(CreatePlanRequest request, UUID purchaseInvoiceId) {
    if (!accounts.existsById(request.accountId())) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Cari bulunamadı.");
    }
    if (request.money().amount().signum() <= 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "AMOUNT_INVALID", "Tutar sıfırdan büyük olmalıdır.");
    }
    UUID companyId = companies.companyOf(request.branchId());
    PaymentPlan plan =
        plans.save(
            new PaymentPlan(
                request.accountId(),
                request.branchId(),
                companyId,
                request.money(),
                request.dueDate(),
                purchaseInvoiceId,
                request.description()));
    event(plan, "CREATED", null);
    return plan;
  }

  @Transactional
  public PaymentPlan submit(UUID id) {
    PaymentPlan plan =
        move(
            id,
            Set.of(PlanStatus.DRAFT, PlanStatus.REJECTED),
            PlanStatus.PENDING,
            "SUBMITTED",
            null);
    publish(plan, null);
    return plan;
  }

  @Transactional
  public PaymentPlan approve(UUID id, String note) {
    ensureApproverAllowed(lock(id));
    PaymentPlan plan = move(id, Set.of(PlanStatus.PENDING), PlanStatus.APPROVED, "APPROVED", note);
    publish(plan, note);
    return plan;
  }

  /**
   * Onay kutusunda patron/finansın kendi girdiği talebi doğrudan ödemesi (P6-B5): onaylayan =
   * ödeyen olduğundan kendi planını onaylama kuralı uygulanmaz. Taslak ya da onay bekleyen plan.
   */
  @Transactional
  public PaymentPlan approveForDirectPayment(UUID id) {
    PaymentPlan plan =
        move(
            id,
            Set.of(PlanStatus.DRAFT, PlanStatus.PENDING),
            PlanStatus.APPROVED,
            "APPROVED",
            DIRECT_NOTE);
    publish(plan, DIRECT_NOTE);
    return plan;
  }

  @Transactional
  public PaymentPlan reject(UUID id, String note) {
    // Planı düzeltecek kişi neyin eksik olduğunu bilmeli.
    if (note == null || note.isBlank()) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "REJECT_REASON_REQUIRED", "Ret gerekçesi yazılmalıdır.");
    }
    PaymentPlan plan = move(id, Set.of(PlanStatus.PENDING), PlanStatus.REJECTED, "REJECTED", note);
    plan.reject(note.strip());
    publish(plan, note.strip());
    return plan;
  }

  private void publish(PaymentPlan plan, String note) {
    publisher.publishEvent(
        new PlanDecisionEvent(
            plan,
            plan.getStatus(),
            AuthenticatedUser.current().map(AuthenticatedUser::email).orElse(null),
            note));
  }

  @Transactional
  public PaymentPlan cancel(UUID id, String note) {
    return move(
        id,
        Set.of(PlanStatus.DRAFT, PlanStatus.PENDING, PlanStatus.APPROVED, PlanStatus.REJECTED),
        PlanStatus.CANCELLED,
        "CANCELLED",
        note);
  }

  /**
   * Plan satırının kaynağı başka yoldan ödendi (P6-B5: sürücü masrafı onay kutusundan): açık plan
   * iptal edilir; ödenmiş ya da iptal plana dokunulmaz.
   */
  @Transactional
  public void cancelIfOpen(UUID id, String note) {
    PaymentPlan plan = plans.findForUpdate(id).orElse(null);
    if (plan == null
        || plan.getStatus() == PlanStatus.PAID
        || plan.getStatus() == PlanStatus.CANCELLED) {
      return;
    }
    plan.moveTo(PlanStatus.CANCELLED);
    event(plan, "CANCELLED", note);
  }

  /**
   * Planı kilitleyip ödenmiş mi söyler (P6-B5: bağlı kaynağın ikinci kez ödenmesini önler; kilit
   * işlem sonuna kadar plan ekranından eşzamanlı ödemeyi bekletir).
   */
  @Transactional
  public boolean lockAndCheckPaid(UUID id) {
    return plans.findForUpdate(id).map(plan -> plan.getStatus() == PlanStatus.PAID).orElse(false);
  }

  /** Ertelenen plan durumunu korur; tutar değişmediği için onay geçerliliğini yitirmez. */
  @Transactional
  public PaymentPlan postpone(UUID id, PostponePlanRequest request) {
    PaymentPlan plan = lock(id);
    if (!OPEN_STATUSES.contains(plan.getStatus())) {
      throw invalidState(plan);
    }
    if (!request.dueDate().isAfter(plan.getDueDate())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "POSTPONE_DATE_INVALID",
          "Yeni vade mevcut vadeden sonra olmalıdır.");
    }
    event(plan, "POSTPONED", plan.getDueDate() + " → " + request.dueDate());
    plan.postponeTo(request.dueDate());
    return plan;
  }

  @Transactional
  public Settlement pay(UUID id, PayPlanRequest request) {
    return pay(id, request, null);
  }

  /**
   * Ödeme; {@code payerName} verilirse açıklamaya "ödeyen: ad" eklenir (P4b kararı, onay kutusu
   * P6-B5).
   */
  @Transactional
  public Settlement pay(UUID id, PayPlanRequest request, String payerName) {
    PaymentPlan plan = lock(id);
    if (plan.getStatus() != PlanStatus.APPROVED) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "PLAN_NOT_APPROVED", "Onaylanmamış plan ödenemez.");
    }
    if (request.method() == SettlementMethod.CHECK) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "PLAN_METHOD_INVALID",
          "Plan ödemesi banka veya kasadan yapılır.");
    }
    SettlementRequest payment =
        new SettlementRequest(
            request.method(),
            plan.getAccountId(),
            plan.getBranchId(),
            request.fundAccountId(),
            null,
            null,
            null,
            plan.getMoney(),
            request.date(),
            payerName == null
                ? plan.getDescription()
                : LedgerDescriptions.fit(
                    (plan.getDescription() == null ? "Ödeme" : plan.getDescription())
                        + " · ödeyen: "
                        + payerName),
            request.exchangeRate());
    // P6-B7: uyarılar kayıttan önce, kullanıcı ödemesiyle aynı servisten; engel değildir.
    List<PaymentWarning> advisories = settlements.advise(SettlementType.PAYMENT, payment);
    Settlement settlement = settlements.create(SettlementType.PAYMENT, payment, null, plan.getId());
    settlement.setWarnings(advisories);
    plan.moveTo(PlanStatus.PAID);
    event(plan, "PAID", null);
    return settlement;
  }

  @Transactional(readOnly = true)
  public List<HeatmapCell> heatmap(
      LocalDate from, LocalDate to, HeatmapPeriod period, UUID companyId) {
    record Bucket(BigDecimal total, int count) {}
    Map<String, Bucket> buckets = new TreeMap<>();
    for (PaymentPlan plan :
        plans.dueBetween(OPEN_STATUSES, from, to, scope.filter(companyId, null))) {
      String label =
          period == HeatmapPeriod.MONTH
              ? plan.getDueDate().format(MONTH)
              : plan.getDueDate().toString();
      String key = label + "|" + plan.getMoney().currency();
      Bucket current = buckets.getOrDefault(key, new Bucket(BigDecimal.ZERO, 0));
      buckets.put(
          key, new Bucket(current.total().add(plan.getMoney().amount()), current.count() + 1));
    }
    Map<String, DensityThreshold> limits = new TreeMap<>();
    thresholds.findAll().forEach(limit -> limits.put(limit.getCurrency(), limit));
    List<HeatmapCell> cells = new ArrayList<>();
    buckets.forEach(
        (key, bucket) -> {
          String[] parts = key.split("\\|");
          DensityThreshold limit = limits.get(parts[1]);
          cells.add(
              new HeatmapCell(
                  parts[0],
                  parts[1],
                  bucket.total(),
                  bucket.count(),
                  limit == null ? null : limit.levelOf(bucket.total())));
        });
    return cells;
  }

  /**
   * Kiracı geneli (konsolide) özet; ana panodan çağrılır. Kapsamsızdır: ana pano önbelleği kiracı
   * başınadır, kapsam ve önbellek anahtarı ana pano adımında (B5) eklenir.
   */
  @Transactional(readOnly = true)
  public DashboardResponse dashboard(LocalDate today) {
    return summary(today, BranchFilter.all(null));
  }

  /** Finans panosu: şirket süzgeci ve kullanıcının iş yeri kapsamı. */
  @Transactional(readOnly = true)
  public DashboardResponse dashboard(LocalDate today, UUID companyId) {
    return summary(today, scope.filter(companyId, null));
  }

  private DashboardResponse summary(LocalDate today, BranchFilter filter) {
    List<PaymentPlan> overdue = plans.dueBefore(OPEN_STATUSES, today, filter);
    List<PaymentPlan> week =
        plans.dueBetween(OPEN_STATUSES, today, today.plusDays(WEEK_DAYS), filter);
    List<PaymentPlan> dueToday =
        week.stream().filter(plan -> plan.getDueDate().equals(today)).toList();
    return new DashboardResponse(
        totals(overdue),
        totals(dueToday),
        totals(week),
        plans.countByStatus(PlanStatus.PENDING, filter),
        week.stream()
            .sorted(Comparator.comparing(PaymentPlan::getDueDate))
            .limit(UPCOMING_LIMIT)
            .map(mapper::toResponse)
            .toList());
  }

  @Transactional
  public DensityThreshold saveThreshold(String currency, SaveThresholdRequest request) {
    if (request.low().compareTo(request.medium()) > 0
        || request.medium().compareTo(request.high()) > 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "THRESHOLD_ORDER_INVALID",
          "Eşikler küçükten büyüğe sıralanmalıdır.");
    }
    DensityThreshold threshold =
        thresholds
            .findById(currency)
            .orElseGet(
                () ->
                    new DensityThreshold(
                        currency, request.low(), request.medium(), request.high()));
    threshold.update(request.low(), request.medium(), request.high());
    return thresholds.save(threshold);
  }

  @Transactional(readOnly = true)
  public FinanceSettings settings() {
    return settingsRepository.findById(FinanceSettings.SINGLETON_ID).orElseThrow();
  }

  @Transactional
  public FinanceSettings updateSettings(
      Boolean allowSelfApproval, Boolean creditFeaturesEnabled, Boolean paymentPlanningEnabled) {
    FinanceSettings settings = settings();
    if (allowSelfApproval != null) {
      settings.update(allowSelfApproval);
      auditSetting("allowSelfApproval", allowSelfApproval);
    }
    if (creditFeaturesEnabled != null
        && creditFeaturesEnabled != settings.isCreditFeaturesEnabled()) {
      settings.updateCreditFeatures(creditFeaturesEnabled);
      auditSetting("creditFeaturesEnabled", creditFeaturesEnabled);
    }
    if (paymentPlanningEnabled != null
        && paymentPlanningEnabled != settings.isPaymentPlanningEnabled()) {
      settings.updatePaymentPlanning(paymentPlanningEnabled);
      auditSetting("paymentPlanningEnabled", paymentPlanningEnabled);
    }
    return settings;
  }

  private void auditSetting(String name, boolean value) {
    audit.record(AuditEvent.FINANCE_SETTINGS_UPDATED, name, String.valueOf(value));
  }

  /** Firma ayarı kapalıysa plan, onu oluşturan kişi tarafından onaylanamaz. */
  private void ensureApproverAllowed(PaymentPlan plan) {
    boolean ownPlan = AuthenticatedUser.require().email().equals(plan.getCreatedBy());
    if (ownPlan && !settings().isAllowSelfApproval()) {
      throw new BusinessException(
          HttpStatus.FORBIDDEN,
          "PLAN_SELF_APPROVAL",
          "Kendi oluşturduğunuz planı başka bir yetkili onaylamalıdır. Tek kişi çalışıyorsanız"
              + " Finans > Tanımlar'dan kendi planını onaylamaya izin verebilirsiniz.");
    }
  }

  @Transactional(readOnly = true)
  public List<DensityThreshold> listThresholds() {
    return thresholds.findAll();
  }

  private static List<CurrencyTotal> totals(List<PaymentPlan> list) {
    Map<String, CurrencyTotal> totals = new TreeMap<>();
    for (PaymentPlan plan : list) {
      String currency = plan.getMoney().currency();
      CurrencyTotal current =
          totals.getOrDefault(currency, new CurrencyTotal(currency, BigDecimal.ZERO, 0));
      totals.put(
          currency,
          new CurrencyTotal(
              currency, current.total().add(plan.getMoney().amount()), current.count() + 1));
    }
    return new ArrayList<>(totals.values());
  }

  private PaymentPlan move(
      UUID id, Set<PlanStatus> allowedFrom, PlanStatus target, String eventType, String note) {
    PaymentPlan plan = lock(id);
    if (!allowedFrom.contains(plan.getStatus())) {
      throw invalidState(plan);
    }
    plan.moveTo(target);
    event(plan, eventType, note);
    return plan;
  }

  private void event(PaymentPlan plan, String type, String note) {
    events.save(new PaymentPlanEvent(plan.getId(), type, note));
  }

  /** Satır kilidiyle plan; iş yeri kullanıcının kapsamında olmalı (aktiflik denetlenmez). */
  private PaymentPlan lock(UUID id) {
    PaymentPlan plan =
        plans
            .findForUpdate(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "PLAN_NOT_FOUND", "Plan bulunamadı."));
    scope.requireVisible(plan.getBranchId());
    return plan;
  }

  private static BusinessException invalidState(PaymentPlan plan) {
    return new BusinessException(
        HttpStatus.CONFLICT,
        "PLAN_INVALID_STATE",
        "Plan " + plan.getStatus() + " durumunda bu işlem yapılamaz.");
  }
}
