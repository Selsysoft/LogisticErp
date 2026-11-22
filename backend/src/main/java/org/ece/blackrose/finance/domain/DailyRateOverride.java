package org.ece.blackrose.finance.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.hibernate.annotations.SQLRestriction;

/**
 * Kiracının bir gün için elle verdiği döviz kuru (P5-B2, DA 1.21). O gün için kayıt varsa o tarihli
 * tüm yeni hesaplar onu kullanır; değişiklik yerinde güncellenir (eski kayıtlar saklı kurlarıyla
 * kalır).
 */
@Entity
@Table(name = "daily_rate_override")
@SQLRestriction("deleted = false")
public class DailyRateOverride extends AuditableEntity {

  @Id private UUID id;
  private LocalDate rateDate;
  private String currency;
  private BigDecimal rate;
  private String setBy;
  private Instant setAt;

  protected DailyRateOverride() {}

  public DailyRateOverride(LocalDate rateDate, String currency) {
    this.id = UUID.randomUUID();
    this.rateDate = rateDate;
    this.currency = currency;
  }

  /** Kuru verir; kimin ve ne zaman verdiği saklanır. */
  public void set(BigDecimal rate, String setBy, Instant setAt) {
    this.rate = rate;
    this.setBy = setBy;
    this.setAt = setAt;
  }

  public UUID getId() {
    return id;
  }

  public LocalDate getRateDate() {
    return rateDate;
  }

  public String getCurrency() {
    return currency;
  }

  public BigDecimal getRate() {
    return rate;
  }

  public String getSetBy() {
    return setBy;
  }

  public Instant getSetAt() {
    return setAt;
  }
}
