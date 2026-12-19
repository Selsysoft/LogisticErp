package org.ece.blackrose.notification.push;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Tarayıcının Web Push aboneliği; iptal edilince satır kalır, {@code revokedAt} yazılır. */
@Entity
@Table(name = "push_subscription")
public class PushSubscription {

  @Id private UUID id;
  private UUID userId;
  private String endpoint;
  private String p256dh;
  private String auth;
  private String userAgent;
  private Instant createdAt;
  private Instant revokedAt;

  protected PushSubscription() {}

  public PushSubscription(
      UUID userId, String endpoint, String p256dh, String auth, String userAgent) {
    this.id = UUID.randomUUID();
    this.userId = userId;
    this.endpoint = endpoint;
    this.p256dh = p256dh;
    this.auth = auth;
    this.userAgent = userAgent;
    this.createdAt = Instant.now();
  }

  public void revoke(Instant at) {
    if (revokedAt == null) {
      revokedAt = at;
    }
  }

  public UUID getId() {
    return id;
  }

  public UUID getUserId() {
    return userId;
  }

  public String getEndpoint() {
    return endpoint;
  }

  public String getP256dh() {
    return p256dh;
  }

  public String getAuth() {
    return auth;
  }

  public Instant getRevokedAt() {
    return revokedAt;
  }
}
