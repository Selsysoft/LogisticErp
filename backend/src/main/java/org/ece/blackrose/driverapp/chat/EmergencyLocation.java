package org.ece.blackrose.driverapp.chat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Tek seferlik acil konum (sofor.md §16); silinmez. */
@Entity
@Table(name = "driver_emergency_location")
public class EmergencyLocation {

  /**
   * NORMAL: eşik içinde; APPROXIMATE: doğruluk ya da yaş eşik dışı; DELAYED: kuyruktan geç gitti.
   */
  public enum Label {
    NORMAL,
    APPROXIMATE,
    DELAYED
  }

  @Id private UUID id;
  private UUID driverId;
  private UUID shipmentId;
  private BigDecimal latitude;
  private BigDecimal longitude;

  @Column(name = "accuracy_m")
  private BigDecimal accuracyM;

  private Instant deviceAt;
  private Instant serverAt;

  @Enumerated(EnumType.STRING)
  private Label label;

  private String note;
  private UUID messageId;
  private UUID clientId;

  protected EmergencyLocation() {}

  @SuppressWarnings("java:S107")
  public EmergencyLocation(
      UUID driverId,
      UUID shipmentId,
      BigDecimal latitude,
      BigDecimal longitude,
      BigDecimal accuracyM,
      Instant deviceAt,
      Label label,
      String note,
      UUID clientId) {
    this.id = UUID.randomUUID();
    this.driverId = driverId;
    this.shipmentId = shipmentId;
    this.latitude = latitude;
    this.longitude = longitude;
    this.accuracyM = accuracyM;
    this.deviceAt = deviceAt;
    this.serverAt = Instant.now();
    this.label = label;
    this.note = note;
    this.clientId = clientId;
  }

  public void linkMessage(UUID messageId) {
    this.messageId = messageId;
  }

  public UUID getId() {
    return id;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public Label getLabel() {
    return label;
  }

  public UUID getMessageId() {
    return messageId;
  }

  public UUID getClientId() {
    return clientId;
  }
}
