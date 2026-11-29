package org.ece.blackrose.common.changelog;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EntityChangeLogRepository extends JpaRepository<EntityChangeLog, UUID> {

  List<EntityChangeLog> findByEntityTypeAndEntityIdOrderByCreatedAtAscIdAsc(
      ChangeSubject entityType, UUID entityId);
}
