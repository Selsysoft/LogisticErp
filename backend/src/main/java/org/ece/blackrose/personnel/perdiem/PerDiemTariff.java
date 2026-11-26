package org.ece.blackrose.personnel.perdiem;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.TariffKind;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.TariffScope;
import org.hibernate.annotations.SQLRestriction;

/** Şirket + kapsam başına geçerlilik tarihli harcırah tarifesi (P8-B3, V78). */
@Entity
@Table(name = "per_diem_tariff")
@SQLRestriction("deleted = false")
public class PerDiemTariff extends AuditableEntity {

  @Id private UUID id;
  private UUID companyId;

  @Enumerated(EnumType.STRING)
  private TariffKind kind;

  @Enumerated(EnumType.STRING)
  private TariffScope scope;

  private BigDecimal amount;
  private String currency;
  private LocalDate validFrom;
  private LocalDate validTo;
  private String note;

  protected PerDiemTariff() {}

  public PerDiemTariff(UUID companyId) {
    this.id = UUID.randomUUID();
    this.companyId = companyId;
  }

  void apply(
      UUID companyId,
      TariffKind kind,
      TariffScope scope,
      BigDecimal amount,
      String currency,
      LocalDate validFrom,
      LocalDate validTo,
      String note) {
    this.companyId = companyId;
    this.kind = kind;
    this.scope = scope;
    this.amount = amount;
    this.currency = currency;
    this.validFrom = validFrom;
    this.validTo = validTo;
    this.note = note;
  }

  /** Açık uçlu kaydı verilen günde kapatır (yeni tarife ertesi gün başlar). */
  void closeAt(LocalDate lastDay) {
    this.validTo = lastDay;
  }

  public UUID getId() {
    return id;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public TariffKind getKind() {
    return kind;
  }

  public TariffScope getScope() {
    return scope;
  }

  public BigDecimal getAmount() {
    return amount;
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

  public String getNote() {
    return note;
  }
}
