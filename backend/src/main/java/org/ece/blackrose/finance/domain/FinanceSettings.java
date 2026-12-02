package org.ece.blackrose.finance.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.ece.blackrose.common.audit.AuditableEntity;

/**
 * Firma başına tek satırlık finans ayarları. Özellik bayrakları (V97, K10): kredi/leasing/mevduat
 * ve ödeme planlaması, ikisi de varsayılan kapalı.
 */
@Entity
@Table(name = "finance_settings")
public class FinanceSettings extends AuditableEntity {

  public static final int SINGLETON_ID = 1;

  @Id private Integer id;
  private boolean allowSelfApproval;
  private boolean creditFeaturesEnabled;
  private boolean paymentPlanningEnabled;

  protected FinanceSettings() {}

  public void update(boolean allowSelfApproval) {
    this.allowSelfApproval = allowSelfApproval;
  }

  public void updateCreditFeatures(boolean enabled) {
    this.creditFeaturesEnabled = enabled;
  }

  public void updatePaymentPlanning(boolean enabled) {
    this.paymentPlanningEnabled = enabled;
  }

  public boolean isAllowSelfApproval() {
    return allowSelfApproval;
  }

  public boolean isCreditFeaturesEnabled() {
    return creditFeaturesEnabled;
  }

  public boolean isPaymentPlanningEnabled() {
    return paymentPlanningEnabled;
  }
}
