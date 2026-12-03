package org.ece.blackrose.reporting.subscription;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.reporting.subscription.SubscriptionTypes.ReportFrequency;
import org.ece.blackrose.reporting.subscription.SubscriptionTypes.SubscribedReport;
import org.hibernate.annotations.SQLRestriction;

/**
 * Kullanıcının zamanlanmış rapor e-postası aboneliği (DA R.86, V99). Rapor beyaz listeden; süzgeç
 * şirket, iş yeri ve geriye dönük gün sayısı. Yetkisi düşerse pasife alınır ({@code
 * deactivatedReason}).
 */
@Entity
@Table(name = "report_subscription")
@SQLRestriction("deleted = false")
public class ReportSubscription extends AuditableEntity {

  @Id private UUID id;
  private UUID userId;

  @Enumerated(EnumType.STRING)
  private SubscribedReport reportKey;

  private UUID companyId;
  private UUID branchId;
  private int periodDays;
  private String format;

  @Enumerated(EnumType.STRING)
  private ReportFrequency frequency;

  private Integer dayOfWeek;
  private Integer dayOfMonth;
  private int sendHour;
  private boolean active;
  private Instant lastSentAt;
  private String deactivatedReason;

  protected ReportSubscription() {}

  public ReportSubscription(UUID userId) {
    this.id = UUID.randomUUID();
    this.userId = userId;
    this.active = true;
  }

  @SuppressWarnings("java:S107")
  public void update(
      SubscribedReport reportKey,
      UUID companyId,
      UUID branchId,
      int periodDays,
      String format,
      ReportFrequency frequency,
      Integer dayOfWeek,
      Integer dayOfMonth,
      int sendHour,
      boolean active) {
    this.reportKey = reportKey;
    this.companyId = companyId;
    this.branchId = branchId;
    this.periodDays = periodDays;
    this.format = format;
    this.frequency = frequency;
    this.dayOfWeek = dayOfWeek;
    this.dayOfMonth = dayOfMonth;
    this.sendHour = sendHour;
    if (active && !this.active) {
      this.deactivatedReason = null;
    }
    this.active = active;
  }

  public void sent(Instant at) {
    this.lastSentAt = at;
  }

  public void deactivate(String reason) {
    this.active = false;
    this.deactivatedReason = reason;
  }

  public UUID getId() {
    return id;
  }

  public UUID getUserId() {
    return userId;
  }

  public SubscribedReport getReportKey() {
    return reportKey;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public int getPeriodDays() {
    return periodDays;
  }

  public String getFormat() {
    return format;
  }

  public ReportFrequency getFrequency() {
    return frequency;
  }

  public Integer getDayOfWeek() {
    return dayOfWeek;
  }

  public Integer getDayOfMonth() {
    return dayOfMonth;
  }

  public int getSendHour() {
    return sendHour;
  }

  public boolean isActive() {
    return active;
  }

  public Instant getLastSentAt() {
    return lastSentAt;
  }

  public String getDeactivatedReason() {
    return deactivatedReason;
  }
}
