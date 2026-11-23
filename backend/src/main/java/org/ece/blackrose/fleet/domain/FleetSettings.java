package org.ece.blackrose.fleet.domain;

import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentPolicy;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;

/** Firma başına tek satırlık filo ayarları. */
@Entity
@Table(name = "fleet_settings")
public class FleetSettings extends AuditableEntity {

  public static final int SINGLETON_ID = 1;

  @Id private Integer id;

  @Enumerated(EnumType.STRING)
  private DocumentPolicy documentPolicy;

  @Convert(converter = DocumentTypeSetConverter.class)
  private Set<DocumentType> requiredVehicleDocuments;

  @Convert(converter = DocumentTypeSetConverter.class)
  private Set<DocumentType> requiredDriverDocuments;

  private boolean personnelDocumentsRequired;
  private int reminderDays;
  private boolean reminderEmail;

  /** Anormal tüketim eşiği (%, P7-B1): ortalamanın bu oran üstü anomali; varsayılan 25. */
  private BigDecimal fuelAnomalyPct = new BigDecimal("25");

  protected FleetSettings() {}

  public BigDecimal getFuelAnomalyPct() {
    return fuelAnomalyPct;
  }

  public void setFuelAnomalyPct(BigDecimal fuelAnomalyPct) {
    this.fuelAnomalyPct = fuelAnomalyPct;
  }

  public void update(
      DocumentPolicy documentPolicy,
      Collection<DocumentType> requiredVehicleDocuments,
      Collection<DocumentType> requiredDriverDocuments,
      boolean personnelDocumentsRequired,
      int reminderDays,
      boolean reminderEmail) {
    this.documentPolicy = documentPolicy;
    this.requiredVehicleDocuments = copy(requiredVehicleDocuments);
    this.requiredDriverDocuments = copy(requiredDriverDocuments);
    this.personnelDocumentsRequired = personnelDocumentsRequired;
    this.reminderDays = reminderDays;
    this.reminderEmail = reminderEmail;
  }

  private static Set<DocumentType> copy(Collection<DocumentType> types) {
    return types.isEmpty() ? EnumSet.noneOf(DocumentType.class) : EnumSet.copyOf(types);
  }

  /** Konu için zorunlu belge kümesi (sıralı). */
  public Set<DocumentType> requiredFor(SubjectType subject) {
    return subject == SubjectType.VEHICLE
        ? getRequiredVehicleDocuments()
        : getRequiredDriverDocuments();
  }

  public DocumentPolicy getDocumentPolicy() {
    return documentPolicy;
  }

  public boolean isBlockOnExpired() {
    return documentPolicy == DocumentPolicy.BLOCK;
  }

  public Set<DocumentType> getRequiredVehicleDocuments() {
    return copy(requiredVehicleDocuments);
  }

  public Set<DocumentType> getRequiredDriverDocuments() {
    return copy(requiredDriverDocuments);
  }

  public boolean isPersonnelDocumentsRequired() {
    return personnelDocumentsRequired;
  }

  public boolean isReminderEmail() {
    return reminderEmail;
  }

  public int getReminderDays() {
    return reminderDays;
  }
}
