package org.ece.blackrose.fleet.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.fleet.domain.DriverCashCollection;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DriverCashCollectionRepository extends JpaRepository<DriverCashCollection, UUID> {

  Optional<DriverCashCollection> findByIdempotencyKeyAndDeletedFalse(String idempotencyKey);

  List<DriverCashCollection> findByDriverIdAndDeletedFalseOrderByCollectionDateDescCreatedAtDesc(
      UUID driverId);

  List<DriverCashCollection> findByShipmentIdAndDeletedFalseOrderByCollectionDateDescCreatedAtDesc(
      UUID shipmentId);
}
