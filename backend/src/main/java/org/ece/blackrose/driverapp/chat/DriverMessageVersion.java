package org.ece.blackrose.driverapp.chat;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Düzenlenen mesajın önceki metni (sofor.md SFR-030); ofiste görünür. */
@Entity
@Table(name = "driver_message_version")
public class DriverMessageVersion {

  @Id private UUID id;
  private UUID messageId;
  private String body;
  private Instant replacedAt;

  protected DriverMessageVersion() {}

  public DriverMessageVersion(UUID messageId, String body, Instant replacedAt) {
    this.id = UUID.randomUUID();
    this.messageId = messageId;
    this.body = body;
    this.replacedAt = replacedAt;
  }

  public String getBody() {
    return body;
  }

  public Instant getReplacedAt() {
    return replacedAt;
  }
}
