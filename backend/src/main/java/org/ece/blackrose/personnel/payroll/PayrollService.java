package org.ece.blackrose.personnel.payroll;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementMethod;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementType;
import org.ece.blackrose.finance.domain.FundAccount;
import org.ece.blackrose.finance.domain.Settlement;
import org.ece.blackrose.finance.repository.FinanceRepositories.FundAccountRepository;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.finance.service.FundService;
import org.ece.blackrose.finance.service.LedgerDescriptions;
import org.ece.blackrose.finance.service.LedgerService;
import org.ece.blackrose.finance.service.LedgerService.Posting;
import org.ece.blackrose.finance.service.SettlementReversedEvent;
import org.ece.blackrose.finance.service.SettlementService;
import org.ece.blackrose.finance.web.FinanceDtos.SettlementRequest;
import org.ece.blackrose.fleet.domain.DriverAdvanceRequest;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceStatus;
import org.ece.blackrose.fleet.domain.DriverLeaveRequest;
import org.ece.blackrose.fleet.domain.DriverLeaveTypes.LeaveStatus;
import org.ece.blackrose.fleet.domain.DriverLeaveTypes.LeaveType;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.personnel.domain.Personnel;
import org.ece.blackrose.personnel.payroll.PayrollDtos.AccrualChangeRequest;
import org.ece.blackrose.personnel.payroll.PayrollDtos.AccrualResponse;
import org.ece.blackrose.personnel.payroll.PayrollDtos.AccrueRequest;
import org.ece.blackrose.personnel.payroll.PayrollDtos.AdvanceOffset;
import org.ece.blackrose.personnel.payroll.PayrollDtos.Bonus;
import org.ece.blackrose.personnel.payroll.PayrollDtos.PaymentRequest;
import org.ece.blackrose.personnel.payroll.PayrollDtos.PaymentResponse;
import org.ece.blackrose.personnel.payroll.PayrollDtos.PaymentReverseRequest;
import org.ece.blackrose.personnel.payroll.PayrollDtos.PayrollRow;
import org.ece.blackrose.personnel.payroll.PayrollMath.CashSplit;
import org.ece.blackrose.personnel.payroll.PayrollRepositories.KindTotal;
import org.ece.blackrose.personnel.payroll.PayrollRepositories.SalaryAccrualRepository;
import org.ece.blackrose.personnel.payroll.PayrollRepositories.SalaryPaymentLineRepository;
import org.ece.blackrose.personnel.payroll.PayrollRepositories.SalaryPaymentRepository;
import org.ece.blackrose.personnel.payroll.PayrollTypes.AccrualStatus;
import org.ece.blackrose.personnel.payroll.PayrollTypes.LineKind;
import org.ece.blackrose.personnel.payroll.PayrollTypes.PartStatus;
import org.ece.blackrose.personnel.payroll.PayrollTypes.PayrollStatus;
import org.ece.blackrose.personnel.payroll.PayrollTypes.SalaryPart;
import org.ece.blackrose.personnel.payroll.PayrollTypes.SalaryPaymentStatus;
import org.ece.blackrose.personnel.salary.SalaryDefinition;
import org.ece.blackrose.personnel.salary.SalaryDefinitionRepository;
import org.ece.blackrose.personnel.service.AdvanceOffsets;
import org.ece.blackrose.personnel.service.PaymentFxPair;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Maaş hesapla, tahakkuk ve ödeme (P8-B2; 02 karar 15–18, 39–40). Maaş dışarıda hesaplanır; dönemde
 * geçerli tanımdan (P8-B1) iki parça tahakkuk personel carisine ALACAK yazılır (kaynak {@code
 * SALARY_ACCRUAL}/satır). Ödeme parça başına tektir ve {@link SettlementService} yolundan geçer. Ek
 * ödemede: izin kesintisi (gün × (resmi + elden) ÷ 30) eldenden düşer, aşan kısım sonraki aya borç
 * devreder; avans ve borç mahsubu yalnız eşleşme kaydıdır (defter satırı yazmaz); prim ödemede
 * ALACAK yazılır. Bakiye saklanmaz; cari yalnız {@link LedgerService} ile yazılır.
 */
@Service
public class PayrollService {

  public static final String SOURCE_ACCRUAL = "SALARY_ACCRUAL";
  public static final String SOURCE_BONUS = "SALARY_BONUS";
  public static final String SOURCE_DEDUCTION = "SALARY_DEDUCTION";
  public static final String SOURCE_CARRY = "SALARY_DEDUCTION_CARRY";

  /** Ödeme settlement anahtarı öneki ({@code spay:<ödeme>}); istemci anahtarı {@code spay:c:}. */
  public static final String KEY = "spay:";

  private static final String TRY = "TRY";
  private static final int KEY_MAX = 90;
  private static final String CLIENT_INDEX = "salary_payment_client_uq";
  private static final String POSTED_INDEX = "salary_payment_posted_uq";

  private final SalaryAccrualRepository accruals;
  private final SalaryPaymentRepository payments;
  private final SalaryPaymentLineRepository lines;
  private final SalaryDefinitionRepository definitions;
  private final BranchScopeService scope;
  private final LedgerService ledger;
  private final SettlementService settlements;
  private final FundService funds;
  private final FundAccountRepository fundAccounts;
  private final TenantClock clock;
  private final PaymentFxPair fxPair;
  private final AdvanceOffsets advanceOffsets;
  private final ExchangeRateService rates;

