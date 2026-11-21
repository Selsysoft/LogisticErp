package org.ece.blackrose.shipment.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.shipment.web.LocationPointDtos.SaveLocationPointRequest;
import org.hibernate.annotations.SQLRestriction;

/**
 * Yükleme/teslim noktası kartı (DA-1 1.18): fabrika, tesis, depo. {@code branchId} boşsa tüm iş
 * yerlerinde geçerlidir. Seferde durak bu karttan seçilir; bilgiler durağa kopyalanır.
 */
@Entity
@Table(name = "location_point")
@SQLRestriction("deleted = false")
public class LocationPoint extends AuditableEntity {

  @Id private UUID id;
  private String name;
  private String address;
  private String city;
  private String district;
  private BigDecimal latitude;
  private BigDecimal longitude;
  private UUID accountId;
  private String contactName;
  private String contactPhone;
  private UUID branchId;
  private boolean active;

  protected LocationPoint() {}

  public LocationPoint(SaveLocationPointRequest request) {
    this.id = UUID.randomUUID();
    apply(request);
  }

  /** Tüm alanları istekteki (kırpılmış) değerlerle değiştirir. */
  public void apply(SaveLocationPointRequest request) {
    this.name = request.name().trim();
    this.address = blankToNull(request.address());
    this.city = blankToNull(request.city());
    this.district = blankToNull(request.district());
    this.latitude = request.latitude();
    this.longitude = request.longitude();
    this.accountId = request.accountId();
    this.contactName = blankToNull(request.contactName());
    this.contactPhone = blankToNull(request.contactPhone());
    this.branchId = request.branchId();
    this.active = request.active() == null || request.active();
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  public UUID getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public String getAddress() {
    return address;
  }

  public String getCity() {
    return city;
  }

  public String getDistrict() {
    return district;
  }

  public BigDecimal getLatitude() {
    return latitude;
  }

  public BigDecimal getLongitude() {
    return longitude;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public String getContactName() {
    return contactName;
  }

  public String getContactPhone() {
    return contactPhone;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public boolean isActive() {
    return active;
  }
}
