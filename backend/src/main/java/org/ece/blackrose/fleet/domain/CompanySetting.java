package org.ece.blackrose.fleet.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;

/**
 * Şirket başına ayar (P4b-B2a): onaysız doğrudan avans ödemesi eşiği. Eşik boşsa her doğrudan ödeme
 * finans onayı ister. P6-B5: onay kutusunun (masraf, ödeme talebi) eşiği ve ikinci onay düzeyi.
 */
@Entity
@Table(name = "company_setting")
public class CompanySetting extends AuditableEntity {

  @Id private UUID companyId;
  private BigDecimal driverAdvanceAutoLimit;
  private String driverAdvanceCurrency;
  private BigDecimal approvalAutoLimit;
  private String approvalCurrency;
  private boolean secondApproval;

  protected CompanySetting() {}

  public CompanySetting(UUID companyId) {
    this.companyId = companyId;
  }

  public void setDriverAdvanceLimit(BigDecimal limit, String currency) {
    this.driverAdvanceAutoLimit = limit;
    this.driverAdvanceCurrency = limit == null ? null : currency;
  }

  /** Onay kutusu (P6-B5): onaysız doğrudan ödeme eşiği ve ikinci onay düzeyi. */
  public void setApproval(BigDecimal limit, String currency, boolean secondApproval) {
    this.approvalAutoLimit = limit;
    this.approvalCurrency = limit == null ? null : currency;
    this.secondApproval = secondApproval;
  }

  public BigDecimal getApprovalAutoLimit() {
    return approvalAutoLimit;
  }

  public String getApprovalCurrency() {
    return approvalCurrency;
  }

  public boolean isSecondApproval() {
    return secondApproval;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public BigDecimal getDriverAdvanceAutoLimit() {
    return driverAdvanceAutoLimit;
  }

  public String getDriverAdvanceCurrency() {
    return driverAdvanceCurrency;
  }
}
