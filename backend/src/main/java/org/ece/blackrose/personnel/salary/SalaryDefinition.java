package org.ece.blackrose.personnel.salary;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.hibernate.annotations.SQLRestriction;

/**
 * Personelin geçerlilik tarihli maaş tanımı (P8-B1, 9.4): {@code officialNet} "Ana ödeme" (resmi
 * aylık net), {@code cashNet} "Ek ödeme" (elden aylık net). Maaş dışarıda hesaplanır; brüt/SGK/
 * vergi tutulmaz. Şirket personelin şirketidir (V76 bileşik FK).
 */
@Entity
@Table(name = "salary_definition")
@SQLRestriction("deleted = false")
public class SalaryDefinition extends AuditableEntity {

  @Id private UUID id;
  private UUID personnelId;
  private UUID companyId;
  private BigDecimal officialNet;
  private BigDecimal cashNet;
  private String currency;
  private LocalDate validFrom;
  private LocalDate validTo;

  protected SalaryDefinition() {}

  public SalaryDefinition(
      UUID personnelId,
      UUID companyId,
      BigDecimal officialNet,
      BigDecimal cashNet,
      String currency,
      LocalDate validFrom,
      LocalDate validTo) {
    this.id = UUID.randomUUID();
    this.personnelId = personnelId;
    this.companyId = companyId;
    this.officialNet = officialNet;
    this.cashNet = cashNet;
    this.currency = currency;
    this.validFrom = validFrom;
    this.validTo = validTo;
  }

  /** Açık uçlu kaydı verilen günde kapatır (yeni tanım ertesi gün başlar). */
  public void closeAt(LocalDate lastDay) {
    this.validTo = lastDay;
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

  public BigDecimal getOfficialNet() {
    return officialNet;
  }

  public BigDecimal getCashNet() {
    return cashNet;
  }

  public String getCurrency() {
    return currency;
  }

  public LocalDate getValidFrom() {
    return validFrom;
  }

  public LocalDate getValidTo() {
    return validTo;
  }
}
