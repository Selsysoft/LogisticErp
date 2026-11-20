package org.ece.blackrose.fleet.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.hibernate.annotations.SQLRestriction;

/**
 * Aracın sorumlu sürücüsü (geçerlilik tarihli). {@code validTo} boş = güncel eşleme; geçmiş
 * silinmez, kapanır. Çakışan aralık serviste reddedilir.
 */
@Entity
@Table(name = "vehicle_driver_assignment")
@SQLRestriction("deleted = false")
public class VehicleDriverAssignment extends AuditableEntity {

  @Id private UUID id;
  private UUID vehicleId;
  private UUID driverId;
  private LocalDate validFrom;
  private LocalDate validTo;
  private String note;

  protected VehicleDriverAssignment() {}

  public VehicleDriverAssignment(UUID vehicleId, UUID driverId, LocalDate validFrom, String note) {
    this.id = UUID.randomUUID();
    this.vehicleId = vehicleId;
    this.driverId = driverId;
    this.validFrom = validFrom;
    this.note = note;
  }

  /** Eşlemeyi verilen günle (dahil) kapatır. */
  public void close(LocalDate validTo) {
    if (validTo == null || validTo.isBefore(validFrom)) {
      throw new IllegalArgumentException("Bitiş tarihi başlangıçtan önce olamaz.");
    }
    this.validTo = validTo;
  }

  public boolean isCurrent() {
    return validTo == null;
  }

  public UUID getId() {
    return id;
  }

  public UUID getVehicleId() {
    return vehicleId;
  }

  public UUID getDriverId() {
    return driverId;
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
