package org.ece.blackrose.personnel.deduction;

import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.personnel.deduction.DeductionDtos.StandingDeductionRequest;
import org.ece.blackrose.personnel.deduction.DeductionDtos.StandingDeductionResponse;
import org.ece.blackrose.personnel.deduction.DeductionRepositories.StandingDeductionRepository;
import org.ece.blackrose.personnel.domain.Personnel;
import org.ece.blackrose.personnel.repository.PersonnelRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sürekli kesinti bilgisi (K9, 9.9): icra, nafaka, BES gibi kesintilerin personel kartında
 * hatırlatma kaydı. Hesaba ve deftere girmez; maaş ödeme ekranında bilgi olarak gösterilir.
 * Silinmez, pasife alınır. Aylık tutar mali alandır ({@code FINANCIAL_VIEW}).
 */
@Service
public class StandingDeductionService {

  private final StandingDeductionRepository standing;
  private final PersonnelRepository personnel;
  private final BranchScopeService scope;

  public StandingDeductionService(
      StandingDeductionRepository standing,
      PersonnelRepository personnel,
      BranchScopeService scope) {
    this.standing = standing;
    this.personnel = personnel;
    this.scope = scope;
  }

  @Transactional(readOnly = true)
  public List<StandingDeductionResponse> list(UUID personnelId) {
    visibleCard(personnelId);
    return forCard(personnelId).stream().map(StandingDeductionService::toResponse).toList();
  }

  /** Kartın tüm kayıtları (kapsam denetimi çağıranda). */
  @Transactional(readOnly = true)
  public List<StandingDeduction> forCard(UUID personnelId) {
    return standing.findByPersonnelIdAndDeletedFalseOrderByCreatedAtAsc(personnelId);
  }

  @Transactional
  public StandingDeductionResponse create(UUID personnelId, StandingDeductionRequest request) {
    visibleCard(personnelId);
    StandingDeduction row = new StandingDeduction(personnelId);
    apply(row, request);
    return toResponse(standing.saveAndFlush(row));
  }

  @Transactional
  public StandingDeductionResponse update(UUID id, StandingDeductionRequest request) {
    StandingDeduction row =
        standing
            .findById(id)
            .filter(r -> !r.isDeleted())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "STANDING_DEDUCTION_NOT_FOUND",
                        "Sürekli kesinti kaydı bulunamadı."));
    visibleCard(row.getPersonnelId());
    apply(row, request);
    return toResponse(standing.saveAndFlush(row));
  }

  // --- iç

  private void apply(StandingDeduction row, StandingDeductionRequest request) {
    boolean money = request.monthlyAmount() != null;
    if (money && !FinancialMask.visible()) {
      throw new BusinessException(
          HttpStatus.FORBIDDEN,
          "FINANCIAL_VIEW_REQUIRED",
          "Aylık tutar girmek için mali alanları görme izni gerekir.");
    }
    if (money != (request.currency() != null)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "STANDING_DEDUCTION_CURRENCY_REQUIRED",
          "Aylık tutar ve para birimi birlikte girilir.");
    }
    if (request.startPeriod() != null
        && request.endPeriod() != null
        && request.startPeriod().compareTo(request.endPeriod()) > 0) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "PERIOD_RANGE_INVALID",
          "Başlangıç dönemi bitiş döneminden sonra olamaz.");
    }
    // Mali izni olmayan güncellemede kayıtlı tutar korunur.
    boolean keepMoney = !money && !FinancialMask.visible() && row.getMonthlyAmount() != null;
    row.update(
        request.kind(),
        keepMoney ? row.getMonthlyAmount() : request.monthlyAmount(),
        keepMoney ? row.getCurrency() : request.currency(),
        blankToNull(request.fileNo()),
        blankToNull(request.description()),
        request.startPeriod(),
        request.endPeriod(),
        request.active() == null || request.active());
  }

  Personnel visibleCard(UUID personnelId) {
    Personnel card =
        personnel
            .findById(personnelId)
            .filter(p -> !p.isDeleted())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "PERSONNEL_NOT_FOUND", "Personel bulunamadı."));
    scope.requireVisible(card.getBranchId());
    return card;
  }

  public static StandingDeductionResponse toResponse(StandingDeduction r) {
    return new StandingDeductionResponse(
        r.getId(),
        r.getPersonnelId(),
        r.getKind(),
        FinancialMask.value(r.getMonthlyAmount()),
        r.getCurrency(),
        r.getFileNo(),
        r.getDescription(),
        r.getStartPeriod(),
        r.getEndPeriod(),
        r.isActive(),
        r.getUpdatedBy(),
        r.getUpdatedAt());
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
