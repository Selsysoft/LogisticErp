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

/**
 * Şoförün alıcı/müşteriden elden aldığı nakit tahsilat: tek işlemle müşteri carisini ALACAK, şoför
 * carisini BORÇ yazar (kasa hareketi üretmez).
 */
@Entity
@Table(name = "driver_cash_collection")
public class DriverCashCollection extends AuditableEntity {

  public enum Status {
    POSTED,
    REVERSED
  }

  @Id private UUID id;
  private UUID companyId;
  private UUID branchId;
  private UUID customerId;
  private UUID driverId;
  private UUID shipmentId;
  private LocalDate collectionDate;
  private BigDecimal amount;
  private String currency;
  private BigDecimal exchangeRate;
  private BigDecimal tlAmount;
  private String note;

  @Enumerated(EnumType.STRING)
  private Status status;

  private LocalDate reversedOn;
  private String reverseReason;
  private String idempotencyKey;

  protected DriverCashCollection() {}

  @SuppressWarnings("java:S107")
  public DriverCashCollection(
      UUID id,
      UUID companyId,
      UUID branchId,
      UUID customerId,
      UUID driverId,
      UUID shipmentId,
      LocalDate collectionDate,
      Money money,
      BigDecimal exchangeRate,
      BigDecimal tlAmount,
      String note,
      String idempotencyKey) {
    this.id = id;
    this.companyId = companyId;
    this.branchId = branchId;
    this.customerId = customerId;
    this.driverId = driverId;
    this.shipmentId = shipmentId;
    this.collectionDate = collectionDate;
    this.amount = money.amount();
    this.currency = money.currency();
    this.exchangeRate = exchangeRate;
    this.tlAmount = tlAmount;
    this.note = note;
    this.idempotencyKey = idempotencyKey;
    this.status = Status.POSTED;
  }

  public void reverse(LocalDate date, String reason) {
    this.status = Status.REVERSED;
    this.reversedOn = date;
    this.reverseReason = reason;
  }

  public Money getMoney() {
    return new Money(amount, currency);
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

  public UUID getCustomerId() {
    return customerId;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public UUID getShipmentId() {
    return shipmentId;
  }

  public LocalDate getCollectionDate() {
    return collectionDate;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getCurrency() {
    return currency;
  }

  public BigDecimal getExchangeRate() {
    return exchangeRate;
  }

  public BigDecimal getTlAmount() {
    return tlAmount;
  }

  public String getNote() {
    return note;
  }

  public Status getStatus() {
    return status;
  }

  public LocalDate getReversedOn() {
    return reversedOn;
  }

  public String getReverseReason() {
    return reverseReason;
  }
}
