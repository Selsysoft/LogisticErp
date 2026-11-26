package org.ece.blackrose.personnel.payroll;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.personnel.payroll.PayrollTypes.LineKind;
import org.hibernate.annotations.SQLRestriction;

/**
 * Ödeme satırı (V77): izin kesintisi, devreden borç, avans/borç mahsubu (yalnız eşleşme kaydı) ve
 * prim. Geçerliliği ödemenin durumundan türer ({@code POSTED}).
 */
@Entity
@Table(name = "salary_payment_line")
@SQLRestriction("deleted = false")
public class SalaryPaymentLine extends AuditableEntity {

  @Id private UUID id;
  private UUID paymentId;
  private UUID companyId;

  @Enumerated(EnumType.STRING)
  private LineKind kind;

  private BigDecimal amount;
  private String currency;
  private Integer leaveDays;
  private UUID advanceRequestId;
  private UUID shipmentId;
  private String note;

  protected SalaryPaymentLine() {}

  private SalaryPaymentLine(SalaryPayment payment, LineKind kind, BigDecimal amount) {
    this.id = UUID.randomUUID();
    this.paymentId = payment.getId();
    this.companyId = payment.getCompanyId();
    this.kind = kind;
    this.amount = amount;
    this.currency = payment.getCurrency();
  }

  static SalaryPaymentLine of(SalaryPayment payment, LineKind kind, BigDecimal amount) {
    return new SalaryPaymentLine(payment, kind, amount);
  }

  static SalaryPaymentLine deduction(SalaryPayment payment, BigDecimal amount, int days) {
    SalaryPaymentLine line = new SalaryPaymentLine(payment, LineKind.LEAVE_DEDUCTION, amount);
    line.leaveDays = days;
    return line;
  }

  static SalaryPaymentLine advance(SalaryPayment payment, UUID advanceId, BigDecimal amount) {
    SalaryPaymentLine line = new SalaryPaymentLine(payment, LineKind.ADVANCE_OFFSET, amount);
    line.advanceRequestId = advanceId;
    return line;
  }

  static SalaryPaymentLine bonus(
      SalaryPayment payment, BigDecimal amount, UUID shipmentId, String note) {
    SalaryPaymentLine line = new SalaryPaymentLine(payment, LineKind.BONUS, amount);
    line.shipmentId = shipmentId;
    line.note = note;
    return line;
  }

  public UUID getId() {
    return id;
  }

  public UUID getPaymentId() {
    return paymentId;
  }

  public LineKind getKind() {
    return kind;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getCurrency() {
    return currency;
  }

  public Integer getLeaveDays() {
    return leaveDays;
  }
}
