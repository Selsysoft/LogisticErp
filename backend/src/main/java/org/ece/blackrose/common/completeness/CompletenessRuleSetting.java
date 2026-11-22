package org.ece.blackrose.common.completeness;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.hibernate.annotations.SQLRestriction;

/** Firmanın bir eksik kuralını açıp kapattığı ayar (P5-B5, V63); kayıt yoksa kural varsayılanı. */
@Entity
@Table(name = "completeness_rule_setting")
@SQLRestriction("deleted = false")
public class CompletenessRuleSetting extends AuditableEntity {

  @Id private UUID id;
  private String ruleCode;
  private boolean enabled;

  protected CompletenessRuleSetting() {}

  public CompletenessRuleSetting(String ruleCode, boolean enabled) {
    this.id = UUID.randomUUID();
    this.ruleCode = ruleCode;
    this.enabled = enabled;
  }

  public UUID getId() {
    return id;
  }

  public String getRuleCode() {
    return ruleCode;
  }

  public boolean isEnabled() {
    return enabled;
  }

  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }
}
