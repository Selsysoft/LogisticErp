package org.ece.blackrose.fleet.domain;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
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

  /** Yakıtta "depo dolmadı" (P7-B1). */
  private boolean partialFill;

  /** DA-20b P5b: yakıtın alındığı ülke (ISO iki harf); boş = yurt içi. */
  private String country;

  private UUID fuelStationId;

  /** Yakıt ekstresi satırıysa ekstre; cari hareketi ekstrenin tek toplamıdır. */
  private UUID fuelStatementId;

  /** Masrafla birlikte oluşturulan demirbaş ve zimmet kaydı (varsa). */
  private UUID fleetAssetId;

  private UUID fleetAssetAssignmentId;

  /** Engellemeyen uyarılar (depo kapasitesi, geriye giden km); saklanmaz. */
  @Transient private List<String> warnings = new ArrayList<>();

  protected VehicleExpense() {}

  /**
   * Yakıt ekstresi satırı (P7-B1): istasyon carisine borçlu (SUPPLIER) yakıt gideri; cari hareketi
   * ekstre toplamında yazılır, burada yazılmaz.
   */
  @SuppressWarnings("java:S107")
  public static VehicleExpense fuelStatementLine(
      UUID vehicleId,
      UUID branchId,
      UUID companyId,
      FuelLine line,
      BigDecimal tlAmount,
      UUID stationId,
      String stationName,
      UUID accountId,
      UUID statementId) {
    VehicleExpense expense = new VehicleExpense();
    expense.id = UUID.randomUUID();
    expense.vehicleId = vehicleId;
    expense.kind = ExpenseKind.FUEL;
    expense.expenseDate = line.date();
    expense.odometerKm = line.odometerKm();
    expense.description = line.description();
    expense.amount = line.money().amount();
    expense.currency = line.money().currency();
    expense.tlAmount = tlAmount;
    expense.branchId = branchId;
    expense.companyId = companyId;
    expense.supplierAccountId = accountId;
    expense.paidBy = ExpensePayer.SUPPLIER;
    expense.liters = line.liters();
    expense.station = stationName;
    expense.receiptNo = line.receiptNo();
    expense.partialFill = line.partialFill();
    expense.fuelStationId = stationId;
    expense.fuelStatementId = statementId;
    return expense;
  }

  /** Ekstre satırının gidere dönüşen alanları. */
  @Schema(name = "VehicleExpenseFuelLine")
  public record FuelLine(
      LocalDate date,
      BigDecimal odometerKm,
      BigDecimal liters,
      Money money,
      String receiptNo,
      boolean partialFill,
      String description) {}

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
    this.partialFill = Boolean.TRUE.equals(request.partialFill());
    this.country =
        request.country() == null || request.country().isBlank()
            ? null
            : request.country().trim().toUpperCase(java.util.Locale.ROOT);
  }

  /**
   * İstasyon kartını bağlar (P7-B1): veresiyede tedarikçi boşsa istasyon carisi, istasyon adı boşsa
   * kart adı kullanılır.
   */
  public void useStation(
      UUID stationId, UUID accountId, String stationName, String stationCountry) {
    this.fuelStationId = stationId;
    if (country == null) {
      this.country = stationCountry;
    }
    if (accountId != null && paidBy == ExpensePayer.SUPPLIER && supplierAccountId == null) {
      this.supplierAccountId = accountId;
    }
    if (station == null || station.isBlank()) {
      this.station = stationName;
    }
  }

  public void warn(String warning) {
    if (warnings == null) {
      warnings = new ArrayList<>();
    }
    warnings.add(warning);
  }

  public List<String> getWarnings() {
    return warnings == null ? List.of() : List.copyOf(warnings);
  }

  public boolean isPartialFill() {
    return partialFill;
  }

  public String getCountry() {
    return country;
  }

  public UUID getFuelStationId() {
    return fuelStationId;
  }

  public UUID getFuelStatementId() {
    return fuelStatementId;
  }

  public void linkAsset(UUID assetId, UUID assignmentId) {
    this.fleetAssetId = assetId;
    this.fleetAssetAssignmentId = assignmentId;
  }

  public UUID getFleetAssetId() {
    return fleetAssetId;
  }

  public UUID getFleetAssetAssignmentId() {
    return fleetAssetAssignmentId;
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
