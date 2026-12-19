package org.ece.blackrose.notification.push;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.identity.security.SecurityProperties;
import org.ece.blackrose.notification.push.PushRepositories.PushSubscriptionRepository;
import org.ece.blackrose.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * İşlem bittikten sonra push gönderimi (sofor.md SFR-F02-002). Alıcı abonelikleri işlem içinde
 * olaya yazılır; gönderim ayrı iş parçacığında veritabanına dokunmadan yapılır. Push servisi 404 ya
 * da 410 derse abonelik süresi dolmuştur: kiracı bağlamı kurulup abonelik iptal edilir.
 */
@Component
public class PushDispatcher {

  /** Gönderilecek iletiler; işlem içinde hazırlanır. */
  public record PushBatch(
      String tenantCode,
      String tenantSchema,
      List<Target> targets,
      String payload,
      boolean urgent) {}

  public record Target(UUID subscriptionId, String endpoint, String p256dh, String auth) {}

  private static final Logger LOG = LoggerFactory.getLogger(PushDispatcher.class);
  private static final Duration JWT_LIFETIME = Duration.ofHours(12);

  private final PushProperties properties;
  private final SecurityProperties security;
  private final PushGateway gateway;
  private final PushSubscriptionRepository subscriptions;
  private final TransactionTemplate transactions;
  private volatile KeyPair keys;

  public PushDispatcher(
      PushProperties properties,
      SecurityProperties security,
      PushGateway gateway,
      PushSubscriptionRepository subscriptions,
      PlatformTransactionManager transactionManager) {
    this.properties = properties;
    this.security = security;
    this.gateway = gateway;
    this.subscriptions = subscriptions;
    this.transactions = new TransactionTemplate(transactionManager);
  }

  @Async
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
  public void deliver(PushBatch batch) {
    if (!properties.enabled()) {
      return;
    }
    byte[] plain = batch.payload().getBytes(StandardCharsets.UTF_8);
    List<UUID> expired = new ArrayList<>();
    for (Target target : batch.targets()) {
      int status = send(target, plain, batch.urgent());
      if (status == 404 || status == 410) {
        expired.add(target.subscriptionId());
      } else if (status < 200 || status >= 300) {
        LOG.warn("Push gönderilemedi (durum {}).", status);
      }
    }
    if (!expired.isEmpty()) {
      revoke(batch, expired);
    }
  }

  private int send(Target target, byte[] plain, boolean urgent) {
    byte[] body =
        WebPushCrypto.encrypt(plain, EcKeys.decode(target.p256dh()), EcKeys.decode(target.auth()));
    String jwt =
        Vapid.jwt(
            keys(), Vapid.audience(target.endpoint()), subject(), Instant.now().plus(JWT_LIFETIME));
    Map<String, String> headers = new LinkedHashMap<>();
    headers.put("Authorization", Vapid.authorization(jwt, properties.vapidPublicKey().strip()));
    headers.put("Content-Encoding", "aes128gcm");
    headers.put("Content-Type", "application/octet-stream");
    headers.put("TTL", urgent ? "3600" : "86400");
    headers.put("Urgency", urgent ? "high" : "normal");
    return gateway.post(target.endpoint(), headers, body);
  }

  private void revoke(PushBatch batch, List<UUID> ids) {
    TenantContext.Current previous = TenantContext.current().orElse(null);
    try {
      TenantContext.set(batch.tenantCode(), batch.tenantSchema());
      transactions.executeWithoutResult(
          status ->
              subscriptions
                  .findAllById(ids)
                  .forEach(subscription -> subscription.revoke(Instant.now())));
    } finally {
      TenantContext.restore(previous);
    }
  }

  private String subject() {
    String subject = properties.subject();
    return subject == null || subject.isBlank() ? security.frontendBaseUrl() : subject.strip();
  }

  private KeyPair keys() {
    KeyPair current = keys;
    if (current == null) {
      current =
          EcKeys.keyPair(
              EcKeys.decode(properties.vapidPrivateKey()),
              EcKeys.decode(properties.vapidPublicKey()));
      keys = current;
    }
    return current;
  }
}
