package org.ece.blackrose.fleet.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceChannel;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceKind;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceStatus;

/**
 * Sürücü avans talebi (P4b-B2a). Para hareketi talepte tutulmaz; ödendiğinde bağlı settlement'ın
 * kimliği saklanır, ters kayıtta talep APPROVED'a döner. Durum geçişleri servistedir.
 */
@Entity
@Table(name = "driver_advance_request")
public class DriverAdvanceRequest extends AuditableEntity {

  @Id private UUID id;
  private String requestNo;
  private UUID driverId;
  private UUID companyId;
  private UUID branchId;

  @Enumerated(EnumType.STRING)
  private AdvanceKind kind;

  private UUID shipmentId;
  private BigDecimal amount;
  private String currency;
  private String reason;

  @Enumerated(EnumType.STRING)
  private AdvanceStatus status;

  private String rejectReason;

  @Enumerated(EnumType.STRING)
  private AdvanceChannel channel;

  private String clientKey;
  private UUID requestedByUserId;
  private Instant requestedAt;
  private UUID forwardedByUserId;
  private Instant forwardedAt;
  private UUID decidedByUserId;
  private Instant decidedAt;
  private UUID paidByUserId;
  private Instant paidAt;
  private String paymentNote;
  private int payCount;
  private UUID settlementId;

  @Version private Long version;

  protected DriverAdvanceRequest() {}

  @SuppressWarnings("java:S107")
  public DriverAdvanceRequest(
      String requestNo,
      Driver driver,
      UUID companyId,
      AdvanceKind kind,
      UUID shipmentId,
      Money money,
      String reason,
      AdvanceChannel channel,
      String clientKey,
      UUID requestedBy) {
    this.id = UUID.randomUUID();
    this.requestNo = requestNo;
    this.driverId = driver.getId();
    this.branchId = driver.getBranchId();
    this.companyId = companyId;
    this.kind = kind;
    this.shipmentId = shipmentId;
    this.amount = money.amount();
    this.currency = money.currency();
    this.reason = reason;
    this.channel = channel;
    this.clientKey = clientKey;
    this.requestedByUserId = requestedBy;
    this.requestedAt = Instant.now();
    this.status = AdvanceStatus.SUBMITTED;
  }

  public void forward(UUID user) {
    this.status = AdvanceStatus.SENT_TO_FINANCE;
    this.forwardedByUserId = user;
    this.forwardedAt = Instant.now();
  }

  public void approve(UUID user) {
    this.status = AdvanceStatus.APPROVED;
    this.decidedByUserId = user;
    this.decidedAt = Instant.now();
  }

  public void reject(UUID user, String reason) {
    this.status = AdvanceStatus.REJECTED;
    this.rejectReason = reason;
    this.decidedByUserId = user;
    this.decidedAt = Instant.now();
  }

  public void cancel() {
    this.status = AdvanceStatus.CANCELLED;
  }

  /** Sıradaki ödeme denemesinin numarası (settlement anahtarı için). */
  public int nextPayAttempt() {
    return payCount + 1;
  }

  public void paid(UUID settlement, UUID user, String note) {
    this.status = AdvanceStatus.PAID;
    this.settlementId = settlement;
    this.paidByUserId = user;
    this.paidAt = Instant.now();
    this.paymentNote = note;
    this.payCount++;
  }

  /** Ödemenin ters kaydı: talep onaylı duruma döner, yeniden ödenebilir. */
  public void paymentReversed() {
    this.status = AdvanceStatus.APPROVED;
    this.settlementId = null;
  }

  public Money getMoney() {
    return new Money(amount, currency);
  }

  public UUID getId() {
    return id;
  }

  public String getRequestNo() {
    return requestNo;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public AdvanceKind getKind() {
    return kind;
  }

  public UUID getShipmentId() {
    return shipmentId;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getCurrency() {
    return currency;
  }

  public String getReason() {
    return reason;
  }

  public AdvanceStatus getStatus() {
    return status;
  }

  public String getRejectReason() {
    return rejectReason;
  }

  public AdvanceChannel getChannel() {
    return channel;
  }

  public String getClientKey() {
    return clientKey;
  }

  public UUID getRequestedByUserId() {
    return requestedByUserId;
  }

  public Instant getRequestedAt() {
    return requestedAt;
  }

  public UUID getForwardedByUserId() {
    return forwardedByUserId;
  }

  public Instant getForwardedAt() {
    return forwardedAt;
  }

  public UUID getDecidedByUserId() {
    return decidedByUserId;
  }

  public Instant getDecidedAt() {
    return decidedAt;
  }

  public UUID getPaidByUserId() {
    return paidByUserId;
  }

  public Instant getPaidAt() {
    return paidAt;
  }

  public String getPaymentNote() {
    return paymentNote;
  }

  public UUID getSettlementId() {
    return settlementId;
  }
}
