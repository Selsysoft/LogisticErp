package org.ece.blackrose.finance.domain;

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
 * Cari döviz çevirme belgesi (V84, P9-B7). Defter satırları {@code FX_CONVERSION_OUT} (eski dövizde
 * kapatan) ve {@code FX_CONVERSION_IN} (yeni dövizde açan) kaynağıyla bu kimliğe bağlıdır; iptal
 * ters kayıttır, satır silinmez.
 */
@Entity
@Table(name = "account_fx_conversion")
public class AccountFxConversion extends AuditableEntity {

  public enum Status {
    POSTED,
    REVERSED
  }

  @Id private UUID id;
  private UUID accountId;
  private UUID companyId;
  private UUID branchId;
  private LocalDate conversionDate;
  private String fromCurrency;
  private BigDecimal fromAmount;
  private String toCurrency;
  private BigDecimal toAmount;
  private BigDecimal rate;
  private String description;

  @Enumerated(EnumType.STRING)
  private Status status;

  private LocalDate reversedOn;
  private String reverseReason;
  private String idempotencyKey;

  protected AccountFxConversion() {}

  @SuppressWarnings("java:S107")
  public AccountFxConversion(
      UUID accountId,
      UUID companyId,
      UUID branchId,
      LocalDate conversionDate,
      Money from,
      Money to,
      BigDecimal rate,
      String description,
      String idempotencyKey) {
    this.id = UUID.randomUUID();
    this.accountId = accountId;
    this.companyId = companyId;
    this.branchId = branchId;
    this.conversionDate = conversionDate;
    this.fromCurrency = from.currency();
    this.fromAmount = from.amount();
    this.toCurrency = to.currency();
    this.toAmount = to.amount();
    this.rate = rate;
    this.description = description;
    this.idempotencyKey = idempotencyKey;
    this.status = Status.POSTED;
  }

  public void reverse(LocalDate date, String reason) {
    this.status = Status.REVERSED;
    this.reversedOn = date;
    this.reverseReason = reason;
  }

  public UUID getId() {
    return id;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public LocalDate getConversionDate() {
    return conversionDate;
  }

  public Money getFrom() {
    return new Money(fromAmount, fromCurrency);
  }

  public Money getTo() {
    return new Money(toAmount, toCurrency);
  }

  public BigDecimal getRate() {
    return rate;
  }

  public String getDescription() {
    return description;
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
