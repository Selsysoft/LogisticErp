package org.ece.blackrose.personnel.deduction;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.personnel.deduction.DeductionTypes.StandingKind;

/** Sürekli kesinti bilgisi (K9, 9.9): yalnız hatırlatma; hesaba ve deftere girmez. */
@Entity
@Table(name = "personnel_standing_deduction")
public class StandingDeduction extends AuditableEntity {

  @Id private UUID id;
  private UUID personnelId;

  @Enumerated(EnumType.STRING)
  private StandingKind kind;

  private BigDecimal monthlyAmount;
  private String currency;
  private String fileNo;
  private String description;
  private String startPeriod;
  private String endPeriod;
  private boolean active;

  protected StandingDeduction() {}

  public StandingDeduction(UUID personnelId) {
    this.id = UUID.randomUUID();
    this.personnelId = personnelId;
    this.active = true;
  }

  @SuppressWarnings("java:S107")
  public void update(
      StandingKind kind,
      BigDecimal monthlyAmount,
      String currency,
      String fileNo,
      String description,
      String startPeriod,
      String endPeriod,
      boolean active) {
    this.kind = kind;
    this.monthlyAmount = monthlyAmount;
    this.currency = currency;
    this.fileNo = fileNo;
    this.description = description;
    this.startPeriod = startPeriod;
    this.endPeriod = endPeriod;
    this.active = active;
  }

  /** Dönemde etkin mi (etkin + başlangıç/bitiş dönemi aralığında). */
  public boolean appliesTo(String period) {
    return active
        && (startPeriod == null || startPeriod.compareTo(period) <= 0)
        && (endPeriod == null || endPeriod.compareTo(period) >= 0);
  }

  public UUID getId() {
    return id;
  }

  public UUID getPersonnelId() {
    return personnelId;
  }

  public StandingKind getKind() {
    return kind;
  }

  public BigDecimal getMonthlyAmount() {
    return monthlyAmount;
  }

  public String getCurrency() {
    return currency;
  }

  public String getFileNo() {
    return fileNo;
  }

  public String getDescription() {
    return description;
  }

  public String getStartPeriod() {
    return startPeriod;
  }

  public String getEndPeriod() {
    return endPeriod;
  }

  public boolean isActive() {
    return active;
  }
}
