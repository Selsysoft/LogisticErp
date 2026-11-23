package org.ece.blackrose.fleet.fuel;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.common.money.Money;
import org.hibernate.annotations.SQLRestriction;

/**
 * Yakıt ekstresi (P7-B1, 7.23): satırları araç gideridir; istasyon carisinde ekstre başına tek
 * toplam hareket ({@code FUEL_STATEMENT}/id) yazılır.
 */
@Entity
@Table(name = "fuel_statement")
@SQLRestriction("deleted = false")
public class FuelStatement extends AuditableEntity {

  @Id private UUID id;
  private UUID stationId;
  private UUID accountId;
  private UUID branchId;
  private UUID companyId;
  private LocalDate periodFrom;
  private LocalDate periodTo;
  private BigDecimal totalAmount;
  private String currency;
  private BigDecimal totalLiters;
  private int lineCount;
  private String description;

  protected FuelStatement() {}

  @SuppressWarnings("java:S107")
  public FuelStatement(
      UUID stationId,
      UUID accountId,
      UUID branchId,
      UUID companyId,
      LocalDate periodFrom,
      LocalDate periodTo,
      Money total,
      BigDecimal totalLiters,
      int lineCount,
      String description) {
    this.id = UUID.randomUUID();
    this.stationId = stationId;
    this.accountId = accountId;
    this.branchId = branchId;
    this.companyId = companyId;
    this.periodFrom = periodFrom;
    this.periodTo = periodTo;
    this.totalAmount = total.amount();
    this.currency = total.currency();
    this.totalLiters = totalLiters;
    this.lineCount = lineCount;
    this.description = description;
  }

  public UUID getId() {
    return id;
  }

  public UUID getStationId() {
    return stationId;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public LocalDate getPeriodFrom() {
    return periodFrom;
  }

  public LocalDate getPeriodTo() {
    return periodTo;
  }

  public Money getTotal() {
    return new Money(totalAmount, currency);
  }

  public BigDecimal getTotalLiters() {
    return totalLiters;
  }

  public int getLineCount() {
    return lineCount;
  }

  public String getDescription() {
    return description;
  }
}
