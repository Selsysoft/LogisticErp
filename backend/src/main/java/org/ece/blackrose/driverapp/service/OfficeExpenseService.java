package org.ece.blackrose.driverapp.service;

import java.util.List;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.costshare.domain.CostShareTypes.SourceType;
import org.ece.blackrose.costshare.service.CostShareService;
import org.ece.blackrose.costshare.web.CostShareDtos.SaveCostSharesRequest;
import org.ece.blackrose.costshare.web.CostShareDtos.ShareLine;
import org.ece.blackrose.driverapp.web.DriverAppDtos.CreateDriverExpenseRequest;
import org.ece.blackrose.driverapp.web.DriverAppDtos.ReviewExpenseResponse;
import org.ece.blackrose.finance.service.SecondApprovalGuard;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Operasyondan hızlı sürücü masrafı (2026-12-03): kayıt, isteğe bağlı onay ve paylaştırma tek
 * işlemdedir; herhangi bir adım hata verirse (ör. ikinci onay düzeyi açık → 409 {@code
 * APPROVAL_INBOX_REQUIRED}, paylar toplamı tutmuyor → 422) masraf da kaydedilmez. Paylar onaylı
 * kaynağa yazılır: sefere bağlı masrafta sefer gideri ({@code TRIP_COST}), sefersizde masrafın
 * kendisi ({@code DRIVER_EXPENSE}). Pay tarihi masraf tarihidir.
 */
@Service
public class OfficeExpenseService {

  private final DriverExpenseReviewService review;
  private final SecondApprovalGuard secondApproval;
  private final CostShareService shares;

  public OfficeExpenseService(
      DriverExpenseReviewService review,
      SecondApprovalGuard secondApproval,
      CostShareService shares) {
    this.review = review;
    this.secondApproval = secondApproval;
    this.shares = shares;
  }

  @Transactional
  public ReviewExpenseResponse create(CreateDriverExpenseRequest request) {
    boolean approve = Boolean.TRUE.equals(request.approve());
    List<ShareLine> lines = request.shares() == null ? List.of() : request.shares();
    if (!approve && !lines.isEmpty()) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "SHARES_REQUIRE_APPROVAL",
          "Paylaştırma için masraf kayıtla birlikte onaylanmalıdır.");
    }
    ReviewExpenseResponse created = review.create(request);
    if (!approve) {
      return created;
    }
    secondApproval.requireInboxForExpense(created.id());
    ReviewExpenseResponse approved = review.approve(created.id(), false);
    if (!lines.isEmpty()) {
      boolean onTrip = approved.tripCostId() != null;
      shares.save(
          new SaveCostSharesRequest(
              onTrip ? SourceType.TRIP_COST : SourceType.DRIVER_EXPENSE,
              onTrip ? approved.tripCostId() : approved.id(),
              request.date(),
              lines));
    }
    return approved;
  }
}
