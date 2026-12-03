package org.ece.blackrose.reporting.subscription;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportSubscriptionRepository extends JpaRepository<ReportSubscription, UUID> {

  List<ReportSubscription> findByUserIdOrderByCreatedAt(UUID userId);

  List<ReportSubscription> findByActiveTrue();
}
