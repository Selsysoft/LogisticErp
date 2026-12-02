package org.ece.blackrose.personnel.deduction;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Sürücü kesintisi ve sürekli kesinti bilgisi depoları (K9). */
public final class DeductionRepositories {

  private DeductionRepositories() {}

  public interface DriverDeductionRepository extends JpaRepository<DriverDeduction, UUID> {

    Optional<DriverDeduction> findByClientKey(String clientKey);

    Optional<DriverDeduction> findBySettlementId(UUID settlementId);

    List<DriverDeduction> findByDriverIdAndDeletedFalseOrderByDeductionDateDescCreatedAtDesc(
        UUID driverId);
  }

  public interface StandingDeductionRepository extends JpaRepository<StandingDeduction, UUID> {

    List<StandingDeduction> findByPersonnelIdAndDeletedFalseOrderByCreatedAtAsc(UUID personnelId);
  }
}
