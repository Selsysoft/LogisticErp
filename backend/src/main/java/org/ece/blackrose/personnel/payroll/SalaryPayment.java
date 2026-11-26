package org.ece.blackrose.personnel.payroll;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.personnel.payroll.PayrollTypes.SalaryPart;
import org.ece.blackrose.personnel.payroll.PayrollTypes.SalaryPaymentStatus;
import org.hibernate.annotations.SQLRestriction;

/**
 * Bir tahakkuk parçasının ödemesi (V77). {@code amount} parçanın para biriminde ödenen nettir (0
 * olabilir: kesinti eldeni tükettiğinde settlement yazılmaz). Para {@code SettlementService} ile
 * çıkar (anahtar {@code spay:<id>}); settlement ters çevrilince durum {@code REVERSED}.
 */
@Entity
@Table(name = "salary_payment")
@SQLRestriction("deleted = false")
public class SalaryPayment extends AuditableEntity {

  @Id private UUID id;
  private UUID accrualId;
  private UUID personnelId;
  private UUID companyId;
  private UUID branchId;
  private String period;

  @Enumerated(EnumType.STRING)
  private SalaryPart part;

  private UUID fundAccountId;
  private LocalDate paymentDate;
  private BigDecimal amount;
  private String currency;
  private BigDecimal exchangeRate;
  private UUID settlementId;

  @Enumerated(EnumType.STRING)
  private SalaryPaymentStatus status;

  private String note;
  private String clientKey;

  protected SalaryPayment() {}

  @SuppressWarnings("java:S107")
  public SalaryPayment(
      SalaryAccrual accrual,
      UUID fundAccountId,
      LocalDate paymentDate,
      BigDecimal amount,
      BigDecimal exchangeRate,
      String note,
      String clientKey) {
    this.id = UUID.randomUUID();
    this.accrualId = accrual.getId();
    this.personnelId = accrual.getPersonnelId();
    this.companyId = accrual.getCompanyId();
    this.branchId = accrual.getBranchId();
    this.period = accrual.getPeriod();
    this.part = accrual.getPart();
    this.fundAccountId = fundAccountId;
    this.paymentDate = paymentDate;
    this.amount = amount;
    this.currency = accrual.getCurrency();
    this.exchangeRate = exchangeRate;
    this.note = note;
    this.clientKey = clientKey;
    this.status = SalaryPaymentStatus.POSTED;
  }

  public void linkSettlement(UUID settlement) {
    this.settlementId = settlement;
  }

  public void reversed() {
    this.status = SalaryPaymentStatus.REVERSED;
  }

  public UUID getId() {
    return id;
  }

  public UUID getAccrualId() {
    return accrualId;
  }

  public UUID getPersonnelId() {
    return personnelId;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public String getPeriod() {
    return period;
  }

  public SalaryPart getPart() {
    return part;
  }

  public UUID getFundAccountId() {
    return fundAccountId;
  }

  public LocalDate getPaymentDate() {
    return paymentDate;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getCurrency() {
    return currency;
  }

  public UUID getSettlementId() {
    return settlementId;
  }

  public SalaryPaymentStatus getStatus() {
    return status;
  }
}
