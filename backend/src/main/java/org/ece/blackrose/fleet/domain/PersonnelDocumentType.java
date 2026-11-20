package org.ece.blackrose.fleet.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.hibernate.annotations.SQLRestriction;

/**
 * Kullanıcı tanımlı personel belge tipi (takograf kartı, adli sicil, iş sözleşmesi, SGK girişi …).
 * Süresiz tipte ({@code hasExpiry = false}) belge bitiş tarihi taşımaz; {@code required} eksikse
 * listede rozet çıkar; {@code driverOnly} yalnız sürücülerde istenir. Kod değişmez.
 */
@Entity
@Table(name = "personnel_document_type")
@SQLRestriction("deleted = false")
public class PersonnelDocumentType extends AuditableEntity {

  @Id private UUID id;
  private String code;
  private String name;
  private boolean hasExpiry;
  private int warningDays;
  private boolean required;
  private boolean driverOnly;
  private boolean active;

  protected PersonnelDocumentType() {}

  public PersonnelDocumentType(
      String code,
      String name,
      boolean hasExpiry,
      int warningDays,
      boolean required,
      boolean driverOnly) {
    this.id = UUID.randomUUID();
    this.code = code;
    update(name, hasExpiry, warningDays, required, driverOnly, true);
  }

  public final void update(
      String name,
      boolean hasExpiry,
      int warningDays,
      boolean required,
      boolean driverOnly,
      boolean active) {
    this.name = name;
    this.hasExpiry = hasExpiry;
    this.warningDays = warningDays;
    this.required = required;
    this.driverOnly = driverOnly;
    this.active = active;
  }

  public UUID getId() {
    return id;
  }

  public String getCode() {
    return code;
  }

  public String getName() {
    return name;
  }

  public boolean isHasExpiry() {
    return hasExpiry;
  }

  public int getWarningDays() {
    return warningDays;
  }

  public boolean isRequired() {
    return required;
  }

  public boolean isDriverOnly() {
    return driverOnly;
  }

  public boolean isActive() {
    return active;
  }
}
