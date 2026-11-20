package org.ece.blackrose.shipment.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ChangeEntity;
import org.hibernate.annotations.SQLRestriction;

/**
 * Sefer değişiklik günlüğü satırı (DA-1 1.1): alan, eski/yeni değer, neden; kim/ne zaman
 * denetimden.
 */
@Entity
@Table(name = "shipment_change_log")
@SQLRestriction("deleted = false")
public class ShipmentChangeLog extends AuditableEntity {

  @Id private UUID id;
  private UUID shipmentId;

  @Enumerated(EnumType.STRING)
  private ChangeEntity entity;

  private UUID entityId;
  private String field;
  private String oldValue;
  private String newValue;
  private String reason;

  protected ShipmentChangeLog() {}

  public ShipmentChangeLog(
      UUID shipmentId,
      ChangeEntity entity,
      UUID entityId,
      String field,
      String oldValue,
      String newValue,
      String reason) {
    this.id = UUID.randomUUID();
    this.shipmentId = shipmentId;
    this.entity = entity;
    this.entityId = entityId;
    this.field = field;
    this.oldValue = oldValue;
    this.newValue = newValue;
    this.reason = reason;
  }

  public UUID getId() {
    return id;
  }

  public UUID getShipmentId() {
    return shipmentId;
  }

  public ChangeEntity getEntity() {
    return entity;
  }

  public UUID getEntityId() {
    return entityId;
  }

  public String getField() {
    return field;
  }

  public String getOldValue() {
    return oldValue;
  }

  public String getNewValue() {
    return newValue;
  }

  public String getReason() {
    return reason;
  }
}
