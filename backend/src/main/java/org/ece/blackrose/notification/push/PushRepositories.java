package org.ece.blackrose.notification.push;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public final class PushRepositories {

  private PushRepositories() {}

  public interface AppNotificationRepository extends JpaRepository<AppNotification, UUID> {

    Page<AppNotification> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    long countByUserIdAndReadAtIsNull(UUID userId);

    Optional<AppNotification> findByIdAndUserId(UUID id, UUID userId);

    @Modifying
    @Query(
        "update AppNotification n set n.readAt = :at where n.userId = :user and n.readAt is null")
    int markAllRead(@Param("user") UUID userId, @Param("at") java.time.Instant at);
  }

  public interface PushSubscriptionRepository extends JpaRepository<PushSubscription, UUID> {

    Optional<PushSubscription> findByEndpointAndRevokedAtIsNull(String endpoint);

    List<PushSubscription> findByUserIdAndRevokedAtIsNull(UUID userId);
  }
}