  @SuppressWarnings("java:S107")
  public PayrollService(
      SalaryAccrualRepository accruals,
      SalaryPaymentRepository payments,
      SalaryPaymentLineRepository lines,
      SalaryDefinitionRepository definitions,
      BranchScopeService scope,
      LedgerService ledger,
      SettlementService settlements,
      FundService funds,
      FundAccountRepository fundAccounts,
      TenantClock clock,
      PaymentFxPair fxPair,
      AdvanceOffsets advanceOffsets,
      ExchangeRateService rates) {
    this.rates = rates;
    this.fxPair = fxPair;
    this.advanceOffsets = advanceOffsets;
    this.accruals = accruals;
    this.payments = payments;
    this.lines = lines;
    this.definitions = definitions;
    this.scope = scope;
    this.ledger = ledger;
    this.settlements = settlements;
    this.funds = funds;
    this.fundAccounts = fundAccounts;
    this.clock = clock;
  }

  // --- maaş hesapla (tahakkuk)

  /**
   * Her personel için dönemde geçerli tanımdan iki parça tahakkuk. Mevcut etkin parça yeniden
   * yazılmaz, olduğu gibi döner. Tanımı olmayan personel 422 {@code SALARY_DEFINITION_MISSING}. İşe
   * giriş ya da çıkış ayın içindeyse tutar kıstelyevmdir: tanım × çalışılan gün ÷ 30 (DA-23). Sefer
   * ücretli şoförün resmi parçası cariye alacak yazmaz: ücret her şey dahildir, resmi maaş ödendiği
   * gün sefer hak edişinden düşülür ({@link #pay}).
   */
  @Transactional
  public List<AccrualResponse> accrue(AccrueRequest request) {
    YearMonth period = PayrollMath.period(request.period());
    List<AccrualResponse> result = new ArrayList<>();
    for (UUID personnelId : new LinkedHashSet<>(request.personnelIds())) {
      Personnel card = locked(personnelId);
      SalaryDefinition definition = definitionFor(card, period);
      int days = PayrollMath.workedDays(period, card.getHireDate(), card.getExitDate());
      for (SalaryPart part : SalaryPart.values()) {
        BigDecimal amount = PayrollMath.prorate(amountOf(definition, part), days);
        SalaryAccrual line =
            accruals
                .findByPersonnelIdAndPeriodAndPartAndStatus(
                    card.getId(), period.toString(), part, AccrualStatus.ACTIVE)
                .orElseGet(
                    () ->
                        write(
                            card,
                            period,
                            part,
                            new Money(amount, definition.getCurrency()),
                            definition.getId(),
                            days < PayrollMath.FULL_MONTH ? days : null,
                            feeCovered(definition, part)));
        result.add(toResponse(line));
      }
    }
    return result;
  }

