package org.ece.blackrose.fleet.tour;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.fleet.tour.TourTypes.EntitlementKind;
import org.hibernate.annotations.SQLRestriction;

/**
 * Turun ek hak ediş satırı (sefer ücreti, yemek, karne, T1 …). Yalnız tur hesabında kullanılır;
 * cari hareketi yazmaz. {@code paidByCompany}: şirketin doğrudan ödediği kalem şoföre ödenecekten
 * düşer.
 */
@Entity
@Table(name = "vehicle_tour_entitlement")
@SQLRestriction("deleted = false")
public class VehicleTourEntitlement extends AuditableEntity {

  @Id private UUID id;
  private UUID tourId;
  private UUID companyId;

  @Enumerated(EnumType.STRING)
  private EntitlementKind kind;

  private BigDecimal amount;
  private String currency;
  private LocalDate entitlementDate;
  private boolean paidByCompany;
  private String note;

  protected VehicleTourEntitlement() {}

  @SuppressWarnings("java:S107")
  public VehicleTourEntitlement(
      UUID tourId,
      UUID companyId,
      EntitlementKind kind,
      BigDecimal amount,
      String currency,
      LocalDate entitlementDate,
      boolean paidByCompany,
      String note) {
    this.id = UUID.randomUUID();
    this.tourId = tourId;
    this.companyId = companyId;
    this.kind = kind;
    this.amount = amount;
    this.currency = currency;
    this.entitlementDate = entitlementDate;
    this.paidByCompany = paidByCompany;
    this.note = note;
  }

  public UUID getId() {
    return id;
  }

  public UUID getTourId() {
    return tourId;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public EntitlementKind getKind() {
    return kind;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getCurrency() {
    return currency;
  }

  public LocalDate getEntitlementDate() {
    return entitlementDate;
  }

  public boolean isPaidByCompany() {
    return paidByCompany;
  }

  public String getNote() {
    return note;
  }
}
