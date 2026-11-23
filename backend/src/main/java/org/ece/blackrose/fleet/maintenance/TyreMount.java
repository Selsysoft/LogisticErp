package org.ece.blackrose.fleet.maintenance;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.hibernate.annotations.SQLRestriction;

/** Lastiğin bir araca takılıp sökülmesi (P7-B5); sökülmemişse açık takmadır. */
@Entity
@Table(name = "tyre_mount")
@SQLRestriction("deleted = false")
public class TyreMount extends AuditableEntity {

  @Id private UUID id;
  private UUID tyreId;
  private UUID vehicleId;
  private LocalDate mountedOn;
  private BigDecimal mountKm;
  private String position;
  private LocalDate removedOn;
  private BigDecimal removeKm;

  protected TyreMount() {}

  public TyreMount(
      UUID tyreId, UUID vehicleId, LocalDate mountedOn, BigDecimal mountKm, String position) {
    this.id = UUID.randomUUID();
    this.tyreId = tyreId;
    this.vehicleId = vehicleId;
    this.mountedOn = mountedOn;
    this.mountKm = mountKm;
    this.position = position;
  }

  public void remove(LocalDate on, BigDecimal km) {
    this.removedOn = on;
    this.removeKm = km;
  }

  public boolean isOpen() {
    return removedOn == null;
  }

  public UUID getId() {
    return id;
  }

  public UUID getTyreId() {
    return tyreId;
  }

  public UUID getVehicleId() {
    return vehicleId;
  }

  public LocalDate getMountedOn() {
    return mountedOn;
  }

  public BigDecimal getMountKm() {
    return mountKm;
  }

  public String getPosition() {
    return position;
  }

  public LocalDate getRemovedOn() {
    return removedOn;
  }

  public BigDecimal getRemoveKm() {
    return removeKm;
  }
}
