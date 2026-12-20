package org.ece.blackrose.driverapp.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.driverapp.domain.DriverExpense;
import org.ece.blackrose.driverapp.repository.DriverAppRepositories.DriverExpenseRepository;
import org.ece.blackrose.driverapp.repository.DriverExpenseQuery;
import org.ece.blackrose.finance.repository.FinanceRepositories.FundAccountRepository;
import org.ece.blackrose.finance.service.FundService;
import org.ece.blackrose.finance.service.LedgerService;
import org.ece.blackrose.finance.service.PaymentPlanService;
import org.ece.blackrose.finance.service.SettlementService;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.service.CurrentDriver;
import org.ece.blackrose.fleet.service.ExpenseReceiptGuard;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserAccountRepository;
import org.ece.blackrose.identity.service.UserScopeGuard;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.service.TripFinanceService;
import org.ece.blackrose.tenant.TenantClock;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

/**
 * P4b inceleme: onay hemen cariye yazdığı için masraf satır kilidiyle okunur; eşzamanlı ikinci onay
 * kilidi bekler, sonuçlanmış masrafı görür ve 409 alır (çift cari/plan yazılmaz).
 */
class DriverExpenseReviewServiceTest {

  private final DriverExpenseRepository expenses = mock(DriverExpenseRepository.class);
  private final LedgerService ledger = mock(LedgerService.class);
  private final PaymentPlanService plans = mock(PaymentPlanService.class);
  private final TripFinanceService tripFinance = mock(TripFinanceService.class);

  private final DriverExpenseReviewService service =
      new DriverExpenseReviewService(
          expenses,
          mock(DriverExpenseQuery.class),
          mock(DriverRepository.class),
          mock(VehicleRepository.class),
          mock(UserAccountRepository.class),
          tripFinance,
          mock(ApplicationEventPublisher.class),
          mock(ShipmentRepository.class),
          mock(BranchScopeService.class),
          mock(UserScopeGuard.class),
          mock(CompanyResolver.class),
          mock(ExpenseReceiptGuard.class),
          mock(CurrentDriver.class),
          ledger,
          plans,
          mock(TenantClock.class),
          mock(SettlementService.class),
          mock(FundService.class),
          mock(FundAccountRepository.class),
          mock(DriverExpenseHistory.class));

  @Test
  void approveReadsTheExpenseUnderRowLockAndRefusesAnAlreadyReviewedOne() {
    UUID id = UUID.randomUUID();
    DriverExpense reviewed = mock(DriverExpense.class);
    when(reviewed.getStatus()).thenReturn(DriverExpense.Status.APPROVED);
    when(expenses.findForUpdate(id)).thenReturn(Optional.of(reviewed));

    assertThatThrownBy(() -> service.approve(id, false))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("zaten sonuçlandırıldı");
    verify(expenses, never()).findById(any());
    verify(ledger, never()).post(any());
    verify(plans, never()).create(any(), any());
  }
}