  /**
   * O ay için tutar değişimi: eski satırın cari hareketi ters çevrilir, yeni satır yazılır. Ödenmiş
   * parça 409 {@code SALARY_ACCRUAL_PAID}.
   */
  @Transactional
  public AccrualResponse change(UUID id, AccrualChangeRequest request) {
    SalaryAccrual old = activeAccrual(id);
    Personnel card = locked(old.getPersonnelId());
    old = activeAccrual(id);
    if (payments.findByAccrualIdAndStatus(old.getId(), SalaryPaymentStatus.POSTED).isPresent()) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "SALARY_ACCRUAL_PAID",
          "Ödenmiş maaş parçasının tutarı değiştirilemez; önce ödemeyi iptal edin.");
    }
    YearMonth period = YearMonth.parse(old.getPeriod());
    ledger.reverseSource(
        SOURCE_ACCRUAL,
        old.getId(),
        accrualDate(period),
        LedgerDescriptions.fit(describe("Tahakkuk değişimi", old.getPart(), period, card)));
    old.markReplaced();
    accruals.saveAndFlush(old);
    SalaryAccrual next =
        write(
            card,
            period,
            old.getPart(),
            new Money(request.amount(), old.getCurrency()),
            old.getSalaryDefinitionId(),
            null,
            feeCovered(
                definitions.findById(old.getSalaryDefinitionId()).orElse(null), old.getPart()));
    old.linkReplacement(next.getId());
    accruals.save(old);
    return toResponse(next);
  }

  // --- ödeme

  /**
   * Parça ödemesi. Aynı {@code Idempotency-Key} aynı ödemeyi döner; anahtarsız ikinci ödeme 409
   * {@code SALARY_PART_ALREADY_PAID}. Avans/borç mahsubu Ana ödemeye bağlanamaz (422 {@code
   * SALARY_OFFSET_OFFICIAL}).
   */
  @Transactional
  public PaymentResponse pay(PaymentRequest request, String idempotencyKey) {
    YearMonth period = PayrollMath.period(request.period());
    Personnel card = locked(request.personnelId());
    if (idempotencyKey != null && idempotencyKey.length() > KEY_MAX) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "IDEMPOTENCY_KEY_INVALID", "İşlem anahtarı çok uzun.");
    }
    String clientKey = idempotencyKey == null ? null : KEY + "c:" + idempotencyKey;
    if (clientKey != null) {
      SalaryPayment existing = payments.findByClientKey(clientKey).orElse(null);
      if (existing != null) {
        if (!existing.getPersonnelId().equals(card.getId())
            || !existing.getPeriod().equals(period.toString())
            || existing.getPart() != request.part()) {
          throw new BusinessException(
              HttpStatus.UNPROCESSABLE_ENTITY,
              "IDEMPOTENCY_KEY_REUSED",
              "Bu işlem anahtarı başka bir kayıt için kullanılmış.");
        }
        return toResponse(existing);
      }
    }
    SalaryAccrual accrual =
        accruals
            .findByPersonnelIdAndPeriodAndPartAndStatus(
                card.getId(), period.toString(), request.part(), AccrualStatus.ACTIVE)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "SALARY_NOT_ACCRUED",
                        "Bu dönem için maaş hesaplanmamış; önce \"Maaş hesapla\"."));
    if (payments
        .findByAccrualIdAndStatus(accrual.getId(), SalaryPaymentStatus.POSTED)
        .isPresent()) {
      throw alreadyPaid();
    }
    List<AdvanceOffset> advanceOffsets =
        request.advances() == null ? List.of() : request.advances();
    BigDecimal debtOffset = request.debtOffset() == null ? BigDecimal.ZERO : request.debtOffset();
    if (request.part() == SalaryPart.OFFICIAL
        && (!advanceOffsets.isEmpty() || debtOffset.signum() > 0)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "SALARY_OFFSET_OFFICIAL",
          "Avans ve borç yalnız Ek ödemeden düşülür; Ana ödemeye bağlanamaz.");
    }
    Plan plan =
        request.part() == SalaryPart.CASH
            ? cashPlan(card, period, accrual, advanceOffsets, debtOffset)
            : Plan.none();
    Bonus bonus = request.bonus();
    BigDecimal bonusAmount = bonus == null ? BigDecimal.ZERO : bonus.amount();
    if (bonus != null) {
      checkBonus(card, period, bonus, Boolean.TRUE.equals(request.confirmWarnings()));
    }
    BigDecimal payout =
        PayrollMath.cashPayout(
            accrual.getAmount(), plan.split().absorbed(), plan.offsets(), bonusAmount);

    FundAccount fund = null;
    Money money = null;
    BigDecimal rate = request.exchangeRate();
    if (payout.signum() > 0) {
      if (request.fundAccountId() == null) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "FUND_REQUIRED", "Banka/kasa hesabı seçilmelidir.");
      }
      fund = funds.findVisible(request.fundAccountId());
      FundService.requireActive(fund);
      fundAccounts.lockAll(List.of(fund.getId()));
      money = paymentMoney(payout, accrual.getCurrency(), fund.getCurrency(), rate);
    }
    SalaryPayment payment =
        new SalaryPayment(
            accrual,
            fund == null ? null : fund.getId(),
            request.date(),
            payout,
            rate,
            blankToNull(request.note()),
            clientKey);
    try {
      payments.saveAndFlush(payment);
    } catch (DataIntegrityViolationException ex) {
      String cause = String.valueOf(ex.getMostSpecificCause().getMessage());
      if (cause.contains(CLIENT_INDEX)) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "IDEMPOTENCY_IN_PROGRESS",
            "İstek işleniyor; lütfen tekrar deneyin.");
      }
      if (cause.contains(POSTED_INDEX)) {
        throw alreadyPaid();
      }
      throw ex;
    }
    String suffix = " " + period + " · " + card.getFullName();
    if (fund != null) {
      Settlement settlement =
          settlements.create(
              SettlementType.PAYMENT,
              new SettlementRequest(
                  SettlementMethod.valueOf(fund.getKind().name()),
                  card.getAccountId(),
                  card.getBranchId(),
                  fund.getId(),
                  null,
                  null,
                  null,
                  money,
                  request.date(),
                  LedgerDescriptions.fit("Maaş ödemesi (" + label(request.part()) + ")" + suffix),
                  Objects.equals(money.currency(), TRY) ? null : rate),
              KEY + payment.getId(),
              null);
      payment.linkSettlement(settlement.getId());
      payments.save(payment);
      // Cari maaş parasında kapanır (hesap parası farklıysa çevrim çifti). Sefer ücretli şoförün
      // resmi maaşı ücret parasında kapanır: ödeme gününün kuruyla sefer hak edişinden düşer.
      Money fee = feeObligation(accrual, payout, request.date(), fund.getCurrency(), rate);
      fxPair.post(
          card.getAccountId(),
          card.getBranchId(),
          fee == null ? new Money(payout, accrual.getCurrency()) : fee,
          null,
          money,
          Objects.equals(money.currency(), TRY) ? null : rate,
          request.date(),
          "Maaş ödemesi ("
              + label(request.part())
              + ")"
              + suffix
              + (fee == null ? "" : " · sefer hakedişinden mahsup"),
          settlement.getId());
    }
    List<SalaryPaymentLine> rows = new ArrayList<>();
    if (plan.split().absorbed().signum() > 0) {
      rows.add(SalaryPaymentLine.deduction(payment, plan.split().absorbed(), plan.leaveDays()));
    }
    if (plan.split().carry().signum() > 0) {
      rows.add(SalaryPaymentLine.of(payment, LineKind.DEDUCTION_CARRY, plan.split().carry()));
    }
    for (AdvanceOffset offset : advanceOffsets) {
      rows.add(SalaryPaymentLine.advance(payment, offset.advanceId(), offset.amount()));
    }
    if (debtOffset.signum() > 0) {
      rows.add(SalaryPaymentLine.of(payment, LineKind.DEBT_OFFSET, debtOffset));
    }
    if (bonus != null) {
      rows.add(
          SalaryPaymentLine.bonus(
              payment, bonus.amount(), bonus.shipmentId(), blankToNull(bonus.note())));
    }
    lines.saveAll(rows);
    for (SalaryPaymentLine row : rows) {
      post(card, payment, row, suffix);
    }
    return toResponse(payment, rows);
  }

  /**
   * Ödemenin settlement'ı ters çevrildi: prim, kesinti ve devreden borç hareketleri aynı tarihle
   * ters çevrilir; mahsuplar ödeme durumundan türediği için serbest kalır.
   */
  @EventListener
  public void onSettlementReversed(SettlementReversedEvent event) {
    payments
        .findBySettlementId(event.settlementId())
        .ifPresent(payment -> reverseLines(payment, event.date()));
  }

  /**
   * Ödemenin geri alınması (P8 düzeltme): settlement'lı ödemede settlement ters çevrilir (para,
   * cari ve çevrim çifti aynı yoldan; olay satırları ters çevirir). Kasadan çıkışı 0 olan ödemede
   * (kesinti eldeni aşınca ya da mahsuplar eldeni kapatınca) settlement yoktur; prim, kesinti ve
   * devreden borç satırları doğrudan ters çevrilir, mahsuplar serbest kalır. Sonra tahakkuk
   * değiştirilebilir ve parça yeniden ödenebilir.
   */
  @Transactional
  public PaymentResponse reversePayment(UUID id, PaymentReverseRequest request) {
    SalaryPayment found = payments.findById(id).orElseThrow(PayrollService::paymentNotFound);
    locked(found.getPersonnelId());
    SalaryPayment payment = payments.findById(id).orElseThrow(PayrollService::paymentNotFound);
    if (payment.getStatus() != SalaryPaymentStatus.POSTED) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "SALARY_PAYMENT_NOT_POSTED", "Bu ödeme zaten geri alınmış.");
    }
    if (payment.getSettlementId() != null) {
      settlements.reverse(
          payment.getSettlementId(),
          request.date(),
          request.reason() == null ? "Maaş ödemesi geri alındı" : request.reason());
    } else {
      reverseLines(payment, request.date());
    }
    return toResponse(payment);
  }

  /** Prim, kesinti ve devreden borç hareketleri aynı tarihle ters; ödeme REVERSED. */
  private void reverseLines(SalaryPayment payment, LocalDate date) {
    for (SalaryPaymentLine row : lines.findByPaymentIdIn(List.of(payment.getId()))) {
      String source = source(row.getKind());
      if (source != null) {
        ledger.reverseSource(
            source,
            row.getId(),
            date,
            LedgerDescriptions.fit("Maaş ödemesi iptali: " + payment.getPeriod()));
      }
    }
    payment.reversed();
    payments.save(payment);
  }

  private static BusinessException paymentNotFound() {
    return new BusinessException(
        HttpStatus.NOT_FOUND, "SALARY_PAYMENT_NOT_FOUND", "Maaş ödemesi bulunamadı.");
  }

  // --- liste

  /** Bordro listesi: dönemde tahakkuku ya da geçerli tanımı olan, kapsamdaki personel. */
  @Transactional(readOnly = true)
  public List<PayrollRow> list(
      String periodText, String search, List<UUID> companyIds, List<UUID> branchIds) {
    YearMonth period = PayrollMath.period(periodText);
    BranchFilter filter = scope.filter(null, branchIds);
    String q =
        search == null || search.isBlank()
            ? ""
            : "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
    boolean anyCompany = companyIds == null || companyIds.isEmpty();
    List<Personnel> people =
        accruals.payrollPeople(
            filter.allBranches(),
            nonEmpty(filter.branchIds()),
            anyCompany,
            anyCompany ? List.of(BranchFilter.NONE) : companyIds,
            q,
            period.toString(),
            period.atDay(1),
            period.atEndOfMonth());
    if (people.isEmpty()) {
      return List.of();
    }
    List<UUID> ids = people.stream().map(Personnel::getId).toList();
    Map<UUID, Map<SalaryPart, SalaryAccrual>> accrued = new HashMap<>();
    for (SalaryAccrual a :
        accruals.findByPersonnelIdInAndPeriodAndStatus(
            ids, period.toString(), AccrualStatus.ACTIVE)) {
      accrued
          .computeIfAbsent(a.getPersonnelId(), k -> new EnumMap<>(SalaryPart.class))
          .put(a.getPart(), a);
    }
    List<SalaryPayment> posted =
        payments.findByPersonnelIdInAndPeriodAndStatus(
            ids, period.toString(), SalaryPaymentStatus.POSTED);
    Map<UUID, List<SalaryPayment>> paymentsOf = new HashMap<>();
    posted.forEach(
        p -> paymentsOf.computeIfAbsent(p.getPersonnelId(), k -> new ArrayList<>()).add(p));
    Map<UUID, List<SalaryPaymentLine>> linesOf = new HashMap<>();
    if (!posted.isEmpty()) {
      for (SalaryPaymentLine l :
          lines.findByPaymentIdIn(posted.stream().map(SalaryPayment::getId).toList())) {
        linesOf.computeIfAbsent(l.getPaymentId(), k -> new ArrayList<>()).add(l);
      }
    }
    Map<UUID, BigDecimal> debts = openDebts(ids);
    List<UUID> drivers =
        people.stream().map(Personnel::getDriverId).filter(Objects::nonNull).toList();
    Map<UUID, Integer> leaveDays = leaveDays(drivers, period);
    Map<UUID, BigDecimal> openAdvances = openAdvances(drivers);

    List<PayrollRow> rows = new ArrayList<>();
    for (Personnel card : people) {
      Map<SalaryPart, SalaryAccrual> parts = accrued.getOrDefault(card.getId(), Map.of());
      SalaryAccrual official = parts.get(SalaryPart.OFFICIAL);
      SalaryAccrual cash = parts.get(SalaryPart.CASH);
      Map<SalaryPart, SalaryPayment> paid = new EnumMap<>(SalaryPart.class);
      paymentsOf.getOrDefault(card.getId(), List.of()).forEach(p -> paid.put(p.getPart(), p));
      Map<LineKind, BigDecimal> totals = new EnumMap<>(LineKind.class);
      int days = card.getDriverId() == null ? 0 : leaveDays.getOrDefault(card.getDriverId(), 0);
      int shownDays = days;
      for (SalaryPayment p : paid.values()) {
        for (SalaryPaymentLine l : linesOf.getOrDefault(p.getId(), List.of())) {
          totals.merge(l.getKind(), l.getAmount(), BigDecimal::add);
          if (l.getKind() == LineKind.LEAVE_DEDUCTION && l.getLeaveDays() != null) {
            shownDays = l.getLeaveDays();
          }
        }
      }
      BigDecimal officialAmount = amount(official);
      BigDecimal cashAmount = amount(cash);
      BigDecimal deduction;
      BigDecimal carry;
      if (paid.containsKey(SalaryPart.CASH)) {
        deduction = totals.getOrDefault(LineKind.LEAVE_DEDUCTION, BigDecimal.ZERO);
        carry = totals.getOrDefault(LineKind.DEDUCTION_CARRY, BigDecimal.ZERO);
      } else {
        CashSplit preview =
            PayrollMath.split(
                PayrollMath.leaveDeduction(days, officialAmount, cashAmount), cashAmount);
        deduction = preview.absorbed();
        carry = preview.carry();
      }
      BigDecimal remaining = BigDecimal.ZERO;
      if (official != null && !paid.containsKey(SalaryPart.OFFICIAL)) {
        remaining = remaining.add(officialAmount);
      }
      if (cash != null && !paid.containsKey(SalaryPart.CASH)) {
        remaining = remaining.add(cashAmount.subtract(deduction));
      }
      BigDecimal paidTotal =
          paid.values().stream()
              .map(SalaryPayment::getAmount)
              .reduce(BigDecimal.ZERO, BigDecimal::add);
      PartStatus officialStatus = partStatus(official, paid.containsKey(SalaryPart.OFFICIAL));
      PartStatus cashStatus = partStatus(cash, paid.containsKey(SalaryPart.CASH));
      rows.add(
          new PayrollRow(
              card.getId(),
              card.getFullName(),
              card.getPosition(),
              card.getBranchId(),
              card.getDriverId() != null,
              period.toString(),
              official != null ? official.getCurrency() : cash != null ? cash.getCurrency() : null,
              official == null ? null : official.getId(),
              cash == null ? null : cash.getId(),
              official == null ? null : officialAmount,
              cash == null ? null : cashAmount,
              shownDays,
              deduction,
              carry,
              totals.getOrDefault(LineKind.ADVANCE_OFFSET, BigDecimal.ZERO),
              totals.getOrDefault(LineKind.DEBT_OFFSET, BigDecimal.ZERO),
              totals.getOrDefault(LineKind.BONUS, BigDecimal.ZERO),
              paidTotal,
              remaining,
              card.getDriverId() == null
                  ? BigDecimal.ZERO
                  : openAdvances.getOrDefault(card.getDriverId(), BigDecimal.ZERO),
              debts.getOrDefault(card.getId(), BigDecimal.ZERO),
              officialStatus,
              cashStatus,
              status(officialStatus, cashStatus)));
    }
    return rows;
  }

  // --- iç kurallar

  /** Ek ödeme planı: kesinti, devreden borç ve mahsuplar (doğrulanmış). */
  record Plan(CashSplit split, int leaveDays, BigDecimal offsets) {

    static Plan none() {
      return new Plan(new CashSplit(BigDecimal.ZERO, BigDecimal.ZERO), 0, BigDecimal.ZERO);
    }
  }

  private Plan cashPlan(
      Personnel card,
      YearMonth period,
      SalaryAccrual cash,
      List<AdvanceOffset> advanceOffsets,
      BigDecimal debtOffset) {
    BigDecimal official =
        accruals
            .findByPersonnelIdAndPeriodAndPartAndStatus(
                card.getId(), period.toString(), SalaryPart.OFFICIAL, AccrualStatus.ACTIVE)
            .map(SalaryAccrual::getAmount)
            .orElse(BigDecimal.ZERO);
    int days =
        card.getDriverId() == null
            ? 0
            : leaveDays(List.of(card.getDriverId()), period).getOrDefault(card.getDriverId(), 0);
    CashSplit split =
        PayrollMath.split(
            PayrollMath.leaveDeduction(days, official, cash.getAmount()), cash.getAmount());
    BigDecimal offsets = checkAdvances(card, cash.getCurrency(), advanceOffsets);
    if (debtOffset.signum() > 0) {
      BigDecimal open =
          openDebts(List.of(card.getId())).getOrDefault(card.getId(), BigDecimal.ZERO);
      if (debtOffset.compareTo(open) > 0) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "SALARY_DEBT_OFFSET_EXCEEDS",
            "Borç mahsubu açık borcu aşıyor.",
            List.of("max=" + plain(open)));
      }
      offsets = offsets.add(debtOffset);
    }
    BigDecimal available = cash.getAmount().subtract(split.absorbed());
    if (offsets.compareTo(available) > 0) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "SALARY_OFFSET_EXCEEDS_CASH",
          "Avans ve borç mahsubu Ek ödemenin kalanını aşıyor.",
          List.of("max=" + plain(available)));
    }
    return new Plan(split, days, offsets);
  }

  /** Avans mahsubu: sürücünün ödenmiş avansı, aynı para birimi, açık tutarı aşmadan. */
  private BigDecimal checkAdvances(Personnel card, String currency, List<AdvanceOffset> offsets) {
    if (offsets.isEmpty()) {
      return BigDecimal.ZERO;
    }
    Set<UUID> seen = new HashSet<>();
    for (AdvanceOffset offset : offsets) {
      if (!seen.add(offset.advanceId())) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST,
            "SALARY_ADVANCE_DUPLICATE",
            "Aynı avans birden fazla mahsup edilemez.");
      }
    }
    Map<UUID, DriverAdvanceRequest> paid = new HashMap<>();
    if (card.getDriverId() != null) {
      for (DriverAdvanceRequest a :
          lines.advances(List.of(card.getDriverId()), AdvanceStatus.PAID)) {
        paid.put(a.getId(), a);
      }
    }
    advanceOffsets.lock(seen);
    Map<UUID, BigDecimal> used = advanceOffsets.used(seen);
    BigDecimal total = BigDecimal.ZERO;
    for (AdvanceOffset offset : offsets) {
      DriverAdvanceRequest advance = paid.get(offset.advanceId());
      if (advance == null || !advance.getCurrency().equals(currency)) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "SALARY_ADVANCE_INVALID",
            "Mahsup edilecek avans bu personelin ödenmiş avansı değil.",
            List.of("advanceId=" + offset.advanceId()));
      }
      BigDecimal open =
          advance.getAmount().subtract(used.getOrDefault(advance.getId(), BigDecimal.ZERO));
      if (offset.amount().compareTo(open) > 0) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "SALARY_ADVANCE_OFFSET_EXCEEDS",
            "Mahsup tutarı avansın açık tutarını aşıyor.",
            List.of("advanceId=" + offset.advanceId(), "max=" + plain(open)));
      }
      total = total.add(offset.amount());
    }
    return total;
  }

  /** Prim: sefer varsa geçerli olmalı; aynı personel + dönem + sefer için ikincisi uyarı. */
  private void checkBonus(Personnel card, YearMonth period, Bonus bonus, boolean confirmed) {
    if (bonus.shipmentId() != null && !lines.shipmentExists(bonus.shipmentId())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY, "SHIPMENT_NOT_FOUND", "Sefer bulunamadı.");
    }
    if (!confirmed
        && lines.bonusExists(
            card.getId(),
            period.toString(),
            bonus.shipmentId(),
            SalaryPaymentStatus.POSTED,
            LineKind.BONUS)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "SALARY_BONUS_DUPLICATE",
          "Bu personele bu dönem ve sefer için prim zaten yazılmış; yine de eklemek için onaylayın.");
    }
  }

  /** Hesap parası parçanınkinden farklıysa çapraz kur: TL parça ÷ kur (1 birim = kaç TL). */
  static Money paymentMoney(
      BigDecimal payout, String currency, String fundCurrency, BigDecimal rate) {
    if (fundCurrency.equals(currency)) {
      return new Money(payout, currency);
    }
    if (!TRY.equals(currency) || rate == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "SALARY_CROSS_RATE_REQUIRED",
          "Hesabın para birimi maaşınkinden farklı; kur girilmelidir.");
    }
    return new Money(payout.divide(rate, 2, RoundingMode.HALF_UP), fundCurrency);
  }

  private void post(Personnel card, SalaryPayment payment, SalaryPaymentLine row, String suffix) {
    String source = source(row.getKind());
    if (source == null) {
      return;
    }
    Direction direction = row.getKind() == LineKind.BONUS ? Direction.CREDIT : Direction.DEBIT;
    String text =
        switch (row.getKind()) {
          case BONUS -> "Prim tahakkuku";
          case LEAVE_DEDUCTION -> "İzin kesintisi (" + row.getLeaveDays() + " gün)";
          default -> "İzin kesintisi devri (sonraki aya borç)";
        };
    ledger.post(
        new Posting(
            card.getAccountId(),
            card.getBranchId(),
            direction,
            new Money(row.getAmount(), row.getCurrency()),
            payment.getPaymentDate(),
            LedgerDescriptions.fit(text + suffix),
            source,
            row.getId(),
            null));
  }

  /** Defter yazan satırların kaynağı; mahsuplar yazmaz ({@code null}). */
  static String source(LineKind kind) {
    return switch (kind) {
      case BONUS -> SOURCE_BONUS;
      case LEAVE_DEDUCTION -> SOURCE_DEDUCTION;
      case DEDUCTION_CARRY -> SOURCE_CARRY;
      case ADVANCE_OFFSET, DEBT_OFFSET -> null;
    };
  }

  /**
   * Tahakkuk satırı ve cari ALACAK'ı. {@code days}: kıstelyevm gün sayısı (tam ayda boş, açıklamaya
   * yazılır). {@code feeCovered}: sefer ücretli şoförün resmi parçası; satır yazılır, cari hareketi
   * yazılmaz (hak ediş sefer ücretinde).
   */
  private SalaryAccrual write(
      Personnel card,
      YearMonth period,
      SalaryPart part,
      Money money,
      UUID definitionId,
      Integer days,
      boolean feeCovered) {
    SalaryAccrual line =
        accruals.saveAndFlush(
            new SalaryAccrual(card, period.toString(), part, money, definitionId));
    if (money.amount().signum() > 0 && !feeCovered) {
      ledger.post(
          new Posting(
              card.getAccountId(),
              card.getBranchId(),
              Direction.CREDIT,
              money,
              accrualDate(period),
              LedgerDescriptions.fit(
                  describe(
                      days == null ? "Maaş tahakkuku" : "Maaş tahakkuku (kıst " + days + " gün)",
                      part,
                      period,
                      card)),
              SOURCE_ACCRUAL,
              line.getId(),
              null));
    }
    return line;
  }

  /** Sefer ücretli tanımın resmi parçası: hak ediş sefer ücretinde, cari ayrıca alacak yazmaz. */
  private static boolean feeCovered(SalaryDefinition definition, SalaryPart part) {
    return definition != null
        && part == SalaryPart.OFFICIAL
        && definition.getPayModel() == SalaryDefinition.PayModel.TRIP_FEE;
  }

  /**
   * Sefer ücretli şoförün resmi maaş ödemesi (DA-23): ödenen tutarın TL karşılığı ödeme gününün
   * kuruyla ücret parasına çevrilir; cari kur çevrim çiftiyle o parada kapanır, yani resmi maaş
   * sefer hak edişinden düşer. Ücret parası resmi maaşınkiyle aynıysa ya da tanım aylıksa {@code
   * null}.
   */
  private Money feeObligation(
      SalaryAccrual accrual,
      BigDecimal payout,
      LocalDate date,
      String fundCurrency,
      BigDecimal rate) {
    if (accrual.getPart() != SalaryPart.OFFICIAL || accrual.getSalaryDefinitionId() == null) {
      return null;
    }
    SalaryDefinition definition =
        definitions.findById(accrual.getSalaryDefinitionId()).orElse(null);
    if (!feeCovered(definition, SalaryPart.OFFICIAL)) {
      return null;
    }
    String target = definition.getTripFeeCurrency();
    if (target == null || target.equals(accrual.getCurrency())) {
      return null;
    }
    BigDecimal tl = rates.convert(new Money(payout, accrual.getCurrency()), date, null).tlAmount();
    BigDecimal targetRate =
        target.equals(fundCurrency) && rate != null
            ? rate
            : rates.convert(new Money(BigDecimal.ONE, target), date, null).rate();
    return new Money(tl.divide(targetRate, 2, RoundingMode.HALF_UP), target);
  }

  /** Dönem sonu; içinde bulunulan ay için bugün. */
  private LocalDate accrualDate(YearMonth period) {
    LocalDate end = period.atEndOfMonth();
    LocalDate today = clock.today();
    return end.isAfter(today) && !period.atDay(1).isAfter(today) ? today : end;
  }

  private SalaryDefinition definitionFor(Personnel card, YearMonth period) {
    LocalDate start = period.atDay(1);
    LocalDate end = period.atEndOfMonth();
    return definitions.findByPersonnelIdOrderByValidFrom(card.getId()).stream()
        .filter(d -> !d.getValidFrom().isAfter(end))
        .filter(d -> d.getValidTo() == null || !d.getValidTo().isBefore(start))
        .max(Comparator.comparing(SalaryDefinition::getValidFrom))
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "SALARY_DEFINITION_MISSING",
                    "Bu dönem için maaş tanımı yok: " + card.getFullName(),
                    List.of("personnelId=" + card.getId())));
  }

  private Map<UUID, Integer> leaveDays(List<UUID> drivers, YearMonth period) {
    Map<UUID, Integer> days = new HashMap<>();
    if (drivers.isEmpty()) {
      return days;
    }
    for (DriverLeaveRequest leave :
        lines.leaves(
            drivers,
            LeaveStatus.APPROVED,
            LeaveType.UNPAID,
            period.atDay(1),
            period.atEndOfMonth())) {
      days.merge(
          leave.getDriverId(),
          PayrollMath.daysInPeriod(period, leave.getStartDate(), leave.getEndDate()),
          Integer::sum);
    }
    return days;
  }

  /** Sürücü başına mahsup edilmemiş avans. */
  private Map<UUID, BigDecimal> openAdvances(List<UUID> drivers) {
    Map<UUID, BigDecimal> open = new HashMap<>();
    if (drivers.isEmpty()) {
      return open;
    }
    List<DriverAdvanceRequest> advances = lines.advances(drivers, AdvanceStatus.PAID);
    Map<UUID, BigDecimal> used =
        advanceOffsets.used(advances.stream().map(DriverAdvanceRequest::getId).toList());
    for (DriverAdvanceRequest a : advances) {
      BigDecimal rest = a.getAmount().subtract(used.getOrDefault(a.getId(), BigDecimal.ZERO));
      if (rest.signum() > 0) {
        open.merge(a.getDriverId(), rest, BigDecimal::add);
      }
    }
    return open;
  }

  /** Önceki aylardan devreden açık borç: devreden kesinti − borç mahsubu. */
  private Map<UUID, BigDecimal> openDebts(List<UUID> personnelIds) {
    Map<UUID, BigDecimal> debts = new HashMap<>();
    for (KindTotal row :
        lines.kindTotals(
            personnelIds,
            SalaryPaymentStatus.POSTED,
            List.of(LineKind.DEDUCTION_CARRY, LineKind.DEBT_OFFSET))) {
      BigDecimal signed =
          row.getKind() == LineKind.DEDUCTION_CARRY ? row.getTotal() : row.getTotal().negate();
      debts.merge(row.getPersonnelId(), signed, BigDecimal::add);
    }
    debts.replaceAll((k, v) -> v.max(BigDecimal.ZERO));
    return debts;
  }

  private SalaryAccrual activeAccrual(UUID id) {
    return accruals
        .findById(id)
        .filter(a -> a.getStatus() == AccrualStatus.ACTIVE)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND,
                    "SALARY_ACCRUAL_NOT_FOUND",
                    "Maaş tahakkuku bulunamadı."));
  }

  private Personnel locked(UUID personnelId) {
    Personnel card =
        definitions
            .lockPersonnel(personnelId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "PERSONNEL_NOT_FOUND", "Personel bulunamadı."));
    scope.requireVisible(card.getBranchId());
    return card;
  }

  private PaymentResponse toResponse(SalaryPayment payment) {
    return toResponse(payment, lines.findByPaymentIdIn(List.of(payment.getId())));
  }

  private PaymentResponse toResponse(SalaryPayment payment, List<SalaryPaymentLine> rows) {
    Map<LineKind, BigDecimal> totals = new EnumMap<>(LineKind.class);
    int days = 0;
    for (SalaryPaymentLine row : rows) {
      totals.merge(row.getKind(), row.getAmount(), BigDecimal::add);
      if (row.getLeaveDays() != null) {
        days = row.getLeaveDays();
      }
    }
    BigDecimal accrued =
        accruals.findById(payment.getAccrualId()).map(SalaryAccrual::getAmount).orElse(null);
    return new PaymentResponse(
        payment.getId(),
        payment.getAccrualId(),
        payment.getPersonnelId(),
        payment.getPeriod(),
        payment.getPart(),
        accrued,
        days,
        totals.getOrDefault(LineKind.LEAVE_DEDUCTION, BigDecimal.ZERO),
        totals.getOrDefault(LineKind.DEDUCTION_CARRY, BigDecimal.ZERO),
        totals.getOrDefault(LineKind.ADVANCE_OFFSET, BigDecimal.ZERO),
        totals.getOrDefault(LineKind.DEBT_OFFSET, BigDecimal.ZERO),
        totals.getOrDefault(LineKind.BONUS, BigDecimal.ZERO),
        payment.getAmount(),
        payment.getCurrency(),
        payment.getFundAccountId(),
        payment.getSettlementId(),
        payment.getPaymentDate(),
        payment.getStatus());
  }

  private static AccrualResponse toResponse(SalaryAccrual line) {
    return new AccrualResponse(
        line.getId(),
        line.getPersonnelId(),
        line.getPeriod(),
        line.getPart(),
        line.getAmount(),
        line.getCurrency(),
        line.getStatus());
  }

  static PartStatus partStatus(SalaryAccrual accrual, boolean paid) {
    if (accrual == null) {
      return PartStatus.NOT_ACCRUED;
    }
    return paid ? PartStatus.PAID : PartStatus.OPEN;
  }

  static PayrollStatus status(PartStatus official, PartStatus cash) {
    if (official == PartStatus.NOT_ACCRUED && cash == PartStatus.NOT_ACCRUED) {
      return PayrollStatus.NOT_ACCRUED;
    }
    boolean officialDone = official != PartStatus.OPEN;
    boolean cashDone = cash != PartStatus.OPEN;
    if (officialDone && cashDone) {
      return PayrollStatus.PAID;
    }
    if (officialDone) {
      return PayrollStatus.OFFICIAL_PAID;
    }
    return cashDone ? PayrollStatus.CASH_PAID : PayrollStatus.ACCRUED;
  }

  private static BigDecimal amountOf(SalaryDefinition definition, SalaryPart part) {
    return part == SalaryPart.OFFICIAL ? definition.getOfficialNet() : definition.getCashNet();
  }

  private static BigDecimal amount(SalaryAccrual accrual) {
    return accrual == null ? BigDecimal.ZERO : accrual.getAmount();
  }

  private static String label(SalaryPart part) {
    return part == SalaryPart.OFFICIAL ? "resmi" : "elden";
  }

  /** "Maaş tahakkuku (Ana ödeme, resmi) 2026-10 · Ad Soyad". */
  private static String describe(String prefix, SalaryPart part, YearMonth period, Personnel card) {
    return prefix
        + " ("
        + part.label()
        + ", "
        + label(part)
        + ") "
        + period
        + " · "
        + card.getFullName();
  }

  private static List<UUID> nonEmpty(List<UUID> ids) {
    return ids == null || ids.isEmpty() ? List.of(BranchFilter.NONE) : ids;
  }

  private static BusinessException alreadyPaid() {
    return new BusinessException(
        HttpStatus.CONFLICT, "SALARY_PART_ALREADY_PAID", "Bu maaş parçası bu dönem için ödendi.");
  }

  private static String plain(BigDecimal value) {
    return value.stripTrailingZeros().toPlainString();
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
