package org.ece.blackrose.fleet.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.fleet.domain.FleetTypes.OperationStatus;
import org.hibernate.annotations.SQLRestriction;

/**
 * Aracın elle yazılmış operasyon durumu (EMPTY_RETURN / AT_GARAGE); araç başına tek etkin satır.
 */
@Entity
@Table(name = "vehicle_operation_status")
@SQLRestriction("deleted = false")
public class VehicleOperationOverride extends AuditableEntity {

  @Id private UUID id;
  private UUID vehicleId;

  @Enumerated(EnumType.STRING)
  private OperationStatus status;

  private String note;
  private Instant setAt;

  protected VehicleOperationOverride() {}

  public VehicleOperationOverride(
      UUID vehicleId, OperationStatus status, String note, Instant setAt) {
    this.id = UUID.randomUUID();
    this.vehicleId = vehicleId;
    change(status, note, setAt);
  }

  public final void change(OperationStatus status, String note, Instant setAt) {
    this.status = status;
    this.note = note;
    this.setAt = setAt;
  }

  public UUID getVehicleId() {
    return vehicleId;
  }

  public OperationStatus getStatus() {
    return status;
  }

  public String getNote() {
    return note;
  }

  public Instant getSetAt() {
    return setAt;
  }
}
