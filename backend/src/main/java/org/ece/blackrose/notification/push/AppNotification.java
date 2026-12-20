package org.ece.blackrose.notification.push;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Uygulama içi bildirim (sofor.md SFR-F02-001): silinmez, okununca zamanı yazılır. */
@Entity
@Table(name = "app_notification")
public class AppNotification {

  /** Bildirim türü; ön yüz simge ve gruplamayı buna göre seçer. */
  public enum Kind {
    EXPENSE_DECISION,
    ADVANCE_DECISION,
    MESSAGE,
    ANNOUNCEMENT,
    EMERGENCY,
    EMERGENCY_REPLY,
    DOCUMENT_DECISION,
    DOCUMENT_EXPIRY,
    ASSET_DECISION,
    RECONCILIATION_REQUEST
  }

  @Id private UUID id;
  private UUID userId;

  @Enumerated(EnumType.STRING)
  private Kind kind;

  private String title;
  private String body;
  private String link;
  private String refType;
  private UUID refId;
  private boolean urgent;
  private Instant createdAt;
  private Instant readAt;

  protected AppNotification() {}

  public AppNotification(
      UUID userId,
      Kind kind,
      String title,
      String body,
      String link,
      String refType,
      UUID refId,
      boolean urgent) {
    this.id = UUID.randomUUID();
    this.userId = userId;
    this.kind = kind;
    this.title = title;
    this.body = body;
    this.link = link;
    this.refType = refType;
    this.refId = refId;
    this.urgent = urgent;
    this.createdAt = Instant.now();
  }

  public void markRead(Instant at) {
    if (readAt == null) {
      readAt = at;
    }
  }

  public UUID getId() {
    return id;
  }

  public UUID getUserId() {
    return userId;
  }

  public Kind getKind() {
    return kind;
  }

  public String getTitle() {
    return title;
  }

  public String getBody() {
    return body;
  }

  public String getLink() {
    return link;
  }

  public String getRefType() {
    return refType;
  }

  public UUID getRefId() {
    return refId;
  }

  public boolean isUrgent() {
    return urgent;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getReadAt() {
    return readAt;
  }
}
