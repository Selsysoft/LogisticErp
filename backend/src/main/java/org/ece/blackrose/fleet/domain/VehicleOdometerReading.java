package org.ece.blackrose.fleet.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.fleet.domain.FleetTypes.OdometerSource;
import org.hibernate.annotations.SQLRestriction;

/** Aracın km sayacı geçmişi; güncel değer {@link Vehicle#getOdometerKm()}. */
@Entity
@Table(name = "vehicle_odometer_reading")
@SQLRestriction("deleted = false")
public class VehicleOdometerReading extends AuditableEntity {

  @Id private UUID id;
  private UUID vehicleId;
  private LocalDate readingDate;
  private BigDecimal odometerKm;

  @Enumerated(EnumType.STRING)
  private OdometerSource source;

  private UUID shipmentLegId;
  private String note;

  protected VehicleOdometerReading() {}

  public VehicleOdometerReading(
      UUID vehicleId,
      LocalDate readingDate,
      BigDecimal odometerKm,
      OdometerSource source,
      UUID shipmentLegId,
      String note) {
    this.id = UUID.randomUUID();
    this.vehicleId = vehicleId;
    this.readingDate = readingDate;
    this.odometerKm = odometerKm;
    this.source = source;
    this.shipmentLegId = shipmentLegId;
    this.note = note;
  }

  public UUID getId() {
    return id;
  }

  public UUID getVehicleId() {
    return vehicleId;
  }

  public LocalDate getReadingDate() {
    return readingDate;
  }

  public BigDecimal getOdometerKm() {
    return odometerKm;
  }

  public OdometerSource getSource() {
    return source;
  }

  public UUID getShipmentLegId() {
    return shipmentLegId;
  }

  public String getNote() {
    return note;
  }
}
