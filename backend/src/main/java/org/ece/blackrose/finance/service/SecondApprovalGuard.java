package org.ece.blackrose.finance.service;

import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.driverapp.repository.DriverAppRepositories.DriverExpenseRepository;
import org.ece.blackrose.finance.domain.PaymentPlan;
import org.ece.blackrose.finance.repository.FinanceRepositories.PaymentPlanRepository;
import org.ece.blackrose.fleet.domain.CompanySetting;
import org.ece.blackrose.fleet.repository.DriverAdvanceRepositories.CompanySettingRepository;
import org.ece.blackrose.fleet.repository.DriverAdvanceRepositories.DriverAdvanceRequestRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * İkinci onay düzeyi (P6-B5) açıkken eski tek kişilik onay uçlarını kapatır: sürücü avansı, sürücü
 * masrafı ve elle girilen ödeme talebi yalnız onay kutusunda (iki farklı onaycıyla) onaylanır. Eski
 * uç 409 {@code APPROVAL_INBOX_REQUIRED} alır. Kayıt yoksa ya da kapsam dışıysa sessiz geçer (404
 * ve 403 kaynağın kendi servisinde). Sistemin türettiği plan satırları (fatura, sefer kapanışı)
 * kutuda olmadığından eski uçta kalır.
 */
@Component
public class SecondApprovalGuard {

  private final CompanySettingRepository settings;
  private final DriverAdvanceRequestRepository advances;
  private final DriverExpenseRepository expenses;
  private final PaymentPlanRepository plans;
  private final BranchScopeService scope;

  public SecondApprovalGuard(
      CompanySettingRepository settings,
      DriverAdvanceRequestRepository advances,
      DriverExpenseRepository expenses,
      PaymentPlanRepository plans,
      BranchScopeService scope) {
    this.settings = settings;
    this.advances = advances;
    this.expenses = expenses;
    this.plans = plans;
    this.scope = scope;
  }

  @Transactional(readOnly = true)
  public void requireInboxForAdvance(UUID id) {
    advances.findById(id).ifPresent(r -> require(r.getCompanyId(), r.getBranchId()));
  }

  @Transactional(readOnly = true)
  public void requireInboxForExpense(UUID id) {
    expenses.findById(id).ifPresent(e -> require(e.getCompanyId(), e.getBranchId()));
  }

  @Transactional(readOnly = true)
  public void requireInboxForPlan(UUID id) {
    plans
        .findById(id)
        .filter(PaymentPlan::isManual)
        .ifPresent(p -> require(p.getCompanyId(), p.getBranchId()));
  }

  /** Şirketin ikinci onay düzeyi açık mı. */
  @Transactional(readOnly = true)
  public boolean enabled(UUID companyId) {
    return companyId != null
        && settings.findById(companyId).map(CompanySetting::isSecondApproval).orElse(false);
  }

  public static BusinessException inboxRequired() {
    return new BusinessException(
        HttpStatus.CONFLICT,
        "APPROVAL_INBOX_REQUIRED",
        "İkinci onay düzeyi açık; talep Ödeme Onay ekranında iki farklı yetkiliyle onaylanır.");
  }

  private void require(UUID companyId, UUID branchId) {
    Set<UUID> allowed = scope.allowedOrNull();
    if (branchId != null && allowed != null && !allowed.contains(branchId)) {
      return;
    }
    if (enabled(companyId)) {
      throw inboxRequired();
    }
  }
}
