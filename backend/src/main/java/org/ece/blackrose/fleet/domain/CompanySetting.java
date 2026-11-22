package org.ece.blackrose.fleet.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;

/**
 * Şirket başına ayar (P4b-B2a): onaysız doğrudan avans ödemesi eşiği. Eşik boşsa her doğrudan ödeme
 * finans onayı ister.
 */
@Entity
@Table(name = "company_setting")
public class CompanySetting extends AuditableEntity {

  @Id private UUID companyId;
  private BigDecimal driverAdvanceAutoLimit;
  private String driverAdvanceCurrency;

  protected CompanySetting() {}

  public CompanySetting(UUID companyId) {
    this.companyId = companyId;
  }

  public void setDriverAdvanceLimit(BigDecimal limit, String currency) {
    this.driverAdvanceAutoLimit = limit;
    this.driverAdvanceCurrency = limit == null ? null : currency;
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
