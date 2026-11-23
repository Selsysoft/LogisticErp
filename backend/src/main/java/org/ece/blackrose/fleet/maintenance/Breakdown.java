package org.ece.blackrose.fleet.maintenance;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.BreakdownLocation;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.BreakdownType;
import org.hibernate.annotations.SQLRestriction;

/**
 * Arıza/duruş kaydı (P7-B5). Duruş olay zamanından servisten çıkışa kadar sürer; çıkış yoksa
 * sürüyordur ve araç müsait değildir.
 */
@Entity
@Table(name = "vehicle_breakdown")
@SQLRestriction("deleted = false")
public class Breakdown extends AuditableEntity {

  /** Kaydın alanları (oluşturma ve güncelleme). */
  @Schema(name = "BreakdownDetails")
  public record Details(
      UUID branchId,
      UUID vehicleId,
      BreakdownType type,
      Instant occurredAt,
      BreakdownLocation locationKind,
      String location,
      Instant serviceInAt,
      Instant serviceOutAt,
      UUID shipmentId,
      String description) {}

  @Id private UUID id;
  private UUID branchId;
  private UUID vehicleId;

  @Enumerated(EnumType.STRING)
  @Column(name = "breakdown_type")
  private BreakdownType type;

  private Instant occurredAt;

  @Enumerated(EnumType.STRING)
  private BreakdownLocation locationKind;

  private String location;
  private Instant serviceInAt;
  private Instant serviceOutAt;
  private UUID shipmentId;
  private String description;

  protected Breakdown() {}

  public Breakdown(Details details) {
    this.id = UUID.randomUUID();
    update(details);
  }

  public final void update(Details details) {
    this.branchId = details.branchId();
    this.vehicleId = details.vehicleId();
    this.type = details.type();
    this.occurredAt = details.occurredAt();
    this.locationKind = details.locationKind();
    this.location = details.location();
    this.serviceInAt = details.serviceInAt();
    this.serviceOutAt = details.serviceOutAt();
    this.shipmentId = details.shipmentId();
    this.description = details.description();
  }

  public UUID getId() {
    return id;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public UUID getVehicleId() {
    return vehicleId;
  }

  public BreakdownType getType() {
    return type;
  }

  public Instant getOccurredAt() {
    return occurredAt;
  }

  public BreakdownLocation getLocationKind() {
    return locationKind;
  }

  public String getLocation() {
    return location;
  }

  public Instant getServiceInAt() {
    return serviceInAt;
  }

  public Instant getServiceOutAt() {
    return serviceOutAt;
  }

  public UUID getShipmentId() {
    return shipmentId;
  }

  public String getDescription() {
    return description;
  }
}
