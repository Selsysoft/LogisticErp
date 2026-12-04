package org.ece.blackrose.personnel.salary;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

  @Enumerated(EnumType.STRING)
  private PayModel payModel = PayModel.MONTHLY;

  private BigDecimal tripFee;
  private String tripFeeCurrency;

  /**
   * Ödeme modeli (DA-20b P3, V104). MONTHLY: resmi + elden aylık maaş (varsayılan). TRIP_FEE: ücret
   * her şey dahil; teslim edilen her sefer {@code tripFee} ({@code tripFeeCurrency}) hak ediş,
   * resmi maaş ({@code currency}) bankadan ödendiği günün kuruyla hak edişten düşülür (DA-23),
   * elden 0.
   */
  public enum PayModel {
    MONTHLY,
    TRIP_FEE
  }

  protected SalaryDefinition() {}

  /**
   * Sefer ücretli tanım (DA-20b P3); {@code tripFee} boşsa aylık model. {@code tripFeeCurrency}
   * boşsa maaş parası.
   */
  public SalaryDefinition(
      UUID personnelId,
      UUID companyId,
      BigDecimal officialNet,
      BigDecimal cashNet,
      String currency,
      LocalDate validFrom,
      LocalDate validTo,
      BigDecimal tripFee,
      String tripFeeCurrency) {
    this(personnelId, companyId, officialNet, cashNet, currency, validFrom, validTo);
    if (tripFee != null) {
      this.payModel = PayModel.TRIP_FEE;
      this.tripFee = tripFee;
      this.tripFeeCurrency = tripFeeCurrency == null ? currency : tripFeeCurrency;
    }
  }

  public PayModel getPayModel() {
    return payModel;
  }

  public BigDecimal getTripFee() {
    return tripFee;
  }

  /** Sefer ücretinin parası (DA-23); aylık modelde boş. */
  public String getTripFeeCurrency() {
    return tripFeeCurrency == null ? null : tripFeeCurrency.trim();
  }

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
