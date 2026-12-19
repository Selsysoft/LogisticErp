package org.ece.blackrose.driverapp.chat;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public final class ChatRepositories {

  private ChatRepositories() {}

  public interface DriverMessageRepository extends JpaRepository<DriverMessage, UUID> {

    Optional<DriverMessage> findByClientId(UUID clientId);
  }

  public interface DriverMessageVersionRepository
      extends JpaRepository<DriverMessageVersion, UUID> {

    List<DriverMessageVersion> findByMessageIdOrderByReplacedAt(UUID messageId);
  }
}
