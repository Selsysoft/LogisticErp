package org.ece.blackrose.fleet.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.hibernate.annotations.SQLRestriction;

/**
 * Araç takip sağlayıcısı: ad, etkinlik ve (DA-21a) bağlantı ayarları. Araç, ayarındaki sağlayıcı ve
 * cihaz numarasıyla eşlenir.
 */
@Entity
@Table(name = "tracking_provider")
@SQLRestriction("deleted = false")
public class TrackingProvider extends AuditableEntity {

  /** Sağlayıcı türü: ARVENTO servisten çekilir; SEYIR/OTHER/MANUAL konumu içe aktarma ile alır. */
  public enum Kind {
    MANUAL,
    ARVENTO,
    SEYIR,
    OTHER
  }

  /** Son çekme sonucu. */
  public enum PollStatus {
    OK,
    FAILED
  }

  @Id private UUID id;
  private String name;
  private boolean enabled;

  @Enumerated(EnumType.STRING)
  private Kind kind = Kind.MANUAL;

  private String endpointUrl;
  private String username;

  /** Şifreli gizli bilgi (Arvento: PIN1 ve PIN2); yanıtta yalnız var/yok döner. */
  private String passwordEnc;

  private boolean pollingEnabled;
  private int pollMinutes = 5;
  private Instant lastPolledAt;

  @Enumerated(EnumType.STRING)
  private PollStatus lastStatus;

  private String lastMessage;
  private Integer lastCount;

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

  /** Bağlantı ayarı; {@code passwordEnc} null ise kayıtlı gizli bilgi korunur. */
  public void connect(
      Kind kind,
      String endpointUrl,
      String username,
      String passwordEnc,
      boolean pollingEnabled,
      int pollMinutes) {
    this.kind = kind;
    this.endpointUrl = endpointUrl;
    this.username = username;
    if (passwordEnc != null) {
      this.passwordEnc = passwordEnc;
    }
    this.pollingEnabled = pollingEnabled;
    this.pollMinutes = pollMinutes;
  }

  public void clearPassword() {
    this.passwordEnc = null;
  }

  public void recordPoll(Instant at, PollStatus status, String message, Integer count) {
    this.lastPolledAt = at;
    this.lastStatus = status;
    this.lastMessage =
        message == null || message.length() <= 500 ? message : message.substring(0, 500);
    this.lastCount = count;
  }

  /** Çekme zamanı geldi mi: etkin, çekme açık, servisli tür ve son çekmeden aralık geçti. */
  public boolean due(Instant now) {
    return enabled
        && pollingEnabled
        && kind == Kind.ARVENTO
        && (lastPolledAt == null || !lastPolledAt.plusSeconds(pollMinutes * 60L - 5).isAfter(now));
  }

  public Kind getKind() {
    return kind;
  }

  public String getEndpointUrl() {
    return endpointUrl;
  }

  public String getUsername() {
    return username;
  }

  public String getPasswordEnc() {
    return passwordEnc;
  }

  public boolean isPollingEnabled() {
    return pollingEnabled;
  }

  public int getPollMinutes() {
    return pollMinutes;
  }

  public Instant getLastPolledAt() {
    return lastPolledAt;
  }

  public PollStatus getLastStatus() {
    return lastStatus;
  }

  public String getLastMessage() {
    return lastMessage;
  }

  public Integer getLastCount() {
    return lastCount;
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
