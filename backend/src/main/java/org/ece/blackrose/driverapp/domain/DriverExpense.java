package org.ece.blackrose.driverapp.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceChannel;
import org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind;

/**
 * Onaylanana kadar finansa hiçbir kayıt düşmeyen masraf taslağı. Onayda sürücü carisine hemen
 * ALACAK yazılır (P4b-B3): sefere bağlıysa sefer gideri ({@code TRIP_COST}/id), değilse {@code
 * DRIVER_EXPENSE}/id kaynağıyla.
 */
@Entity
@Table(name = "driver_expense")
public class DriverExpense extends AuditableEntity {

  public enum Status {
    PENDING,
    APPROVED,
    REJECTED
  }

  @Id private UUID id;
  private UUID driverId;
  private UUID shipmentId;

  @Enumerated(EnumType.STRING)
  private CostKind kind;

  private BigDecimal amount;
  private String currency;
  private LocalDate expenseDate;
  private String description;

  @Enumerated(EnumType.STRING)
  private Status status;

  private String reviewNote;
  private UUID receiptFileId;
  private UUID tripCostId;
  private UUID vehicleId;
  private UUID branchId;
  private UUID companyId;
  private String receiptNo;
  private UUID paymentPlanId;
  private UUID resubmitsId;
  private boolean afterClose;

  @Enumerated(EnumType.STRING)
  private AdvanceChannel channel;

  protected DriverExpense() {}

  /**
   * Taslak masraf. {@code shipmentId} ve {@code vehicleId} isteğe bağlı (P4b-B3); iş yeri seferin,
   * sefersizse sürücünün iş yeridir ve kapsam/mükerrer denetimi buradan yapılır.
   */
  @SuppressWarnings("java:S107")
  public DriverExpense(
      UUID driverId,
      UUID shipmentId,
      UUID vehicleId,
      UUID branchId,
      UUID companyId,
      AdvanceChannel channel,
      CostKind kind,
      BigDecimal amount,
      String currency,
      LocalDate expenseDate,
      String description,
      String receiptNo,
      UUID receiptFileId) {
    this.id = UUID.randomUUID();
    this.driverId = driverId;
    this.shipmentId = shipmentId;
    this.vehicleId = vehicleId;
    this.branchId = branchId;
    this.companyId = companyId;
    this.channel = channel;
    this.kind = kind;
    this.amount = amount;
    this.currency = currency;
    this.expenseDate = expenseDate;
    this.description = description;
    this.receiptNo = receiptNo == null || receiptNo.isBlank() ? null : receiptNo.trim();
    this.receiptFileId = receiptFileId;
    this.status = Status.PENDING;
  }

  public void approve(UUID tripCostId) {
    this.status = Status.APPROVED;
    this.tripCostId = tripCostId;
  }

  /** Reddedilen masrafın yeniden gönderimi (SFR-022): eski kayıt olduğu gibi kalır. */
  public void markResubmitOf(UUID rejectedId) {
    this.resubmitsId = rejectedId;
  }

  /** Ofisin kapattığı sefere girildi (SFR-022): onay mevcut gider akışından geçer. */
  public void markAfterClose() {
    this.afterClose = true;
  }

  public UUID getResubmitsId() {
    return resubmitsId;
  }

  public boolean isAfterClose() {
    return afterClose;
  }

  /** Sefersiz onayın açtığı plan satırı (P6-B5: masraf onay kutusundan ödenince iptal edilir). */
  public void linkPlan(UUID planId) {
    this.paymentPlanId = planId;
  }

  public UUID getPaymentPlanId() {
    return paymentPlanId;
  }

  public void reject(String note) {
    this.status = Status.REJECTED;
    this.reviewNote = note;
  }

  public UUID getId() {
    return id;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public UUID getShipmentId() {
    return shipmentId;
  }

  public CostKind getKind() {
    return kind;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getCurrency() {
    return currency;
  }

  public LocalDate getExpenseDate() {
    return expenseDate;
  }

  public String getDescription() {
    return description;
  }

  public Status getStatus() {
    return status;
  }

  public String getReviewNote() {
    return reviewNote;
  }

  public UUID getReceiptFileId() {
    return receiptFileId;
  }

  public UUID getTripCostId() {
    return tripCostId;
  }

  public UUID getVehicleId() {
    return vehicleId;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public String getReceiptNo() {
    return receiptNo;
  }

  public AdvanceChannel getChannel() {
    return channel;
  }
}
