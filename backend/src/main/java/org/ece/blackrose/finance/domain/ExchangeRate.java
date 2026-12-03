package org.ece.blackrose.finance.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * 1 birim dövizin TL karşılığı. Tüm tenantlar için ortaktır. {@code rate} TCMB döviz alış, {@code
 * sellingRate} döviz satış (DA 11.21; admin V15 öncesi kayıtlarda null).
 */
@Entity
@Table(name = "exchange_rate", schema = "admin")
public class ExchangeRate {

  @Id private UUID id;
  private String currency;
  private LocalDate rateDate;
  private BigDecimal rate;
  private BigDecimal sellingRate;
  private String source;
  private Instant createdAt;

  protected ExchangeRate() {}

  public ExchangeRate(String currency, LocalDate rateDate, BigDecimal rate, String source) {
    this(currency, rateDate, rate, null, source);
  }

  public ExchangeRate(
      String currency, LocalDate rateDate, BigDecimal rate, BigDecimal sellingRate, String source) {
    this.id = UUID.randomUUID();
    this.currency = currency;
    this.rateDate = rateDate;
    this.rate = rate;
    this.sellingRate = sellingRate;
    this.source = source;
    this.createdAt = Instant.now();
  }

  public String getCurrency() {
    return currency;
  }

  public LocalDate getRateDate() {
    return rateDate;
  }

  public BigDecimal getRate() {
    return rate;
  }

  public BigDecimal getSellingRate() {
    return sellingRate;
  }

  public String getSource() {
    return source;
  }
}
