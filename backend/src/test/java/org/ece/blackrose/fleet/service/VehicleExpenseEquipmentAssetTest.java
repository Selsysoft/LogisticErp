package org.ece.blackrose.fleet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.costshare.service.CostShareService;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.ExpenseItemRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.FundAccountRepository;
import org.ece.blackrose.finance.service.AccountAccess;
import org.ece.blackrose.finance.service.CompanyIdentityRule;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.finance.service.ExchangeRateService.Conversion;
import org.ece.blackrose.finance.service.LedgerService;
import org.ece.blackrose.finance.service.SettlementService;
import org.ece.blackrose.fleet.asset.FleetAssetService;
import org.ece.blackrose.fleet.asset.FleetAssetService.AssetLink;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpensePayer;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleExpense;
import org.ece.blackrose.fleet.fuel.FuelStationService;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleExpenseRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.web.FleetDtos.SaveVehicleExpenseRequest;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.junit.jupiter.api.Test;

class VehicleExpenseEquipmentAssetTest {

  @Test
  void equipmentExpenseCreatesAndAssignsAssetAndReversalClosesIt() {
    VehicleExpenseRepository expenses = mock(VehicleExpenseRepository.class);
    VehicleRepository vehicles = mock(VehicleRepository.class);
    ExpenseItemRepository expenseItems = mock(ExpenseItemRepository.class);
    FundAccountRepository funds = mock(FundAccountRepository.class);
    LedgerService ledger = mock(LedgerService.class);
    SettlementService settlements = mock(SettlementService.class);
    ExchangeRateService rates = mock(ExchangeRateService.class);
    CompanyResolver companies = mock(CompanyResolver.class);
    BranchScopeService scope = mock(BranchScopeService.class);
    AccountRepository accounts = mock(AccountRepository.class);
    DriverRepository drivers = mock(DriverRepository.class);
    ExpenseReceiptGuard receipts = mock(ExpenseReceiptGuard.class);
    VehicleExpenseTripLink tripLink = mock(VehicleExpenseTripLink.class);
    CostShareService costShares = mock(CostShareService.class);
    OdometerService odometer = mock(OdometerService.class);
    FuelStationService fuelStations = mock(FuelStationService.class);
    AccountAccess access = mock(AccountAccess.class);
    CompanyIdentityRule identityRule = mock(CompanyIdentityRule.class);
    FleetAssetService fleetAssets = mock(FleetAssetService.class);

    VehicleExpenseService service =
        new VehicleExpenseService(
            expenses,
            vehicles,
            expenseItems,
            funds,
            ledger,
            settlements,
            rates,
            companies,
            scope,
            accounts,
            List.of(),
            drivers,
            receipts,
            tripLink,
            costShares,
            odometer,
            fuelStations,
            access,
            identityRule,
            fleetAssets);

    UUID vehicleId = UUID.randomUUID();
    UUID branchId = UUID.randomUUID();
    UUID companyId = UUID.randomUUID();
    UUID supplierId = UUID.randomUUID();
    UUID assetId = UUID.randomUUID();
    UUID assignmentId = UUID.randomUUID();
    LocalDate date = LocalDate.of(2026, 12, 15);
    LocalDate endDate = LocalDate.of(2027, 12, 15);

    Vehicle vehicle = mock(Vehicle.class);
    when(vehicle.getBranchId()).thenReturn(branchId);
    when(vehicle.getPlate()).thenReturn("31BAT458");
    when(vehicles.findForUpdate(vehicleId)).thenReturn(Optional.of(vehicle));
    when(companies.companyOf(branchId)).thenReturn(companyId);
    when(access.usableLocked(supplierId)).thenReturn(mock(Account.class));
    when(rates.convert(any(), eq(date), any()))
        .thenReturn(new Conversion(BigDecimal.ONE, date, new BigDecimal("1250.00")));
    when(expenses.save(any(VehicleExpense.class))).thenAnswer(inv -> inv.getArgument(0));
    when(odometer.recordExpense(any(), any(), any(), any())).thenReturn(Optional.empty());
    when(fleetAssets.vehicleAssetHistory(vehicleId, "Yangın söndürücü"))
        .thenReturn(
            List.of(
                new org.ece.blackrose.fleet.asset.AssetDtos.AssignmentResponse(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    "Yangın söndürücü",
                    "Güvenlik ekipmanı",
                    null,
                    1,
                    vehicleId,
                    "31BAT458",
                    UUID.randomUUID(),
                    "HABİB YAVAŞ",
                    LocalDate.of(2026, 11, 10),
                    null,
                    org.ece.blackrose.fleet.asset.AssetTypes.AssignmentStatus.ACTIVE,
                    null,
                    null,
                    null,
                    false,
                    null,
                    companyId,
                    branchId,
                    List.of())));
    when(fleetAssets.createAndAssignForExpense(
            eq(companyId),
            eq(branchId),
            eq(vehicleId),
            eq(null),
            eq(date),
            eq(new Money(new BigDecimal("1250.00"), "TRY")),
            eq("Yangın söndürücü"),
            eq("Güvenlik ekipmanı"),
            eq("YS-2026-01"),
            eq(1),
            eq(endDate),
            any()))
        .thenReturn(new AssetLink(assetId, assignmentId));

    SaveVehicleExpenseRequest req =
        new SaveVehicleExpenseRequest(
            ExpenseKind.EQUIPMENT,
            date,
            null,
            "6 kg KKT",
            new Money(new BigDecimal("1250.00"), "TRY"),
            branchId,
            supplierId,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            ExpensePayer.SUPPLIER,
            null,
            null,
            null,
            "YS-01",
            null,
            false,
            false,
            null,
            null,
            true,
            "Yangın söndürücü",
            "Güvenlik ekipmanı",
            "YS-2026-01",
            1,
            endDate);

    VehicleExpense created = service.create(vehicleId, req);

    assertThat(created.getKind()).isEqualTo(ExpenseKind.EQUIPMENT);
    assertThat(created.getFleetAssetId()).isEqualTo(assetId);
    assertThat(created.getFleetAssetAssignmentId()).isEqualTo(assignmentId);
    assertThat(created.getWarnings())
        .anySatisfy(w -> assertThat(w).contains("Yangın söndürücü").contains("HABİB YAVAŞ"));
    verify(ledger).post(any());

    when(expenses.findById(created.getId())).thenReturn(Optional.of(created));
    service.reverse(created.getId(), date.plusDays(1));

    verify(fleetAssets).closeFromReversedExpense(assignmentId, assetId, date.plusDays(1));
  }
}
