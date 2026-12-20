package org.ece.blackrose.driverapp.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.driverapp.domain.DriverEvent;
import org.ece.blackrose.driverapp.domain.DriverExpense;
import org.ece.blackrose.organization.BranchFilter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public final class DriverAppRepositories {

  private DriverAppRepositories() {}

  public interface DriverEventRepository extends JpaRepository<DriverEvent, UUID> {

    /** Sefer adımları için kayıt sırası (sunucu zamanı). */
    List<DriverEvent> findByShipmentIdOrderByCreatedAtAsc(UUID shipmentId);
  }

  public interface DriverExpenseRepository extends JpaRepository<DriverExpense, UUID> {

    /** Onay/ret satır kilidiyle okur: eşzamanlı ikinci karar sonuçlanmış masrafı görür. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from DriverExpense e where e.id = :id")
    Optional<DriverExpense> findForUpdate(@Param("id") UUID id);

    List<DriverExpense> findTop30ByDriverIdOrderByCreatedAtDesc(UUID driverId);

    boolean existsByResubmitsId(UUID resubmitsId);

    Page<DriverExpense> findByStatusOrderByCreatedAtDesc(
        DriverExpense.Status status, Pageable pageable);

    /**
     * Günlük özet; LIMITED kullanıcıda yalnız kapsamdaki iş yerlerinin masrafları (iş yeri seferin,
     * sefersizse sürücünün iş yeri, P4b-B3).
     */
    @Query(
        """
        select e from DriverExpense e
        where e.status = :status
          and (:allBranches = true or e.branchId in :branchIds)
        order by e.createdAt desc
        """)
    Page<DriverExpense> review(
        @Param("status") DriverExpense.Status status,
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds,
        Pageable pageable);

    default Page<DriverExpense> review(
        DriverExpense.Status status, BranchFilter filter, Pageable pageable) {
      return review(status, filter.allBranches(), filter.branchIds(), pageable);
    }
  }
}
