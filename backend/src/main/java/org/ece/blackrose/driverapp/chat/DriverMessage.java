package org.ece.blackrose.driverapp.chat;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Şoför sohbet mesajı (sofor.md §15): tek satır, genel akışta, sefer sohbetinde ve bağlam ekranında
 * görünür. Silinmez; düzenleme önceki metni sürüm satırına yazar, geri çekme zaman damgasıdır.
 */
@Entity
@Table(name = "driver_message")
public class DriverMessage {

  public enum Kind {
    MESSAGE,
    ANNOUNCEMENT,
    SYSTEM,
    EMERGENCY
  }

  /** Mesajın bağlandığı kayıt; o kaydın ekranında da görünür. */
  public enum ContextType {
    DRIVER_EXPENSE,
    DRIVER_ADVANCE,
    DRIVER_DOCUMENT,
    ASSET_REQUEST,
    EMERGENCY_LOCATION,
    DRIVER_RECONCILIATION
  }

  @Id private UUID id;
  private UUID driverId;
  private UUID senderUserId;
  private boolean fromDriver;

  @Enumerated(EnumType.STRING)
  private Kind kind;

  private String body;
  private UUID shipmentId;

  @Enumerated(EnumType.STRING)
  private ContextType contextType;

  private UUID contextId;
  private UUID fileId;
  private UUID announcementId;
  private UUID clientId;
  private Instant createdAt;
  private Instant editedAt;
  private Instant retractedAt;

  protected DriverMessage() {}

  @SuppressWarnings("java:S107")
  public DriverMessage(
      UUID driverId,
      UUID senderUserId,
      boolean fromDriver,
      Kind kind,
      String body,
      UUID shipmentId,
      ContextType contextType,
      UUID contextId,
      UUID clientId) {
    this.id = UUID.randomUUID();
    this.driverId = driverId;
    this.senderUserId = senderUserId;
    this.fromDriver = fromDriver;
    this.kind = kind;
    this.body = body;
    this.shipmentId = shipmentId;
    this.contextType = contextType;
    this.contextId = contextId;
    this.clientId = clientId;
    this.createdAt = Instant.now();
  }

  public void attachFile(UUID fileId) {
    this.fileId = fileId;
  }

  public void markAnnouncement(UUID announcementId) {
    this.announcementId = announcementId;
  }

  public void edit(String newBody, Instant at) {
    this.body = newBody;
    this.editedAt = at;
  }

  public void retract(Instant at) {
    if (retractedAt == null) {
      retractedAt = at;
    }
  }

  public UUID getId() {
    return id;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public UUID getSenderUserId() {
    return senderUserId;
  }

  public boolean isFromDriver() {
    return fromDriver;
  }

  public Kind getKind() {
    return kind;
  }

  public String getBody() {
    return body;
  }

  public UUID getShipmentId() {
    return shipmentId;
  }

  public ContextType getContextType() {
    return contextType;
  }

  public UUID getContextId() {
    return contextId;
  }

  public UUID getFileId() {
    return fileId;
  }

  public UUID getAnnouncementId() {
    return announcementId;
  }

  public UUID getClientId() {
    return clientId;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getEditedAt() {
    return editedAt;
  }

  public Instant getRetractedAt() {
    return retractedAt;
  }
}
