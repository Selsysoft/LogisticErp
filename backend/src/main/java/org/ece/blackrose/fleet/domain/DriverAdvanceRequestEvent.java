package org.ece.blackrose.fleet.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceAction;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceStatus;

/** Avans talebinin durum geçişi; yalnız eklenir. */
@Entity
@Table(name = "driver_advance_request_event")
public class DriverAdvanceRequestEvent extends AuditableEntity {

  @Id private UUID id;
  private UUID requestId;

  @Enumerated(EnumType.STRING)
  private AdvanceAction action;

  @Enumerated(EnumType.STRING)
  private AdvanceStatus fromStatus;

  @Enumerated(EnumType.STRING)
  private AdvanceStatus toStatus;

  private String note;
  private UUID userId;

  protected DriverAdvanceRequestEvent() {}

  public DriverAdvanceRequestEvent(
      UUID requestId,
      AdvanceAction action,
      AdvanceStatus fromStatus,
      AdvanceStatus toStatus,
      String note,
      UUID userId) {
    this.id = UUID.randomUUID();
    this.requestId = requestId;
    this.action = action;
    this.fromStatus = fromStatus;
    this.toStatus = toStatus;
    this.note = note;
    this.userId = userId;
  }

  public UUID getId() {
    return id;
  }

  public UUID getRequestId() {
    return requestId;
  }

  public AdvanceAction getAction() {
    return action;
  }

  public AdvanceStatus getFromStatus() {
    return fromStatus;
  }

  public AdvanceStatus getToStatus() {
    return toStatus;
  }

  public String getNote() {
    return note;
  }

  public UUID getUserId() {
    return userId;
  }
}
