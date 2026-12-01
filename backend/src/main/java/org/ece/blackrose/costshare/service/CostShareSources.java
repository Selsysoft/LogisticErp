package org.ece.blackrose.costshare.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.costshare.domain.CostShareTypes.SourceType;
import org.ece.blackrose.driverapp.domain.DriverExpense;
import org.ece.blackrose.driverapp.repository.DriverAppRepositories.DriverExpenseRepository;
import org.ece.blackrose.finance.domain.Expense;
import org.ece.blackrose.finance.domain.FinanceTypes.ExpenseStatus;
import org.ece.blackrose.finance.repository.ExpenseRepositories.ExpenseRepository;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.fleet.domain.VehicleExpense;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleExpenseRepository;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentTypes.TripCostStatus;
import org.ece.blackrose.shipment.domain.TripCost;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.TripCostRepository;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Paylaştırılan masrafın kanonik kaynağı (P4b-B4). Sefere bağlanan araç masrafının payları masrafın
 * kendisindedir (sefer gideri kaynaktan devralır); onaylanıp sefer giderine dönüşen sürücü
 * masrafının payları sefer giderindedir. Sefere bağlılık ({@code tripCostId}) yalnız sefer gideri
 * üzerinden kurulur: navlun faturasına kalem olabilen budur.
 */
@Component
public class CostShareSources {

  /** Çözülmüş kaynak; {@code gross} = tutar KDV dahil ödenen tutardır (araç masrafı). */
  public record Source(
      SourceType type,
      UUID id,
      UUID companyId,
      UUID branchId,
      Money money,
      BigDecimal tlAmount,
      LocalDate date,
      UUID tripCostId,
      UUID shipmentId,
      String label,
      boolean gross) {}

  private final TripCostRepository costs;
  private final ShipmentRepository shipments;
  private final VehicleExpenseRepository vehicleExpenses;
  private final DriverExpenseRepository driverExpenses;
  private final ExpenseRepository expenses;
  private final CompanyResolver companies;
  private final ExchangeRateService rates;
  private final TenantClock clock;

  public CostShareSources(
      TripCostRepository costs,
      ShipmentRepository shipments,
      VehicleExpenseRepository vehicleExpenses,
      DriverExpenseRepository driverExpenses,
      ExpenseRepository expenses,
      CompanyResolver companies,
      ExchangeRateService rates,
      TenantClock clock) {
    this.clock = clock;
    this.costs = costs;
    this.shipments = shipments;
    this.vehicleExpenses = vehicleExpenses;
    this.driverExpenses = driverExpenses;
    this.expenses = expenses;
    this.companies = companies;
    this.rates = rates;
  }

  /**
   * Kanonik kaynak; yoksa 404 {@code SOURCE_NOT_FOUND}, geçersizse 409 {@code SOURCE_NOT_ACTIVE}.
   */
  public Source resolve(SourceType type, UUID id) {
    return switch (type) {
      case TRIP_COST -> tripCost(id);
      case VEHICLE_EXPENSE -> vehicleExpense(id);
      case DRIVER_EXPENSE -> driverExpense(id);
      case EXPENSE -> expense(id);
    };
  }

  private Source tripCost(UUID id) {
    TripCost cost = costs.findById(id).orElseThrow(CostShareSources::notFound);
    if (cost.getVehicleExpenseId() != null) {
      return vehicleExpense(cost.getVehicleExpenseId());
    }
    if (cost.getStatus() == TripCostStatus.REVERSED) {
      throw notActive();
    }
    Shipment shipment = shipments.findById(cost.getShipmentId()).orElseThrow();
    return new Source(
        SourceType.TRIP_COST,
        cost.getId(),
        companies.companyOf(shipment.getBranchId()),
        shipment.getBranchId(),
        cost.getMoney(),
        cost.getTlAmount(),
        cost.getCostDate() != null ? cost.getCostDate() : clock.today(),
        cost.getId(),
        shipment.getId(),
        shipment.getNumber() + " " + cost.getKind(),
        false);
  }

  private Source vehicleExpense(UUID id) {
    VehicleExpense expense = vehicleExpenses.findById(id).orElseThrow(CostShareSources::notFound);
    TripCost linked = costs.findByVehicleExpenseId(id).orElse(null);
    return new Source(
        SourceType.VEHICLE_EXPENSE,
        expense.getId(),
        expense.getCompanyId(),
        expense.getBranchId(),
        expense.getMoney(),
        expense.getTlAmount(),
        expense.getExpenseDate(),
        linked == null ? null : linked.getId(),
        linked == null ? null : linked.getShipmentId(),
        "Araç masrafı " + expense.getKind(),
        true);
  }

  private Source driverExpense(UUID id) {
    DriverExpense expense = driverExpenses.findById(id).orElseThrow(CostShareSources::notFound);
    if (expense.getTripCostId() != null) {
      return tripCost(expense.getTripCostId());
    }
    if (expense.getStatus() != DriverExpense.Status.APPROVED) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "SOURCE_NOT_APPROVED",
          "Sürücü masrafı onaylanmadan paylaştırılamaz.");
    }
    Money money = new Money(expense.getAmount(), expense.getCurrency());
    return new Source(
        SourceType.DRIVER_EXPENSE,
        expense.getId(),
        expense.getCompanyId(),
        expense.getBranchId(),
        money,
        rates.convert(money, expense.getExpenseDate(), null).tlAmount(),
        expense.getExpenseDate(),
        null,
        null,
        "Sürücü masrafı " + expense.getKind(),
        true);
  }

  private Source expense(UUID id) {
    Expense expense = expenses.findById(id).orElseThrow(CostShareSources::notFound);
    if (expense.getStatus() != ExpenseStatus.POSTED) {
      throw notActive();
    }
    return new Source(
        SourceType.EXPENSE,
        expense.getId(),
        expense.getCompanyId(),
        expense.getBranchId(),
        new Money(expense.getTotalAmount(), expense.getCurrency()),
        expense.getTlAmount(),
        expense.getInvoiceDate(),
        null,
        // Paket 16b (HATA 1): sefer bağlamlı masrafın müşteri payı sefer gelirine girer; sefer
        // gideri bağı yoktur, müşteri payı yansıtma faturasıyla kesilir.
        expense.getShipmentId(),
        "Masraf " + (expense.getInvoiceNumber() == null ? "" : expense.getInvoiceNumber()),
        true);
  }

  private static BusinessException notFound() {
    return new BusinessException(
        HttpStatus.NOT_FOUND, "SOURCE_NOT_FOUND", "Paylaştırılacak masraf bulunamadı.");
  }

  private static BusinessException notActive() {
    return new BusinessException(
        HttpStatus.CONFLICT, "SOURCE_NOT_ACTIVE", "Ters çevrilmiş masraf paylaştırılamaz.");
  }
}
