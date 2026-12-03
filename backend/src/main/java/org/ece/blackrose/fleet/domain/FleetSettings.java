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
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleKind;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostAllocation;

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

  /** Dorsenin zorunlu belge kümesi (Paket 15 K3, V91); varsayılan muayene, kasko, CMR. */
  @Convert(converter = DocumentTypeSetConverter.class)
  private Set<DocumentType> requiredTrailerDocuments;

  /** Kritik eşik (gün, V91): bitişe bu kadar ya da daha az gün kalan belge kırmızıdır. */
  private int criticalDays = 7;

  private boolean personnelDocumentsRequired;
  private int reminderDays;
  private boolean reminderEmail;

  /** Anormal tüketim eşiği (%, P7-B1): ortalamanın bu oran üstü anomali; varsayılan 25. */
  private BigDecimal fuelAnomalyPct = new BigDecimal("25");

  /**
   * Km oranlı yakıt payı sefer kârına girer mi (Paket 16b, V95); varsayılan açık. Kapalıyken sefer
   * kârında yalnız sefere doğrudan bağlı yakıt sayılır.
   */
  private boolean fuelAllocationToTrips = true;

  /** Sabit giderin tura dağıtımı (K12b, V100); varsayılan TOUR_MONTHLY (müşteri yöntemi). */
  @Enumerated(EnumType.STRING)
  private FixedCostAllocation fixedCostAllocation = FixedCostAllocation.TOUR_MONTHLY;

  /** Dinlenme eşiği (gün, V100): önceki turla arası bundan kısaysa boş günler tura eklenir. */
  private int restGapDays = 5;

  protected FleetSettings() {}

  public FixedCostAllocation getFixedCostAllocation() {
    return fixedCostAllocation == null ? FixedCostAllocation.TOUR_MONTHLY : fixedCostAllocation;
  }

  public int getRestGapDays() {
    return restGapDays;
  }

  /** Sabit gider dağıtım ayarı (K12b). */
  public void updateFixedCostAllocation(FixedCostAllocation allocation, int restGapDays) {
    this.fixedCostAllocation = allocation;
    this.restGapDays = restGapDays;
  }

  public boolean isFuelAllocationToTrips() {
    return fuelAllocationToTrips;
  }

  public void setFuelAllocationToTrips(boolean fuelAllocationToTrips) {
    this.fuelAllocationToTrips = fuelAllocationToTrips;
  }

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

  /** Dorse kümesi ve kritik eşik (Paket 15 K3); ayrı tutulur, eski çağrılar etkilenmez. */
  public void updateTrailer(Collection<DocumentType> requiredTrailerDocuments, int criticalDays) {
    this.requiredTrailerDocuments = copy(requiredTrailerDocuments);
    this.criticalDays = criticalDays;
  }

  private static Set<DocumentType> copy(Collection<DocumentType> types) {
    return types.isEmpty() ? EnumSet.noneOf(DocumentType.class) : EnumSet.copyOf(types);
  }

  /** Aracın türüne göre zorunlu belge kümesi: dorse ayrı kümeyi, diğerleri araç kümesini alır. */
  public Set<DocumentType> requiredForVehicle(VehicleKind kind) {
    return kind == VehicleKind.TRAILER
        ? getRequiredTrailerDocuments()
        : getRequiredVehicleDocuments();
  }

  public Set<DocumentType> getRequiredTrailerDocuments() {
    return requiredTrailerDocuments == null
        ? EnumSet.noneOf(DocumentType.class)
        : copy(requiredTrailerDocuments);
  }

  public int getCriticalDays() {
    return criticalDays;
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
