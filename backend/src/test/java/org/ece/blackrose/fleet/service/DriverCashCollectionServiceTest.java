package org.ece.blackrose.fleet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.domain.AccountTransaction;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.finance.service.LedgerService;
import org.ece.blackrose.finance.service.LedgerService.Posting;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.DriverCashCollection;
import org.ece.blackrose.fleet.domain.DriverCashCollection.Status;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;
import org.ece.blackrose.fleet.incident.IncidentTypes.IncidentType;
import org.ece.blackrose.fleet.repository.DriverCashCollectionRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.service.DriverCashCollectionService.CollectionView;
import org.ece.blackrose.fleet.service.DriverCashCollectionService.CreateCommand;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.tenant.TenantClock;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DriverCashCollectionServiceTest {

  private final DriverCashCollectionRepository collections =
      mock(DriverCashCollectionRepository.class);
  private final DriverRepository drivers = mock(DriverRepository.class);
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final ShipmentRepository shipments = mock(ShipmentRepository.class);
  private final LedgerService ledger = mock(LedgerService.class);
  private final BranchScopeService scope = mock(BranchScopeService.class);
  private final CompanyResolver companies = mock(CompanyResolver.class);
  private final TenantClock clock = mock(TenantClock.class);
  private final DriverCashCollectionService service =
      new DriverCashCollectionService(
          collections, drivers, accounts, shipments, ledger, scope, companies, clock);

  @Test
  void recordPostsCustomerCreditAndDriverDebitInSingleAction() {
    UUID branchId = UUID.randomUUID();
    UUID companyId = UUID.randomUUID();
    UUID driverId = UUID.randomUUID();
    UUID driverAccountId = UUID.randomUUID();
    UUID customerId = UUID.randomUUID();

    Driver driver = mock(Driver.class);
    when(driver.getId()).thenReturn(driverId);
    when(driver.getAccountId()).thenReturn(driverAccountId);
    when(driver.getBranchId()).thenReturn(branchId);
    when(driver.getFullName()).thenReturn("HABİB YAVAŞ");
    when(drivers.findById(driverId)).thenReturn(Optional.of(driver));
    when(drivers.findAllById(any())).thenReturn(List.of(driver));

    Account customer = mock(Account.class);
    when(customer.getId()).thenReturn(customerId);
    when(customer.getType()).thenReturn(AccountType.CUSTOMER);
    when(customer.getName()).thenReturn("ALMARK LOJİSTİK");
    when(accounts.findById(customerId)).thenReturn(Optional.of(customer));
    when(accounts.findAllById(any())).thenReturn(List.of(customer));
    when(companies.companyOf(branchId)).thenReturn(companyId);

    AccountTransaction customerTx = mock(AccountTransaction.class);
    when(customerTx.getExchangeRate()).thenReturn(new BigDecimal("35.00"));
    when(customerTx.getTlAmount()).thenReturn(new BigDecimal("17500.00"));
    when(ledger.post(any())).thenReturn(customerTx);
    when(collections.save(any())).thenAnswer(inv -> inv.getArgument(0));

    LocalDate date = LocalDate.of(2026, 12, 10);
    CollectionView view =
        service.record(
            driverId,
            new CreateCommand(
                customerId,
                null,
                date,
                new Money(new BigDecimal("500.00"), "USD"),
                null,
                "Elden teslim alındı",
                null));

    ArgumentCaptor<Posting> captor = ArgumentCaptor.forClass(Posting.class);
    verify(ledger, org.mockito.Mockito.times(2)).post(captor.capture());
    List<Posting> postings = captor.getAllValues();

    Posting custPosting = postings.get(0);
    assertThat(custPosting.accountId()).isEqualTo(customerId);
    assertThat(custPosting.direction()).isEqualTo(Direction.CREDIT);
    assertThat(custPosting.sourceType()).isEqualTo(DriverCashCollectionService.SOURCE_CUSTOMER);
    assertThat(custPosting.money().amount()).isEqualByComparingTo("500.00");

    Posting drvPosting = postings.get(1);
    assertThat(drvPosting.accountId()).isEqualTo(driverAccountId);
    assertThat(drvPosting.direction()).isEqualTo(Direction.DEBIT);
    assertThat(drvPosting.sourceType()).isEqualTo(DriverCashCollectionService.SOURCE_DRIVER);
    assertThat(drvPosting.sourceId()).isEqualTo(custPosting.sourceId());
    assertThat(drvPosting.manualRate()).isEqualByComparingTo("35.00");

    assertThat(view.id()).isEqualTo(custPosting.sourceId());
    assertThat(view.tlAmount()).isEqualByComparingTo("17500.00");
    assertThat(view.status()).isEqualTo(Status.POSTED);
  }

  @Test
  void recordRejectsNonCustomerAccount() {
    UUID driverId = UUID.randomUUID();
    UUID customerId = UUID.randomUUID();
    Driver driver = mock(Driver.class);
    when(driver.getAccountId()).thenReturn(UUID.randomUUID());
    when(drivers.findById(driverId)).thenReturn(Optional.of(driver));

    Account supplier = mock(Account.class);
    when(supplier.getType()).thenReturn(AccountType.SUPPLIER);
    when(accounts.findById(customerId)).thenReturn(Optional.of(supplier));

    assertThatThrownBy(
            () ->
                service.record(
                    driverId,
                    new CreateCommand(
                        customerId,
                        null,
                        LocalDate.of(2026, 12, 10),
                        new Money(new BigDecimal("100"), "USD"),
                        null,
                        null,
                        null)))
        .isInstanceOf(BusinessException.class)
        .extracting("code")
        .isEqualTo("COLLECTION_CUSTOMER_REQUIRED");
    verifyNoInteractions(ledger);
  }

  @Test
  void reverseCancelsBothLedgerPostings() {
    UUID collectionId = UUID.randomUUID();
    UUID branchId = UUID.randomUUID();
    UUID driverId = UUID.randomUUID();
    UUID customerId = UUID.randomUUID();
    DriverCashCollection row =
        new DriverCashCollection(
            collectionId,
            UUID.randomUUID(),
            branchId,
            customerId,
            driverId,
            null,
            LocalDate.of(2026, 12, 10),
            new Money(new BigDecimal("250"), "USD"),
            new BigDecimal("35.00"),
            new BigDecimal("8750.00"),
            "Not",
            null);
    when(collections.findById(collectionId)).thenReturn(Optional.of(row));
    when(drivers.findAllById(any())).thenReturn(List.of());
    when(accounts.findAllById(any())).thenReturn(List.of());

    LocalDate revDate = LocalDate.of(2026, 12, 11);
    CollectionView view = service.reverse(collectionId, revDate, "Hatalı tutar");

    verify(ledger)
        .reverseSource(
            eq(DriverCashCollectionService.SOURCE_CUSTOMER),
            eq(collectionId),
            eq(revDate),
            eq("Hatalı tutar"));
    verify(ledger)
        .reverseSource(
            eq(DriverCashCollectionService.SOURCE_DRIVER),
            eq(collectionId),
            eq(revDate),
            eq("Hatalı tutar"));
    assertThat(view.status()).isEqualTo(Status.REVERSED);
    assertThat(view.reversedOn()).isEqualTo(revDate);
  }

  @Test
  void fuelFineIncidentTypeMapsToFineExpenseKind() {
    assertThat(IncidentType.FUEL_FINE.label()).isEqualTo("Sınır yakıt cezası");
    assertThat(IncidentType.FUEL_FINE.expenseKind()).isEqualTo(ExpenseKind.FINE);
  }
}
