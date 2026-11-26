package org.ece.blackrose.personnel.payroll;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.personnel.domain.Personnel;
import org.ece.blackrose.personnel.payroll.PayrollTypes.AccrualStatus;
import org.ece.blackrose.personnel.payroll.PayrollTypes.SalaryPart;
import org.hibernate.annotations.SQLRestriction;

/**
 * Dönemlik maaş tahakkuku parçası (V77): personel carisine ALACAK, defter kaynağı {@code
 * SALARY_ACCRUAL}/id. Personel + dönem + parça için tek etkin satır; tutar değişimi ters kayıt +
 * yeni satır.
 */
@Entity
@Table(name = "salary_accrual")
@SQLRestriction("deleted = false")
public class SalaryAccrual extends AuditableEntity {

  @Id private UUID id;
  private UUID personnelId;
  private UUID companyId;
  private UUID branchId;
  private String period;

  @Enumerated(EnumType.STRING)
  private SalaryPart part;

  private BigDecimal amount;
  private String currency;
  private UUID salaryDefinitionId;

  @Enumerated(EnumType.STRING)
  private AccrualStatus status;

  private UUID replacedById;

  protected SalaryAccrual() {}

  public SalaryAccrual(
      Personnel card, String period, SalaryPart part, Money money, UUID salaryDefinitionId) {
    this.id = UUID.randomUUID();
    this.personnelId = card.getId();
    this.companyId = card.getCompanyId();
    this.branchId = card.getBranchId();
    this.period = period;
    this.part = part;
    this.amount = money.amount();
    this.currency = money.currency();
    this.salaryDefinitionId = salaryDefinitionId;
    this.status = AccrualStatus.ACTIVE;
  }

  /** Tutar değişimi: önce bu satır kapanır (tekil dizin boşalır), sonra yenisine bağlanır. */
  public void markReplaced() {
    this.status = AccrualStatus.REPLACED;
  }

  public void linkReplacement(UUID next) {
    this.replacedById = next;
  }

  public UUID getId() {
    return id;
  }

  public UUID getPersonnelId() {
    return personnelId;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public String getPeriod() {
    return period;
  }

  public SalaryPart getPart() {
    return part;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getCurrency() {
    return currency;
  }

  public UUID getSalaryDefinitionId() {
    return salaryDefinitionId;
  }

  public AccrualStatus getStatus() {
    return status;
  }
}
