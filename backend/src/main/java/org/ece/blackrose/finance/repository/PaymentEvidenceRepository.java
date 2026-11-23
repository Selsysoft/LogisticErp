package org.ece.blackrose.finance.repository;

import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.finance.domain.ApprovalTypes.ApprovalSource;
import org.ece.blackrose.finance.domain.PaymentEvidence;
import org.springframework.data.jpa.repository.JpaRepository;

/** Onay kutusu ödeme izi (P6-B5). */
public interface PaymentEvidenceRepository extends JpaRepository<PaymentEvidence, UUID> {

  Optional<PaymentEvidence> findBySourceTypeAndSourceIdAndDeletedFalse(
      ApprovalSource sourceType, UUID sourceId);

  Optional<PaymentEvidence> findBySettlementIdAndDeletedFalse(UUID settlementId);

  boolean existsByIdAndDeletedFalse(UUID id);
}
