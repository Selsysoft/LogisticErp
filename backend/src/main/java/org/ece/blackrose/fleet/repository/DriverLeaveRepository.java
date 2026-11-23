package org.ece.blackrose.fleet.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.fleet.domain.DriverLeaveRequest;
import org.ece.blackrose.fleet.domain.DriverLeaveTypes.LeaveStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Sürücü izin talebi deposu (P4b-B2b). */
public interface DriverLeaveRepository extends JpaRepository<DriverLeaveRequest, UUID> {

  Optional<DriverLeaveRequest> findByClientKey(String clientKey);

  List<DriverLeaveRequest> findByDriverIdAndDeletedFalseOrderByStartDateDescRequestedAtDesc(
      UUID driverId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from DriverLeaveRequest r where r.id = :id and r.deleted = false")
  Optional<DriverLeaveRequest> findForUpdate(@Param("id") UUID id);

  /** Sürücünün {@code [start, end]} ile kesişen, verilen durumlardaki başka talebi var mı. */
  @Query(
      """
      select count(r) > 0 from DriverLeaveRequest r
      where r.driverId = :driver and r.deleted = false and r.status in :statuses
        and r.startDate <= :end and r.endDate >= :start and r.id <> :exclude
      """)
  boolean overlaps(
      @Param("driver") UUID driverId,
      @Param("statuses") Collection<LeaveStatus> statuses,
      @Param("start") LocalDate start,
      @Param("end") LocalDate end,
      @Param("exclude") UUID excludeId);

  /** {@code [start, end]} ile kesişen onaylı izni olan sürücüler (takım önerisi için tek sorgu). */
  @Query(
      """
      select distinct r.driverId from DriverLeaveRequest r
      where r.deleted = false and r.status = :status
        and r.startDate <= :end and r.endDate >= :start
      """)
  List<UUID> driversOnLeave(
      @Param("status") LeaveStatus status,
      @Param("start") LocalDate start,
      @Param("end") LocalDate end);
}
