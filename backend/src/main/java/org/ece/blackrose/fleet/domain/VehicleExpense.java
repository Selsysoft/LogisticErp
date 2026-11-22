package org.ece.blackrose.fleet.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.common.money.RebillOwner;
import org.ece.blackrose.finance.domain.RateOrigin;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpensePayer;
import org.ece.blackrose.fleet.web.FleetDtos.SaveVehicleExpenseRequest;
import org.hibernate.annotations.SQLRestriction;

/** Bakım, onarım, lastik veya yakıt kaydı; finans kaydıyla birlikte oluşur. */
@Entity
@Table(name = "vehicle_expense")
@SQLRestriction("deleted = false")
public class VehicleExpense extends AuditableEntity {

  private static final BigDecimal HUNDRED = new BigDecimal("100");

  @Id private UUID id;
  private UUID vehicleId;

  @Enumerated(EnumType.STRING)
  private ExpenseKind kind;

  private LocalDate expenseDate;
  private BigDecimal odometerKm;
  private String description;
  private BigDecimal amount;
  private String currency;
  private BigDecimal tlAmount;
  private UUID branchId;
  private UUID companyId;
  private UUID supplierAccountId;
  private UUID fundAccountId;
  private UUID settlementId;
  private BigDecimal liters;
  private String station;
  private String tirePosition;
  private LocalDate nextDueDate;
  private BigDecimal nextDueKm;

  @Enumerated(EnumType.STRING)
  private RebillOwner rebill = RebillOwner.OURS;

  private UUID rebillAccountId;

  @Enumerated(EnumType.STRING)
  private ExpensePayer paidBy;

  private UUID driverId;
  private String receiptNo;
  private BigDecimal vatRate;
  private BigDecimal netAmount;
  private BigDecimal exchangeRate;

  /** Giriş anındaki kurun kaynağı (P5-B2); TL giderinde ve eski kayıtlarda boş. */
  @Enumerated(EnumType.STRING)
  private RateOrigin rateSource;

  /** Oluşturma isteğinde sefere bağlandıysa sefer gideri; saklanmaz (bağ trip_cost'tadır). */
  @Transient private UUID tripCostId;

  protected VehicleExpense() {}

  public VehicleExpense(
      UUID vehicleId,
      SaveVehicleExpenseRequest request,
      ExpensePayer paidBy,
      BigDecimal tlAmount,
      UUID companyId) {
    this.id = UUID.randomUUID();
    this.paidBy = paidBy;
    this.driverId = request.driverId();
    this.receiptNo =
        request.receiptNo() == null || request.receiptNo().isBlank()
            ? null
            : request.receiptNo().trim();
    this.vatRate = request.vatRate();
    if (request.vatRate() != null) {
      this.netAmount =
          request
              .money()
              .amount()
              .multiply(HUNDRED)
              .divide(HUNDRED.add(request.vatRate()), 4, RoundingMode.HALF_UP);
    }
    this.vehicleId = vehicleId;
    this.kind = request.kind();
    this.expenseDate = request.date();
    this.odometerKm = request.odometerKm();
    this.description = request.description();
    this.amount = request.money().amount();
    this.currency = request.money().currency();
    this.tlAmount = tlAmount;
    this.branchId = request.branchId();
    this.companyId = companyId;
    this.supplierAccountId = request.supplierAccountId();
    this.fundAccountId = request.fundAccountId();
    this.liters = request.liters();
    this.station = request.station();
    this.tirePosition = request.tirePosition();
    this.nextDueDate = request.nextDueDate();
    this.nextDueKm = request.nextDueKm();
    if (request.rebill() == RebillOwner.CUSTOMER) {
      this.rebill = RebillOwner.CUSTOMER;
      this.rebillAccountId = request.rebillAccountId();
    }
  }

  public RebillOwner getRebill() {
    return rebill;
  }

  public UUID getRebillAccountId() {
    return rebillAccountId;
  }

  /** Masraf paylarının özeti (P4b-B4): geçerli müşteri payı varsa CUSTOMER ve ilk müşterisi. */
  public void assignRebill(RebillOwner owner, UUID accountId) {
    this.rebill = owner;
    this.rebillAccountId = owner == RebillOwner.CUSTOMER ? accountId : null;
  }

  public void linkSettlement(UUID settlementId) {
    this.settlementId = settlementId;
  }

  public Money getMoney() {
    return new Money(amount, currency);
  }

  public UUID getId() {
    return id;
  }

  public UUID getVehicleId() {
    return vehicleId;
  }

  public ExpenseKind getKind() {
    return kind;
  }

  public LocalDate getExpenseDate() {
    return expenseDate;
  }

  public BigDecimal getOdometerKm() {
    return odometerKm;
  }

  public String getDescription() {
    return description;
  }

  /**
   * Giriş anındaki kuru ve kaynağını saklar (P5-B2); günlük kur sonradan değişse kayıt değişmez.
   * Kaynak boşsa (TL) bir şey yapmaz.
   */
  public void fixRate(BigDecimal rate, RateOrigin origin) {
    if (origin == null) {
      return;
    }
    this.exchangeRate = rate;
    this.rateSource = origin;
  }

  public BigDecimal getExchangeRate() {
    return exchangeRate;
  }

  public RateOrigin getRateSource() {
    return rateSource;
  }

  public BigDecimal getTlAmount() {
    return tlAmount;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public UUID getSupplierAccountId() {
    return supplierAccountId;
  }

  public UUID getFundAccountId() {
    return fundAccountId;
  }

  public UUID getSettlementId() {
    return settlementId;
  }

  public BigDecimal getLiters() {
    return liters;
  }

  public String getStation() {
    return station;
  }

  public String getTirePosition() {
    return tirePosition;
  }

  public LocalDate getNextDueDate() {
    return nextDueDate;
  }

  public BigDecimal getNextDueKm() {
    return nextDueKm;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public ExpensePayer getPaidBy() {
    return paidBy;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public String getReceiptNo() {
    return receiptNo;
  }

  public BigDecimal getVatRate() {
    return vatRate;
  }

  public BigDecimal getNetAmount() {
    return netAmount;
  }

  public UUID getTripCostId() {
    return tripCostId;
  }

  public void linkedTo(UUID tripCostId) {
    this.tripCostId = tripCostId;
  }
}
