package org.ece.blackrose.saas.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;

/** SaaS yöneticisinin kiracı için elle girdiği son ödeme (P12-B2); bilgi amaçlıdır. */
@Entity
@Table(name = "tenant_payment", schema = "admin")
public class TenantPayment extends AuditableEntity {

  @Id private UUID id;
  private UUID tenantId;
  private LocalDate paidOn;
  private BigDecimal amount;
  private String currency;
  private String note;

  protected TenantPayment() {}

  public TenantPayment(
      UUID tenantId, LocalDate paidOn, BigDecimal amount, String currency, String note) {
    this.id = UUID.randomUUID();
    this.tenantId = tenantId;
    this.paidOn = paidOn;
    this.amount = amount;
    this.currency = currency;
    this.note = note == null || note.isBlank() ? null : note.strip();
  }

  public UUID getId() {
    return id;
  }

  public UUID getTenantId() {
    return tenantId;
  }

  public LocalDate getPaidOn() {
    return paidOn;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getCurrency() {
    return currency;
  }

  public String getNote() {
    return note;
  }
}
