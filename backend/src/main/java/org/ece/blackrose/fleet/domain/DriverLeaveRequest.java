package org.ece.blackrose.fleet.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceChannel;
import org.ece.blackrose.fleet.domain.DriverLeaveTypes.LeaveStatus;
import org.ece.blackrose.fleet.domain.DriverLeaveTypes.LeaveType;

/**
 * Sürücü izin talebi (P4b-B2b). "İzinde" bilgisi saklanmaz; bugünü kapsayan onaylı talepten
 * türetilir. Durum geçişleri servistedir.
 */
@Entity
@Table(name = "driver_leave_request")
public class DriverLeaveRequest extends AuditableEntity {

  @Id private UUID id;
  private UUID driverId;
  private UUID companyId;
  private UUID branchId;

  @Enumerated(EnumType.STRING)
  private LeaveType leaveType;

  private LocalDate startDate;
  private LocalDate endDate;
  private String reason;

  @Enumerated(EnumType.STRING)
  private AdvanceChannel channel;

  @Enumerated(EnumType.STRING)
  private LeaveStatus status;

  private String rejectReason;
  private String clientKey;
  private UUID requestedByUserId;
  private Instant requestedAt;
  private UUID decidedByUserId;
  private Instant decidedAt;

  @Version private Long version;

  protected DriverLeaveRequest() {}

  @SuppressWarnings("java:S107")
  public DriverLeaveRequest(
      Driver driver,
      UUID companyId,
      LeaveType leaveType,
      LocalDate startDate,
      LocalDate endDate,
      String reason,
      AdvanceChannel channel,
      String clientKey,
      UUID requestedBy) {
    this.id = UUID.randomUUID();
    this.driverId = driver.getId();
    this.branchId = driver.getBranchId();
    this.companyId = companyId;
    this.leaveType = leaveType;
    this.startDate = startDate;
    this.endDate = endDate;
    this.reason = reason;
    this.channel = channel;
    this.clientKey = clientKey;
    this.requestedByUserId = requestedBy;
    this.requestedAt = Instant.now();
    this.status = LeaveStatus.SUBMITTED;
  }

  public void approve(UUID user) {
    this.status = LeaveStatus.APPROVED;
    this.decidedByUserId = user;
    this.decidedAt = Instant.now();
  }

  public void reject(UUID user, String reason) {
    this.status = LeaveStatus.REJECTED;
    this.rejectReason = reason;
    this.decidedByUserId = user;
    this.decidedAt = Instant.now();
  }

  public void cancel() {
    this.status = LeaveStatus.CANCELLED;
  }

  /** İki uç dahil takvim günü. */
  public int getDays() {
    return (int) ChronoUnit.DAYS.between(startDate, endDate) + 1;
  }

  public UUID getId() {
    return id;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public LeaveType getLeaveType() {
    return leaveType;
  }

  public LocalDate getStartDate() {
    return startDate;
  }

  public LocalDate getEndDate() {
    return endDate;
  }

  public String getReason() {
    return reason;
  }

  public AdvanceChannel getChannel() {
    return channel;
  }

  public LeaveStatus getStatus() {
    return status;
  }

  public String getRejectReason() {
    return rejectReason;
  }

  public String getClientKey() {
    return clientKey;
  }

  public UUID getRequestedByUserId() {
    return requestedByUserId;
  }

  public Instant getRequestedAt() {
    return requestedAt;
  }

  public UUID getDecidedByUserId() {
    return decidedByUserId;
  }

  public Instant getDecidedAt() {
    return decidedAt;
  }
}
