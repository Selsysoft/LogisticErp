package org.ece.blackrose.fleet.fuel;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.hibernate.annotations.SQLRestriction;

/**
 * Yakıt istasyonu kartı (P7-B1, 7.22): bağlı tedarikçi carisi veresiye ve ekstre içindir. Fiyat
 * anlaşması tutulmaz; iskonto oranı yalnız bilgidir (girilen tutar iskontolu ödenecek tutardır).
 */
@Entity
@Table(name = "fuel_station")
@SQLRestriction("deleted = false")
public class FuelStation extends AuditableEntity {

  @Id private UUID id;
  private String name;
  private String brand;
  private String city;
  private String district;
  private UUID accountId;
  private BigDecimal discountRate;
  private String agreementNote;
  private boolean active = true;
  private String country = "TR";

  protected FuelStation() {}

  public FuelStation(FuelDtos.SaveFuelStationRequest request) {
    this.id = UUID.randomUUID();
    update(request);
  }

  public final void update(FuelDtos.SaveFuelStationRequest request) {
    this.name = request.name().trim();
    this.brand = blankToNull(request.brand());
    this.city = blankToNull(request.city());
    this.district = blankToNull(request.district());
    this.accountId = request.accountId();
    this.discountRate = request.discountRate();
    this.agreementNote = blankToNull(request.agreementNote());
    this.active = request.active() == null || request.active();
    this.country =
        request.country() == null || request.country().isBlank()
            ? "TR"
            : request.country().trim().toUpperCase(java.util.Locale.ROOT);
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

  public String getBrand() {
    return brand;
  }

  public String getCity() {
    return city;
  }

  public String getDistrict() {
    return district;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public BigDecimal getDiscountRate() {
    return discountRate;
  }

  public String getAgreementNote() {
    return agreementNote;
  }

  public boolean isActive() {
    return active;
  }

  /** DA-20b P5b: istasyonun ülkesi (ISO 3166 iki harf). */
  public String getCountry() {
    return country;
  }
}
