package org.ece.blackrose.integration.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Araç konum kaydı. Çok satır üreteceği için denetim alanı taşımaz. */
@Entity
@Table(name = "vehicle_position")
public class VehiclePosition {

  @Id private UUID id;
  private UUID vehicleId;
  private Instant recordedAt;
  private BigDecimal latitude;
  private BigDecimal longitude;
  private BigDecimal speedKmh;
  private Short course;
  private BigDecimal odometerKm;
  private String address;
  private UUID providerId;
  private Instant createdAt;

  protected VehiclePosition() {}

  public VehiclePosition(
      UUID vehicleId,
      Instant recordedAt,
      BigDecimal latitude,
      BigDecimal longitude,
      BigDecimal speedKmh) {
    this.id = UUID.randomUUID();
    this.vehicleId = vehicleId;
    this.recordedAt = recordedAt;
    this.latitude = latitude;
    this.longitude = longitude;
    this.speedKmh = speedKmh;
    this.createdAt = Instant.now();
  }

  /** Sağlayıcıdan gelen ek alanlar (DA-21a): yön (derece), km sayacı, adres, kaynak sağlayıcı. */
  public VehiclePosition withExtras(
      Integer course, BigDecimal odometerKm, String address, UUID providerId) {
    this.course = course == null ? null : (short) Math.floorMod(course, 360);
    this.odometerKm = odometerKm;
    this.address = address == null || address.isBlank() ? null : truncate(address.strip(), 300);
    this.providerId = providerId;
    return this;
  }

  private static String truncate(String value, int max) {
    return value.length() <= max ? value : value.substring(0, max);
  }

  public Integer getCourse() {
    return course == null ? null : course.intValue();
  }

  public BigDecimal getOdometerKm() {
    return odometerKm;
  }

  public String getAddress() {
    return address;
  }

  public UUID getProviderId() {
    return providerId;
  }

  public UUID getId() {
    return id;
  }

  public UUID getVehicleId() {
    return vehicleId;
  }

  public Instant getRecordedAt() {
    return recordedAt;
  }

  public BigDecimal getLatitude() {
    return latitude;
  }

  public BigDecimal getLongitude() {
    return longitude;
  }

  public BigDecimal getSpeedKmh() {
    return speedKmh;
  }
}
