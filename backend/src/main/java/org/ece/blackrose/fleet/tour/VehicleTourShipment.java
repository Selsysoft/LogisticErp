package org.ece.blackrose.fleet.tour;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.hibernate.annotations.SQLRestriction;

/** Tur ↔ sefer bağı; bir sefer en çok bir turda (vehicle_tour_shipment_uq). Çözme: deleted. */
@Entity
@Table(name = "vehicle_tour_shipment")
@SQLRestriction("deleted = false")
public class VehicleTourShipment extends AuditableEntity {

  @Id private UUID id;
  private UUID tourId;
  private UUID shipmentId;

  protected VehicleTourShipment() {}

  public VehicleTourShipment(UUID tourId, UUID shipmentId) {
    this.id = UUID.randomUUID();
    this.tourId = tourId;
    this.shipmentId = shipmentId;
  }

  public UUID getId() {
    return id;
  }

  public UUID getTourId() {
    return tourId;
  }

  public UUID getShipmentId() {
    return shipmentId;
  }
}
