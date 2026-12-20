package org.ece.blackrose.personnel.payroll;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.personnel.domain.Personnel;
import org.hibernate.annotations.SQLRestriction;

/**
 * Sefer ücreti tahakkuku (DA-20b P3, V104): sefer ücretli şoförün teslim edilen seferi başına
 * personel carisine ALACAK, defter kaynağı {@code TRIP_FEE}/id. {@code fee} sefer kârına giren
 * ücret, {@code amount} = {@code fee} - {@code officialOffset}. Yeni kayıtlarda {@code
 * officialOffset} sıfırdır: resmi maaş DA-23 gereği ödeme gününün kuruyla hak edişten düşülür
 * ({@code PayrollService.feeObligation}); sütun eski kayıtlar için kalır. Değişimde satır REVERSED
 * olur (ters kayıt), yenisi yazılır.
 */
@Entity
@Table(name = "trip_fee_accrual")
@SQLRestriction("deleted = false")
public class TripFeeAccrual extends AuditableEntity {

  static final String ACTIVE = "ACTIVE";
  static final String REVERSED = "REVERSED";

  @Id private UUID id;
  private UUID personnelId;
  private UUID companyId;
  private UUID branchId;
  private UUID shipmentId;
  private String period;
  private LocalDate tripDate;
  private BigDecimal fee;
  private BigDecimal officialOffset;
  private BigDecimal amount;
  private String currency;
  private UUID salaryDefinitionId;
  private String status;

  protected TripFeeAccrual() {}

  TripFeeAccrual(
      Personnel card,
      UUID shipmentId,
      LocalDate tripDate,
      BigDecimal fee,
      BigDecimal officialOffset,
      String currency,
      UUID salaryDefinitionId) {
    this.id = UUID.randomUUID();
    this.personnelId = card.getId();
    this.companyId = card.getCompanyId();
    this.branchId = card.getBranchId();
    this.shipmentId = shipmentId;
    this.period = java.time.YearMonth.from(tripDate).toString();
    this.tripDate = tripDate;
    this.fee = fee;
    this.officialOffset = officialOffset;
    this.amount = fee.subtract(officialOffset);
    this.currency = currency;
    this.salaryDefinitionId = salaryDefinitionId;
    this.status = ACTIVE;
  }

  /** Aynı hak ediş mi (tutar, mahsup, para birimi, gün, tanım). */
  boolean sameAs(TripFeeAccrual other) {
    return fee.compareTo(other.fee) == 0
        && officialOffset.compareTo(other.officialOffset) == 0
        && currency.equals(other.currency)
        && tripDate.equals(other.tripDate)
        && salaryDefinitionId.equals(other.salaryDefinitionId);
  }

  void markReversed() {
    this.status = REVERSED;
  }

  public UUID getId() {
    return id;
  }

  public UUID getPersonnelId() {
    return personnelId;
  }

  public UUID getShipmentId() {
    return shipmentId;
  }

  public String getPeriod() {
    return period;
  }

  public LocalDate getTripDate() {
    return tripDate;
  }

  public BigDecimal getFee() {
    return fee;
  }

  public BigDecimal getOfficialOffset() {
    return officialOffset;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getCurrency() {
    return currency;
  }

  public String getStatus() {
    return status;
  }
}
