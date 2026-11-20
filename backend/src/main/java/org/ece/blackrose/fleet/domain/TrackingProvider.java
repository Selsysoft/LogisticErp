package org.ece.blackrose.fleet.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.hibernate.annotations.SQLRestriction;

/**
 * Araç takip sağlayıcısı (asgari kütük: ad ve etkinlik). Bağlantı ayarları ve ayar ekranı DA-5'te
 * eklenir.
 */
@Entity
@Table(name = "tracking_provider")
@SQLRestriction("deleted = false")
public class TrackingProvider extends AuditableEntity {

  @Id private UUID id;
  private String name;
  private boolean enabled;

  protected TrackingProvider() {}

  public TrackingProvider(String name) {
    this.id = UUID.randomUUID();
    this.name = name;
    this.enabled = true;
  }

  public void update(String name, boolean enabled) {
    this.name = name;
    this.enabled = enabled;
  }

  public UUID getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public boolean isEnabled() {
    return enabled;
  }
}
