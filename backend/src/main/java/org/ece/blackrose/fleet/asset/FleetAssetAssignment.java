package org.ece.blackrose.fleet.asset;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.fleet.asset.AssetTypes.AssignmentStatus;
import org.hibernate.annotations.SQLRestriction;

/**
 * Zimmet (P7-B7, 8.2–8.3): demirbaşın bir adedi araca/dorseye (sürücü isteğe bağlı) ya da sürücüye
 * verilir. Kapanış iade, kayıp ya da hurdadır; kayıt silinmez. Şirket ve iş yeri demirbaştan
 * kopyadır (kapsam ve bileşik FK).
 */
@Entity
@Table(name = "fleet_asset_assignment")
@SQLRestriction("deleted = false")
public class FleetAssetAssignment extends AuditableEntity {

  @Id private UUID id;
  private UUID companyId;
  private UUID branchId;
  private UUID assetId;
  private UUID vehicleId;
  private UUID driverId;
  private int quantity;
  private LocalDate assignedOn;
  private String notes;

  @Enumerated(EnumType.STRING)
  private AssignmentStatus status = AssignmentStatus.ACTIVE;

  private LocalDate closedOn;
  private String closureNote;
  private BigDecimal deductionAmount;
  private String deductionCurrency;
  private boolean chargeDriver;
  private LocalDate deductionReversedOn;
  private String deductionReversalReason;
  private java.time.Instant driverReceivedAt;
  private UUID driverReceivedFileId;

  protected FleetAssetAssignment() {}

  @SuppressWarnings("java:S107")
  public FleetAssetAssignment(
      FleetAsset asset,
      UUID vehicleId,
      UUID driverId,
      int quantity,
      LocalDate assignedOn,
      String notes) {
    this.id = UUID.randomUUID();
    this.companyId = asset.getCompanyId();
    this.branchId = asset.getBranchId();
    this.assetId = asset.getId();
    this.vehicleId = vehicleId;
    this.driverId = driverId;
    this.quantity = quantity;
    this.assignedOn = assignedOn;
    this.notes = notes;
  }

  public void close(AssignmentStatus outcome, LocalDate on, String note) {
    close(outcome, on, note, null, false);
  }

  /**
   * Kapanış; kayıp/hurda kesinti tutarı (P11-B2) iki hane yuvarlanır ve {@code chargeDriver}
   * işaretliyse sürücü carisine borç yazıldığını gösterir (yazım serviste).
   */
  public void close(
      AssignmentStatus outcome, LocalDate on, String note, Money deduction, boolean chargeDriver) {
    this.status = outcome;
    this.closedOn = on;
    this.closureNote = note;
    this.deductionAmount =
        deduction == null ? null : deduction.amount().setScale(2, RoundingMode.HALF_UP);
    this.deductionCurrency = deduction == null ? null : deduction.currency();
    this.chargeDriver = chargeDriver;
  }

  /** Kayıp/hurda kesintisi; yoksa null. */
  public Money getDeduction() {
    return deductionAmount == null ? null : new Money(deductionAmount, deductionCurrency);
  }

  public boolean isChargeDriver() {
    return chargeDriver;
  }

  /** Sürücüye yazılmış kesintinin ters kayıtla iptali (Paket 13 R-BE ORTA-2); tek kez. */
  public void reverseDeduction(LocalDate on, String reason) {
    this.deductionReversedOn = on;
    this.deductionReversalReason = reason;
  }

  public LocalDate getDeductionReversedOn() {
    return deductionReversedOn;
  }

  public String getDeductionReversalReason() {
    return deductionReversalReason;
  }

  /** Şoförün "teslim aldım" onayı (sofor.md SFR-F07-001); dosyasız kaydedilmez, tek kez. */
  public void markReceived(java.time.Instant at, UUID fileId) {
    this.driverReceivedAt = at;
    this.driverReceivedFileId = fileId;
  }

  public java.time.Instant getDriverReceivedAt() {
    return driverReceivedAt;
  }

  public UUID getDriverReceivedFileId() {
    return driverReceivedFileId;
  }

  public boolean isActive() {
    return status == AssignmentStatus.ACTIVE;
  }

  public UUID getId() {
    return id;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public UUID getAssetId() {
    return assetId;
  }

  public UUID getVehicleId() {
    return vehicleId;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public int getQuantity() {
    return quantity;
  }

  public LocalDate getAssignedOn() {
    return assignedOn;
  }

  public String getNotes() {
    return notes;
  }

  public AssignmentStatus getStatus() {
    return status;
  }

  public LocalDate getClosedOn() {
    return closedOn;
  }

  public String getClosureNote() {
    return closureNote;
  }
}
