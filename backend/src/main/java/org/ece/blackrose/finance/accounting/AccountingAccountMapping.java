package org.ece.blackrose.finance.accounting;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.hibernate.annotations.SQLRestriction;

/**
 * Hareket türü → muhasebe hesap kodu eşlemesi (DA 13.1/13.10, V99). Şirket başına tür tekildir;
 * tabloyu mali müşavir doldurur. Silme yok: {@code deleted = true} + denetim.
 */
@Entity
@Table(name = "accounting_account_mapping")
@SQLRestriction("deleted = false")
public class AccountingAccountMapping extends AuditableEntity {

  @Id private UUID id;
  private UUID companyId;
  private String sourceKind;
  private String accountCode;
  private String accountName;

  protected AccountingAccountMapping() {}

  public AccountingAccountMapping(UUID companyId, String sourceKind) {
    this.id = UUID.randomUUID();
    this.companyId = companyId;
    this.sourceKind = sourceKind;
  }

  public void update(String sourceKind, String accountCode, String accountName) {
    this.sourceKind = sourceKind;
    this.accountCode = accountCode;
    this.accountName = accountName;
  }

  public UUID getId() {
    return id;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public String getSourceKind() {
    return sourceKind;
  }

  public String getAccountCode() {
    return accountCode;
  }

  public String getAccountName() {
    return accountName;
  }
}
