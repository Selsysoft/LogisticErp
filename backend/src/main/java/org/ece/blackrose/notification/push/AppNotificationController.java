package org.ece.blackrose.notification.push;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Oturumdaki kullanıcının bildirimleri ve push aboneliği (sofor.md SFR-F02-003, F02-006). Kullanıcı
 * yalnız kendi bildirimini görür ve okur; kimlik oturumdan alınır.
 */
@RestController
@RequestMapping("/api/v1/notifications")
@PreAuthorize("isAuthenticated()")
public class AppNotificationController {

  public record NotificationResponse(
      UUID id,
      AppNotification.Kind kind,
      String title,
      String body,
      String link,
      String refType,
      UUID refId,
      boolean urgent,
      Instant createdAt,
      Instant readAt) {}

  public record UnreadResponse(long count) {}

  public record PushConfigResponse(boolean enabled, String publicKey) {}

  public record SubscriptionKeys(
      @NotBlank @Size(max = 200) String p256dh, @NotBlank @Size(max = 100) String auth) {}

  public record SubscribeRequest(
      @NotBlank @Size(max = 1000) String endpoint, @NotNull @Valid SubscriptionKeys keys) {}

  public record UnsubscribeRequest(@NotBlank @Size(max = 1000) String endpoint) {}

  private final AppNotifier notifier;
  private final PushProperties properties;

  public AppNotificationController(AppNotifier notifier, PushProperties properties) {
    this.notifier = notifier;
    this.properties = properties;
  }

  @GetMapping("/inbox")
  PageResponse<NotificationResponse> inbox(Pageable pageable) {
    return PageResponse.from(notifier.list(me(), pageable), AppNotificationController::toResponse);
  }

  @GetMapping("/inbox/unread-count")
  UnreadResponse unread() {
    return new UnreadResponse(notifier.unread(me()));
  }

  @PostMapping("/inbox/{id}/read")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void read(@PathVariable UUID id) {
    notifier.markRead(me(), id);
  }

  @PostMapping("/inbox/read-all")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void readAll() {
    notifier.markAllRead(me());
  }

  @GetMapping("/push/config")
  PushConfigResponse pushConfig() {
    return properties.enabled()
        ? new PushConfigResponse(true, properties.vapidPublicKey().strip())
        : new PushConfigResponse(false, null);
  }

  @PostMapping("/push/subscribe")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void subscribe(
      @Valid @RequestBody SubscribeRequest request,
      @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent) {
    notifier.subscribe(
        me(), request.endpoint(), request.keys().p256dh(), request.keys().auth(), userAgent);
  }

  @PostMapping("/push/unsubscribe")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void unsubscribe(@Valid @RequestBody UnsubscribeRequest request) {
    notifier.unsubscribe(me(), request.endpoint());
  }

  private static UUID me() {
    return AuthenticatedUser.require().id();
  }

  static NotificationResponse toResponse(AppNotification n) {
    return new NotificationResponse(
        n.getId(),
        n.getKind(),
        n.getTitle(),
        n.getBody(),
        n.getLink(),
        n.getRefType(),
        n.getRefId(),
        n.isUrgent(),
        n.getCreatedAt(),
        n.getReadAt());
  }
}
