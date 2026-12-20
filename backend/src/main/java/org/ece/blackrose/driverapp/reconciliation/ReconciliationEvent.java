package org.ece.blackrose.driverapp.reconciliation;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Ayrılış mutabakatı olayı (sofor.md §13, SFR-F11-002): ekleme-yalnız. Durum, şoförün son olayıdır;
 * bakiye saklanmaz.
 */
@Entity
@Table(name = "driver_reconciliation_event")
public class ReconciliationEvent {

  public enum Kind {
    REQUESTED,
    AGREED,
    DISPUTED
  }

  @Id private UUID id;
  private UUID clientId;
  private UUID driverId;

  @Enumerated(EnumType.STRING)
  private Kind kind;

  private String note;
  private UUID userId;
  private Instant createdAt;

  protected ReconciliationEvent() {}

  public ReconciliationEvent(
      UUID clientId, UUID driverId, Kind kind, String note, UUID userId, Instant at) {
    this.id = UUID.randomUUID();
    this.clientId = clientId;
    this.driverId = driverId;
    this.kind = kind;
    this.note = note;
    this.userId = userId;
    this.createdAt = at;
  }

  public UUID getId() {
    return id;
  }

  public UUID getClientId() {
    return clientId;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public Kind getKind() {
    return kind;
  }

  public String getNote() {
    return note;
  }

  public UUID getUserId() {
    return userId;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
