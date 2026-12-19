package org.ece.blackrose.notification.push;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.notification.push.AppNotification.Kind;
import org.ece.blackrose.notification.push.PushDispatcher.PushBatch;
import org.ece.blackrose.notification.push.PushDispatcher.Target;
import org.ece.blackrose.notification.push.PushRepositories.AppNotificationRepository;
import org.ece.blackrose.notification.push.PushRepositories.PushSubscriptionRepository;
import org.ece.blackrose.tenant.TenantContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Uygulama içi bildirim ve Web Push (sofor.md SFR-F02). Bildirim her zaman satır olarak yazılır;
 * kullanıcının etkin aboneliği ve sunucuda VAPID anahtarı varsa işlem bitince push da gider. Push
 * içeriği kısa tutulur (başlık, metin, bağlantı, okunmamış sayısı); ayrıntı uygulamada okunur.
 */
@Service
public class AppNotifier {

  /** Bildirim isteği. */
  public record Notice(
      UUID userId,
      Kind kind,
      String title,
      String body,
      String link,
      String refType,
      UUID refId,
      boolean urgent) {}

  private static final int BODY_MAX = 1000;
  private static final int PUSH_BODY_MAX = 300;

  private final AppNotificationRepository notifications;
  private final PushSubscriptionRepository subscriptions;
  private final PushProperties properties;
  private final ApplicationEventPublisher publisher;
  private final ObjectMapper json;

  public AppNotifier(
      AppNotificationRepository notifications,
      PushSubscriptionRepository subscriptions,
      PushProperties properties,
      ApplicationEventPublisher publisher,
      ObjectMapper json) {
    this.notifications = notifications;
    this.subscriptions = subscriptions;
    this.properties = properties;
    this.publisher = publisher;
    this.json = json;
  }

  /** Çağıranın işlemine katılır: iş geri alınırsa bildirim de yazılmaz, push da gitmez. */
  @Transactional(propagation = Propagation.REQUIRED)
  public AppNotification notify(Notice notice) {
    AppNotification row =
        notifications.save(
            new AppNotification(
                notice.userId(),
                notice.kind(),
                cut(notice.title(), 200),
                cut(notice.body(), BODY_MAX),
                notice.link(),
                notice.refType(),
                notice.refId(),
                notice.urgent()));
    if (properties.enabled()) {
      List<Target> targets =
          subscriptions.findByUserIdAndRevokedAtIsNull(notice.userId()).stream()
              .map(s -> new Target(s.getId(), s.getEndpoint(), s.getP256dh(), s.getAuth()))
              .toList();
      if (!targets.isEmpty()) {
        TenantContext.Current tenant = TenantContext.current().orElse(null);
        publisher.publishEvent(
            new PushBatch(
                tenant == null ? null : tenant.code(),
                tenant == null ? null : tenant.schema(),
                targets,
                payload(row, notifications.countByUserIdAndReadAtIsNull(notice.userId())),
                notice.urgent()));
      }
    }
    return row;
  }

  @Transactional(readOnly = true)
  public Page<AppNotification> list(UUID userId, Pageable pageable) {
    return notifications.findByUserIdOrderByCreatedAtDesc(userId, pageable);
  }

  @Transactional(readOnly = true)
  public long unread(UUID userId) {
    return notifications.countByUserIdAndReadAtIsNull(userId);
  }

  @Transactional
  public void markRead(UUID userId, UUID id) {
    notifications
        .findByIdAndUserId(id, userId)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "NOTIFICATION_NOT_FOUND", "Bildirim bulunamadı."))
        .markRead(Instant.now());
  }

  @Transactional
  public int markAllRead(UUID userId) {
    return notifications.markAllRead(userId, Instant.now());
  }

  /**
   * Aboneliği oturumdaki kullanıcıya kaydeder. Aynı adres başka kullanıcıdaysa (aynı telefonda
   * hesap değişti) eski kayıt iptal edilir; aynı kullanıcıda ise anahtarlar yenilenir.
   */
  @Transactional
  public void subscribe(
      UUID userId, String endpoint, String p256dh, String auth, String userAgent) {
    if (!PushEndpoints.allowed(endpoint)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PUSH_ENDPOINT_INVALID", "Bildirim adresi kabul edilmedi.");
    }
    try {
      if (EcKeys.decode(p256dh).length != 65 || EcKeys.decode(auth).length != 16) {
        throw new IllegalArgumentException();
      }
    } catch (IllegalArgumentException e) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PUSH_KEYS_INVALID", "Bildirim anahtarları geçersiz.");
    }
    subscriptions
        .findByEndpointAndRevokedAtIsNull(endpoint)
        .ifPresent(
            existing -> {
              existing.revoke(Instant.now());
              subscriptions.saveAndFlush(existing);
            });
    subscriptions.save(new PushSubscription(userId, endpoint, p256dh, auth, cut(userAgent, 300)));
  }

  @Transactional
  public void unsubscribe(UUID userId, String endpoint) {
    subscriptions
        .findByEndpointAndRevokedAtIsNull(endpoint)
        .filter(s -> s.getUserId().equals(userId))
        .ifPresent(s -> s.revoke(Instant.now()));
  }

  /** Çıkışta ya da hesap kapanınca: kullanıcının bütün abonelikleri. */
  @Transactional
  public void unsubscribeAll(UUID userId) {
    subscriptions.findByUserIdAndRevokedAtIsNull(userId).forEach(s -> s.revoke(Instant.now()));
  }

  private String payload(AppNotification row, long unread) {
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("id", row.getId().toString());
    data.put("title", row.getTitle());
    data.put("body", cut(row.getBody(), PUSH_BODY_MAX));
    data.put("link", row.getLink());
    data.put("kind", row.getKind().name());
    data.put("urgent", row.isUrgent());
    data.put("unread", unread);
    try {
      return json.writeValueAsString(data);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
  }

  private static String cut(String value, int max) {
    if (value == null) {
      return null;
    }
    return value.length() <= max ? value : value.substring(0, max - 1) + "…";
  }
}
