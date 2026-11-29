package org.ece.blackrose.common.changelog;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.hibernate.annotations.SQLRestriction;

/**
 * Araç, sürücü ve tarife için alan düzeyi değişiklik günlüğü satırı (P9-B1, 05 §1.11): alan,
 * eski/yeni değer; kim/ne zaman denetimden. Kişisel alanda değer yazılmaz. Satırlar silinmez.
 */
@Entity
@Table(name = "entity_change_log")
@SQLRestriction("deleted = false")
public class EntityChangeLog extends AuditableEntity {

  @Id private UUID id;

  @Enumerated(EnumType.STRING)
  private ChangeSubject entityType;

  private UUID entityId;
  private String field;
  private String oldValue;
  private String newValue;

  @Enumerated(EnumType.STRING)
  private Sensitivity sensitivity;

  protected EntityChangeLog() {}

  EntityChangeLog(
      ChangeSubject entityType,
      UUID entityId,
      String field,
      String oldValue,
      String newValue,
      Sensitivity sensitivity) {
    this.id = UUID.randomUUID();
    this.entityType = entityType;
    this.entityId = entityId;
    this.field = field;
    this.oldValue = oldValue;
    this.newValue = newValue;
    this.sensitivity = sensitivity;
  }

  public UUID getId() {
    return id;
  }

  public ChangeSubject getEntityType() {
    return entityType;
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

  public Sensitivity getSensitivity() {
    return sensitivity;
  }
}
