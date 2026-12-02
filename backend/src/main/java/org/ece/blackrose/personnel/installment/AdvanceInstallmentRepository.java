package org.ece.blackrose.personnel.installment;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdvanceInstallmentRepository extends JpaRepository<AdvanceInstallment, UUID> {

  List<AdvanceInstallment> findByAdvanceRequestIdAndDeletedFalseOrderBySeqNo(UUID advanceId);

  List<AdvanceInstallment> findByAdvanceRequestIdInAndDeletedFalseOrderBySeqNo(
      Collection<UUID> advanceIds);
}
