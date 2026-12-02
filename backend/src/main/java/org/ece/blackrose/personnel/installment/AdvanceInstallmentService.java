package org.ece.blackrose.personnel.installment;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.fleet.domain.DriverAdvanceRequest;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceStatus;
import org.ece.blackrose.fleet.repository.DriverAdvanceRepositories.DriverAdvanceRequestRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.personnel.deduction.StandingDeductionService;
import org.ece.blackrose.personnel.domain.Personnel;
import org.ece.blackrose.personnel.installment.InstallmentDtos.AdvanceOffsetHint;
import org.ece.blackrose.personnel.installment.InstallmentDtos.InstallmentCloseRequest;
import org.ece.blackrose.personnel.installment.InstallmentDtos.InstallmentPlanRequest;
import org.ece.blackrose.personnel.installment.InstallmentDtos.InstallmentPlanResponse;
import org.ece.blackrose.personnel.installment.InstallmentDtos.InstallmentResponse;
import org.ece.blackrose.personnel.installment.InstallmentDtos.PayrollOffsetHintsResponse;
import org.ece.blackrose.personnel.installment.InstallmentMath.InstallmentRow;
import org.ece.blackrose.personnel.installment.InstallmentMath.State;
import org.ece.blackrose.personnel.repository.PersonnelRepository;
import org.ece.blackrose.personnel.service.AdvanceOffsets;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Taksitli avans (K9, 9.19). Avans ödendiğinde tek seferde sürücü carisine borç yazılmıştır ({@code
 * DriverAdvanceService}); plan yalnız mahsup sırasını ve dönemini belirler, defter satırı yazmaz.
 * Mahsuplar {@link AdvanceOffsets} toplamından okunur ve taksitleri sırasıyla kapatır. Plan
 * değişikliği ve erken kapama yalnız kalan tutarı yeniden dağıtır; mahsup edilmiş kısım tek
 * "settled" satırda korunur. Maaş ödeme ekranının mahsup önerisi buradan gelir: planlı avansta
 * yalnız vadesi gelen tutar önerilir; sürekli kesinti bilgisi hatırlatma olarak eklenir.
 */
@Service
public class AdvanceInstallmentService {

  private final AdvanceInstallmentRepository installments;
  private final DriverAdvanceRequestRepository advances;
  private final AdvanceOffsets offsets;
  private final PersonnelRepository personnel;
  private final StandingDeductionService standing;
  private final BranchScopeService scope;
  private final TenantClock clock;

