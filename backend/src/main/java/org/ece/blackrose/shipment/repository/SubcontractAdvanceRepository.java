package org.ece.blackrose.shipment.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.shipment.domain.SubcontractAdvance;
import org.ece.blackrose.shipment.domain.SubcontractAdvance.Status;
import org.springframework.data.jpa.repository.JpaRepository;

/** Taşeron avansı deposu (P6-B8). Kilit sırası çağıranda: sefer → avans. */
public interface SubcontractAdvanceRepository extends JpaRepository<SubcontractAdvance, UUID> {

  List<SubcontractAdvance> findByLegIdOrderByAdvanceDateAscCreatedAtAsc(UUID legId);

  /** Etabın verilen taşerona ve para birimine ait açık avansları (mahsup adayı). */
  List<SubcontractAdvance> findByLegIdAndCarrierAccountIdAndCurrencyAndStatus(
      UUID legId, UUID carrierAccountId, String currency, Status status);

  List<SubcontractAdvance> findByOffsetCostIdAndStatus(UUID offsetCostId, Status status);

  List<SubcontractAdvance> findByShipmentIdAndStatus(UUID shipmentId, Status status);

  Optional<SubcontractAdvance> findByIdempotencyKey(String idempotencyKey);

  Optional<SubcontractAdvance> findBySettlementId(UUID settlementId);
}
