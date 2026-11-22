package org.ece.blackrose.fleet.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.fleet.domain.CompanySetting;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.DriverAdvanceRequest;
import org.ece.blackrose.fleet.domain.DriverAdvanceRequestEvent;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceKind;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceStatus;
import org.ece.blackrose.fleet.domain.DriverPayment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Avans talebi, olayı, sürücü ödemesi ve şirket ayarı depoları (P4b-B2a). */
public final class DriverAdvanceRepositories {

  private DriverAdvanceRepositories() {}

  public interface DriverAdvanceRequestRepository
      extends JpaRepository<DriverAdvanceRequest, UUID> {

    Optional<DriverAdvanceRequest> findByClientKey(String clientKey);

    Optional<DriverAdvanceRequest> findBySettlementId(UUID settlementId);

    List<DriverAdvanceRequest> findByDriverIdAndDeletedFalseOrderByCreatedAtDesc(UUID driverId);

    boolean existsByDriverIdAndKindAndStatusInAndDeletedFalse(
        UUID driverId, AdvanceKind kind, Collection<AdvanceStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from DriverAdvanceRequest r where r.id = :id and r.deleted = false")
    Optional<DriverAdvanceRequest> findForUpdate(@Param("id") UUID id);

    /**
     * Sürücü satırını kilitler: aynı sürücünün eşzamanlı iki talebi "aynı türde açık talep"
     * kuralını birlikte geçemez.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Driver d where d.id = :id")
    Optional<Driver> lockDriver(@Param("id") UUID id);

    @Query(value = "select nextval('driver_advance_request_no_seq')", nativeQuery = true)
    long nextNumber();
  }

  public interface DriverAdvanceRequestEventRepository
      extends JpaRepository<DriverAdvanceRequestEvent, UUID> {

    List<DriverAdvanceRequestEvent> findByRequestIdOrderByCreatedAtAsc(UUID requestId);
  }

  public interface DriverPaymentRepository extends JpaRepository<DriverPayment, UUID> {

    Optional<DriverPayment> findByClientKey(String clientKey);

    Optional<DriverPayment> findBySettlementId(UUID settlementId);
  }

  public interface CompanySettingRepository extends JpaRepository<CompanySetting, UUID> {}
}