  @SuppressWarnings("java:S107")
  public AdvanceInstallmentService(
      AdvanceInstallmentRepository installments,
      DriverAdvanceRequestRepository advances,
      AdvanceOffsets offsets,
      PersonnelRepository personnel,
      StandingDeductionService standing,
      BranchScopeService scope,
      TenantClock clock) {
    this.installments = installments;
    this.advances = advances;
    this.offsets = offsets;
    this.personnel = personnel;
    this.standing = standing;
    this.scope = scope;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public InstallmentPlanResponse get(UUID advanceId) {
    DriverAdvanceRequest advance =
        advances.findById(advanceId).filter(a -> !a.isDeleted()).orElseThrow(this::notFound);
    scope.requireVisible(advance.getBranchId());
    return response(advance, used(advanceId), rows(advanceId));
  }

  /** Kalan tutarın planı (ilk plan ya da değişiklik). */
  @Transactional
  public InstallmentPlanResponse save(UUID advanceId, InstallmentPlanRequest request) {
    DriverAdvanceRequest advance = locked(advanceId);
    BigDecimal used = used(advanceId);
    BigDecimal remaining = remaining(advance, used);
    YearMonth start = InstallmentMath.period(request.startPeriod());
    List<BigDecimal> parts = InstallmentMath.amounts(remaining, request.count(), request.amounts());
    return replace(advance, used, start, parts);
  }

  /** Erken kapama: kalan tutarın tamamı verilen dönemde (boşsa bu ay) vadeli tek taksit. */
  @Transactional
  public InstallmentPlanResponse closeEarly(UUID advanceId, InstallmentCloseRequest request) {
    DriverAdvanceRequest advance = locked(advanceId);
    if (rows(advanceId).isEmpty()) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "INSTALLMENT_PLAN_NONE",
          "Bu avansın taksit planı yok; erken kapama yalnız planlı avansta yapılır.");
    }
    BigDecimal used = used(advanceId);
    BigDecimal remaining = remaining(advance, used);
    YearMonth period =
        request == null || request.period() == null
            ? YearMonth.from(clock.today())
            : InstallmentMath.period(request.period());
    return replace(advance, used, period, List.of(remaining));
  }

  /** Maaş ödemesi (Ek ödeme) mahsup önerisi ve sürekli kesinti bilgisi; dönem "YYYY-MM". */
  @Transactional(readOnly = true)
  public PayrollOffsetHintsResponse hints(UUID personnelId, String periodText) {
    YearMonth period = InstallmentMath.period(periodText);
    Personnel card =
        personnel
            .findById(personnelId)
            .filter(p -> !p.isDeleted())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "PERSONNEL_NOT_FOUND", "Personel bulunamadı."));
    scope.requireVisible(card.getBranchId());
    List<AdvanceOffsetHint> hints = new ArrayList<>();
    if (card.getDriverId() != null) {
      List<DriverAdvanceRequest> paid =
          advances.findByDriverIdAndDeletedFalseOrderByCreatedAtDesc(card.getDriverId()).stream()
              .filter(a -> a.getStatus() == AdvanceStatus.PAID)
              .sorted(
                  Comparator.comparing(
                      DriverAdvanceRequest::getPaidAt,
                      Comparator.nullsLast(Comparator.<Instant>naturalOrder())))
              .toList();
      List<UUID> ids = paid.stream().map(DriverAdvanceRequest::getId).toList();
      Map<UUID, BigDecimal> used = offsets.used(ids);
      Map<UUID, List<InstallmentRow>> plans = new HashMap<>();
      if (!ids.isEmpty()) {
        for (AdvanceInstallment i :
            installments.findByAdvanceRequestIdInAndDeletedFalseOrderBySeqNo(ids)) {
          plans
              .computeIfAbsent(i.getAdvanceRequestId(), k -> new ArrayList<>())
              .add(new InstallmentRow(i.getPeriod(), i.getAmount()));
        }
      }
      for (DriverAdvanceRequest a : paid) {
        BigDecimal spent = used.getOrDefault(a.getId(), BigDecimal.ZERO);
        BigDecimal open = a.getAmount().subtract(spent);
        if (open.signum() <= 0) {
          continue;
        }
        List<InstallmentRow> plan = plans.get(a.getId());
        BigDecimal suggested = null;
        String next = null;
        if (plan != null) {
          suggested = InstallmentMath.due(plan, period, spent).min(open);
          List<State> states = InstallmentMath.states(plan, spent);
          for (int i = 0; i < plan.size(); i++) {
            if (states.get(i) != State.PAID) {
              next = plan.get(i).period().toString();
              break;
            }
          }
        }
        hints.add(
            new AdvanceOffsetHint(
                a.getId(),
                a.getRequestNo(),
                a.getCurrency(),
                FinancialMask.value(a.getAmount()),
                FinancialMask.value(open),
                plan != null,
                FinancialMask.value(suggested),
                next));
      }
      // Planlı avanslar önce (en erken açık taksit sırasıyla), plansızlar ödeme sırasıyla.
      List<AdvanceOffsetHint> ordered = new ArrayList<>(hints);
      ordered.sort(
          Comparator.comparing((AdvanceOffsetHint h) -> !h.planned())
              .thenComparing(
                  AdvanceOffsetHint::nextPeriod, Comparator.nullsLast(Comparator.naturalOrder())));
      hints = ordered;
    }
    String key = period.toString();
    return new PayrollOffsetHintsResponse(
        key,
        hints,
        standing.forCard(card.getId()).stream()
            .filter(s -> s.appliesTo(key))
            .map(StandingDeductionService::toResponse)
            .toList());
  }

  // --- iç

  private InstallmentPlanResponse replace(
      DriverAdvanceRequest advance, BigDecimal used, YearMonth start, List<BigDecimal> parts) {
    List<AdvanceInstallment> old =
        installments.findByAdvanceRequestIdAndDeletedFalseOrderBySeqNo(advance.getId());
    YearMonth settledPeriod = start;
    for (AdvanceInstallment row : old) {
      if (row.getPeriod().isBefore(settledPeriod)) {
        settledPeriod = row.getPeriod();
      }
      row.markDeleted();
    }
    // Eski satırlar önce silinmiş işaretlenir: tekil sıra dizini yalnız etkin satırlara uygulanır.
    installments.saveAllAndFlush(old);
    List<AdvanceInstallment> rows = new ArrayList<>();
    int seq = 1;
    if (used.signum() > 0) {
      rows.add(new AdvanceInstallment(advance.getId(), seq++, settledPeriod, used, true));
    }
    for (int i = 0; i < parts.size(); i++) {
      rows.add(
          new AdvanceInstallment(advance.getId(), seq++, start.plusMonths(i), parts.get(i), false));
    }
    installments.saveAllAndFlush(rows);
    return response(advance, used, rows);
  }

  private DriverAdvanceRequest locked(UUID advanceId) {
    if (!FinancialMask.visible()) {
      throw new BusinessException(
          HttpStatus.FORBIDDEN,
          "FINANCIAL_VIEW_REQUIRED",
          "Taksit planı için mali alanları görme izni gerekir.");
    }
    DriverAdvanceRequest advance = advances.findForUpdate(advanceId).orElseThrow(this::notFound);
    scope.requireVisible(advance.getBranchId());
    if (advance.getStatus() == AdvanceStatus.REJECTED
        || advance.getStatus() == AdvanceStatus.CANCELLED) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "INSTALLMENT_ADVANCE_CLOSED",
          "Reddedilmiş ya da iptal edilmiş avansa taksit planı yapılamaz.");
    }
    return advance;
  }

  private static BigDecimal remaining(DriverAdvanceRequest advance, BigDecimal used) {
    BigDecimal remaining = advance.getAmount().subtract(used);
    if (remaining.signum() <= 0) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "INSTALLMENT_NOTHING_OPEN",
          "Avansın tamamı mahsup edilmiş; planlanacak tutar yok.");
    }
    return remaining;
  }

  private BigDecimal used(UUID advanceId) {
    return offsets.used(List.of(advanceId)).getOrDefault(advanceId, BigDecimal.ZERO);
  }

  private List<AdvanceInstallment> rows(UUID advanceId) {
    return installments.findByAdvanceRequestIdAndDeletedFalseOrderBySeqNo(advanceId);
  }

  private static InstallmentPlanResponse response(
      DriverAdvanceRequest advance, BigDecimal used, List<AdvanceInstallment> rows) {
    List<InstallmentRow> plan =
        rows.stream().map(r -> new InstallmentRow(r.getPeriod(), r.getAmount())).toList();
    List<BigDecimal> covered = InstallmentMath.covered(plan, used);
    List<State> states = InstallmentMath.states(plan, used);
    List<InstallmentResponse> items = new ArrayList<>();
    for (int i = 0; i < rows.size(); i++) {
      AdvanceInstallment row = rows.get(i);
      items.add(
          new InstallmentResponse(
              row.getSeqNo(),
              row.getPeriod().toString(),
              FinancialMask.value(row.getAmount()),
              FinancialMask.value(covered.get(i)),
              states.get(i),
              row.isSettled()));
    }
    return new InstallmentPlanResponse(
        advance.getId(),
        advance.getRequestNo(),
        FinancialMask.value(advance.getAmount()),
        advance.getCurrency(),
        FinancialMask.value(used),
        FinancialMask.value(advance.getAmount().subtract(used).max(BigDecimal.ZERO)),
        items);
  }

  private BusinessException notFound() {
    return new BusinessException(
        HttpStatus.NOT_FOUND, "ADVANCE_REQUEST_NOT_FOUND", "Avans talebi bulunamadı.");
  }
}
