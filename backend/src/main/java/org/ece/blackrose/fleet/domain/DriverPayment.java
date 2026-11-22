package org.ece.blackrose.fleet.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.DriverPaymentKind;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.DriverPaymentStatus;

/**
 * Sürücüye basit ödeme (K-3): ödeme settlement'ı ve aynı tutarda tahakkuk (cari ALACAK, kaynak
 * {@code DRIVER_PAYMENT}/id). Bordro motoru değildir (DA-9).
 */
@Entity
@Table(name = "driver_payment")
public class DriverPayment extends AuditableEntity {

  @Id private UUID id;
  private UUID driverId;
  private UUID companyId;
  private UUID branchId;

  @Enumerated(EnumType.STRING)
  private DriverPaymentKind kind;

  private BigDecimal amount;
  private String currency;
  private LocalDate paymentDate;
  private String note;

  @Enumerated(EnumType.STRING)
  private DriverPaymentStatus status;

  private UUID settlementId;
  private String clientKey;
  private UUID paidByUserId;

  protected DriverPayment() {}

  @SuppressWarnings("java:S107")
  public DriverPayment(
      Driver driver,
      UUID companyId,
      DriverPaymentKind kind,
      Money money,
      LocalDate paymentDate,
      String note,
      String clientKey,
      UUID paidBy) {
    this.id = UUID.randomUUID();
    this.driverId = driver.getId();
    this.branchId = driver.getBranchId();
    this.companyId = companyId;
    this.kind = kind;
    this.amount = money.amount();
    this.currency = money.currency();
    this.paymentDate = paymentDate;
    this.note = note;
    this.clientKey = clientKey;
    this.paidByUserId = paidBy;
    this.status = DriverPaymentStatus.POSTED;
  }

  public void linkSettlement(UUID settlement) {
    this.settlementId = settlement;
  }

  public void reversed() {
    this.status = DriverPaymentStatus.REVERSED;
  }

  public UUID getId() {
    return id;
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

  public DriverPaymentKind getKind() {
    return kind;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getCurrency() {
    return currency;
  }

  public LocalDate getPaymentDate() {
    return paymentDate;
  }

  public String getNote() {
    return note;
  }

  public DriverPaymentStatus getStatus() {
    return status;
  }

  public UUID getSettlementId() {
    return settlementId;
  }

  public String getClientKey() {
    return clientKey;
  }

  public UUID getPaidByUserId() {
    return paidByUserId;
  }
}
