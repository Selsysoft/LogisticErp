package org.ece.blackrose.driverapp.asset;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.fleet.asset.AssetTypes.AssignmentStatus;

/**
 * Şoförün zimmet talebi (sofor.md §14, SFR-F07-002/003): iade, hasar ya da kayıp. Talep zimmeti
 * değiştirmez; ofis kesintiyi önce teklif eder (QUOTED, şoföre görünür), onay mevcut kapanış
 * akışını çalıştırır. Silinmez.
 */
@Entity
@Table(name = "fleet_asset_request")
public class AssetRequest {

  public enum Kind {
    RETURN,
    DAMAGE,
    LOSS
  }

  public enum Status {
    PENDING,
    QUOTED,
    APPROVED,
    REJECTED;

    public boolean open() {
      return this == PENDING || this == QUOTED;
    }
  }

  @Id private UUID id;
  private UUID clientId;
  private UUID assignmentId;
  private UUID driverId;

  @Enumerated(EnumType.STRING)
  private Kind kind;

  private String note;
  private UUID fileId;

  @Enumerated(EnumType.STRING)
  private Status status;

  private BigDecimal deductionAmount;
  private String deductionCurrency;
  private boolean chargeDriver;

  @Enumerated(EnumType.STRING)
  private AssignmentStatus outcome;

  private String decisionNote;
  private Instant createdAt;
  private UUID quotedBy;
  private Instant quotedAt;
  private UUID decidedBy;
  private Instant decidedAt;

  protected AssetRequest() {}

  public AssetRequest(
      UUID clientId, UUID assignmentId, UUID driverId, Kind kind, String note, Instant at) {
    this.id = UUID.randomUUID();
    this.clientId = clientId;
    this.assignmentId = assignmentId;
    this.driverId = driverId;
    this.kind = kind;
    this.note = note;
    this.status = Status.PENDING;
    this.createdAt = at;
  }

  public void attach(UUID fileId) {
    this.fileId = fileId;
  }

  /** Kesinti teklifi; yeniden teklif önceki teklifi değiştirir (onaydan önce). */
  public void quote(Money deduction, boolean charge, String note, UUID by, Instant at) {
    this.deductionAmount =
        deduction == null ? null : deduction.amount().setScale(2, RoundingMode.HALF_UP);
    this.deductionCurrency = deduction == null ? null : deduction.currency();
    this.chargeDriver = charge;
    this.decisionNote = note;
    this.status = Status.QUOTED;
    this.quotedBy = by;
    this.quotedAt = at;
  }

  public void approve(AssignmentStatus outcome, String note, UUID by, Instant at) {
    this.outcome = outcome;
    this.status = Status.APPROVED;
    if (note != null) {
      this.decisionNote = note;
    }
    this.decidedBy = by;
    this.decidedAt = at;
  }

  public void reject(String note, UUID by, Instant at) {
    this.status = Status.REJECTED;
    this.decisionNote = note;
    this.decidedBy = by;
    this.decidedAt = at;
  }

  public Money getDeduction() {
    return deductionAmount == null ? null : new Money(deductionAmount, deductionCurrency);
  }

  public UUID getId() {
    return id;
  }

  public UUID getClientId() {
    return clientId;
  }

  public UUID getAssignmentId() {
    return assignmentId;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public Kind getKind() {
    return kind;
  }

  public String getNote() {
    return note;
  }

  public UUID getFileId() {
    return fileId;
  }

  public Status getStatus() {
    return status;
  }

  public boolean isChargeDriver() {
    return chargeDriver;
  }

  public AssignmentStatus getOutcome() {
    return outcome;
  }

  public String getDecisionNote() {
    return decisionNote;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getQuotedAt() {
    return quotedAt;
  }

  public Instant getDecidedAt() {
    return decidedAt;
  }
}
