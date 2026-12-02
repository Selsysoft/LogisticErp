package org.ece.blackrose.personnel.deduction;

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
import org.ece.blackrose.personnel.deduction.DeductionTypes.DeductionKind;
import org.ece.blackrose.personnel.deduction.DeductionTypes.DeductionStatus;

/**
 * Sürücü kesintisi (K9; 14 §5.4): şirketin sürücü adına ödediği haciz/icra ya da başka tutar,
 * sürücü carisine BORÇ. Ödemeli kayıtta settlement, ödemesizde defter kaynağı {@code
 * DRIVER_DEDUCTION}/id. Silinmez; iptal ters kayıttır.
 */
@Entity
@Table(name = "driver_deduction")
public class DriverDeduction extends AuditableEntity {

  @Id private UUID id;
  private UUID driverId;
  private UUID companyId;
  private UUID branchId;
  private UUID accountId;

  @Enumerated(EnumType.STRING)
  private DeductionKind kind;

  private BigDecimal amount;
  private String currency;
  private LocalDate deductionDate;
  private String description;
  private String fileNo;
  private UUID fundAccountId;
  private UUID settlementId;

  @Enumerated(EnumType.STRING)
  private DeductionStatus status;

  private LocalDate reversedOn;
  private String reverseReason;
  private String clientKey;

  protected DriverDeduction() {}

  @SuppressWarnings("java:S107")
  public DriverDeduction(
      UUID driverId,
      UUID companyId,
      UUID branchId,
      UUID accountId,
      DeductionKind kind,
      Money money,
      LocalDate date,
      String description,
      String fileNo,
      UUID fundAccountId,
      String clientKey) {
    this.id = UUID.randomUUID();
    this.driverId = driverId;
    this.companyId = companyId;
    this.branchId = branchId;
    this.accountId = accountId;
    this.kind = kind;
    this.amount = money.amount();
    this.currency = money.currency();
    this.deductionDate = date;
    this.description = description;
    this.fileNo = fileNo;
    this.fundAccountId = fundAccountId;
    this.clientKey = clientKey;
    this.status = DeductionStatus.POSTED;
  }

  public void linkSettlement(UUID settlement) {
    this.settlementId = settlement;
  }

  public void reversed(LocalDate date, String reason) {
    this.status = DeductionStatus.REVERSED;
    this.reversedOn = date;
    this.reverseReason = reason;
  }

  public Money getMoney() {
    return new Money(amount, currency);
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

  public UUID getAccountId() {
    return accountId;
  }

  public DeductionKind getKind() {
    return kind;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getCurrency() {
    return currency;
  }

  public LocalDate getDeductionDate() {
    return deductionDate;
  }

  public String getDescription() {
    return description;
  }

  public String getFileNo() {
    return fileNo;
  }

  public UUID getFundAccountId() {
    return fundAccountId;
  }

  public UUID getSettlementId() {
    return settlementId;
  }

  public DeductionStatus getStatus() {
    return status;
  }

  public LocalDate getReversedOn() {
    return reversedOn;
  }

  public String getReverseReason() {
    return reverseReason;
  }

  public String getClientKey() {
    return clientKey;
  }
}
