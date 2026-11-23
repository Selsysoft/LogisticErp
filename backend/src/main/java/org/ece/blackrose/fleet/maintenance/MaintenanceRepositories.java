package org.ece.blackrose.fleet.maintenance;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.common.ListFilters;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.BreakdownType;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.ServiceStatus;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.ServiceType;
import org.ece.blackrose.organization.BranchFilter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Servis, lastik ve arıza depoları (P7-B5). Boş liste bayrağı "hepsi" demektir. */
public final class MaintenanceRepositories {

  private MaintenanceRepositories() {}

  public interface ServiceRecordRepository extends JpaRepository<ServiceRecord, UUID> {

    /** Masraf bu durumdaki bir servis kaydına bağlı mı (masraf ters kayıt koruması). */
    boolean existsByVehicleExpenseIdAndStatus(UUID vehicleExpenseId, ServiceStatus status);

    /** Süzgeçli liste; arama plaka, servis adı, açıklama ve parça adında. */
    @Query(
        """
        select s from ServiceRecord s
        where (:allTypes = true or s.type in :types)
          and (:allVehicles = true or s.vehicleId in :vehicleIds)
          and (:allBranches = true or s.branchId in :branchIds)
          and s.serviceDate >= :from and s.serviceDate <= :to
          and (:term = ''
               or lower(coalesce(s.serviceName, '')) like :term escape '\\'
               or lower(coalesce(s.description, '')) like :term escape '\\'
               or exists (select 1 from Vehicle v
                          where v.id = s.vehicleId and lower(v.plate) like :term escape '\\')
               or exists (select 1 from ServiceRecord s2 join s2.parts p
                          where s2.id = s.id and lower(p.name) like :term escape '\\'))
        """)
    Page<ServiceRecord> search(
        @Param("allTypes") boolean allTypes,
        @Param("types") Collection<ServiceType> types,
        @Param("allVehicles") boolean allVehicles,
        @Param("vehicleIds") Collection<UUID> vehicleIds,
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds,
        @Param("from") LocalDate from,
        @Param("to") LocalDate to,
        @Param("term") String term,
        Pageable pageable);

    @SuppressWarnings("java:S107")
    default Page<ServiceRecord> search(
        Collection<ServiceType> types,
        Collection<UUID> vehicleIds,
        BranchFilter filter,
        LocalDate from,
        LocalDate to,
        String term,
        Pageable pageable) {
      return search(
          ListFilters.all(types),
          ListFilters.orPlaceholder(types, ServiceType.OTHER),
          ListFilters.all(vehicleIds),
          ListFilters.orPlaceholder(vehicleIds, BranchFilter.NONE),
          filter.allBranches(),
          filter.branchIds(),
          ListFilters.fromOrMin(from),
          ListFilters.toOrMax(to),
          term == null ? "" : term,
          pageable);
    }

    /** Aracın verilen km'den küçük km'li en son geçerli periyodik bakımı (ilk eleman). */
    @Query(
        """
        select s from ServiceRecord s
        where s.vehicleId = :vehicleId and s.odometerKm < :km
          and s.type = org.ece.blackrose.fleet.maintenance.MaintenanceTypes.ServiceType.PERIODIC_MAINTENANCE
          and s.status = org.ece.blackrose.fleet.maintenance.MaintenanceTypes.ServiceStatus.ACTIVE
        order by s.odometerKm desc, s.serviceDate desc
        """)
    List<ServiceRecord> previousPeriodic(
        @Param("vehicleId") UUID vehicleId, @Param("km") BigDecimal km, Pageable pageable);

    /** Araçların geçerli periyodik bakımları, en yeni önce. */
    @Query(
        """
        select s from ServiceRecord s
        where s.vehicleId in :vehicleIds
          and s.type = org.ece.blackrose.fleet.maintenance.MaintenanceTypes.ServiceType.PERIODIC_MAINTENANCE
          and s.status = org.ece.blackrose.fleet.maintenance.MaintenanceTypes.ServiceStatus.ACTIVE
        order by s.serviceDate desc, s.odometerKm desc
        """)
    List<ServiceRecord> periodicOf(@Param("vehicleIds") Collection<UUID> vehicleIds);

    @Query(
        """
        select s from ServiceRecord s
        where s.vehicleId = :vehicleId
          and s.status = org.ece.blackrose.fleet.maintenance.MaintenanceTypes.ServiceStatus.ACTIVE
          and s.serviceDate >= :from and s.serviceDate <= :to
        order by s.serviceDate
        """)
    List<ServiceRecord> forLedger(
        @Param("vehicleId") UUID vehicleId,
        @Param("from") LocalDate from,
        @Param("to") LocalDate to);
  }

  public interface TyreRepository extends JpaRepository<Tyre, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Tyre t where t.id = :id")
    Optional<Tyre> findForUpdate(@Param("id") UUID id);

    boolean existsBySerialNoIgnoreCase(String serialNo);

    /**
     * Süzgeçli liste: {@code mounted} -1 hepsi, 1 takılı, 0 boşta; {@code vehicleIds} o araçlara
     * takılı olanlar; arama marka, ebat, seri no ve takılı olduğu aracın plakasında.
     */
    @Query(
        """
        select t from Tyre t
        where (:allBranches = true or t.branchId in :branchIds)
          and (:mounted = -1
               or (:mounted = 1 and exists (select 1 from TyreMount m
                                            where m.tyreId = t.id and m.removedOn is null))
               or (:mounted = 0 and not exists (select 1 from TyreMount m
                                                where m.tyreId = t.id and m.removedOn is null)))
          and (:allVehicles = true
               or exists (select 1 from TyreMount m
                          where m.tyreId = t.id and m.removedOn is null
                            and m.vehicleId in :vehicleIds))
          and (:term = ''
               or lower(t.brand) like :term escape '\\'
               or lower(t.size) like :term escape '\\'
               or lower(coalesce(t.serialNo, '')) like :term escape '\\'
               or exists (select 1 from TyreMount m, Vehicle v
                          where m.tyreId = t.id and m.removedOn is null and v.id = m.vehicleId
                            and lower(v.plate) like :term escape '\\'))
        """)
    Page<Tyre> search(
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds,
        @Param("mounted") int mounted,
        @Param("allVehicles") boolean allVehicles,
        @Param("vehicleIds") Collection<UUID> vehicleIds,
        @Param("term") String term,
        Pageable pageable);

    default Page<Tyre> search(
        BranchFilter filter,
        Boolean mounted,
        Collection<UUID> vehicleIds,
        String term,
        Pageable pageable) {
      return search(
          filter.allBranches(),
          filter.branchIds(),
          mounted == null ? -1 : mounted ? 1 : 0,
          ListFilters.all(vehicleIds),
          ListFilters.orPlaceholder(vehicleIds, BranchFilter.NONE),
          term == null ? "" : term,
          pageable);
    }
  }

  public interface TyreMountRepository extends JpaRepository<TyreMount, UUID> {

    List<TyreMount> findByTyreIdInOrderByMountedOnAscCreatedAtAsc(Collection<UUID> tyreIds);

    Optional<TyreMount> findFirstByTyreIdAndRemovedOnIsNull(UUID tyreId);

    Optional<TyreMount> findFirstByTyreIdAndRemovedOnIsNotNullOrderByRemovedOnDesc(UUID tyreId);

    List<TyreMount> findByVehicleIdAndRemovedOnIsNullOrderByMountedOn(UUID vehicleId);

    /** Dönemde takılan ya da sökülen takmalar. */
    @Query(
        """
        select m from TyreMount m
        where m.vehicleId = :vehicleId
          and ((m.mountedOn >= :from and m.mountedOn <= :to)
               or (m.removedOn >= :from and m.removedOn <= :to))
        order by m.mountedOn
        """)
    List<TyreMount> forLedger(
        @Param("vehicleId") UUID vehicleId,
        @Param("from") LocalDate from,
        @Param("to") LocalDate to);
  }

  public interface BreakdownRepository extends JpaRepository<Breakdown, UUID> {

    /**
     * Süzgeçli liste: {@code open} -1 hepsi, 1 süren, 0 kapanmış; dönem olay zamanına göre ({@code
     * [from, to)}); arama plaka, yer ve açıklamada.
     */
    @Query(
        """
        select b from Breakdown b
        where (:allTypes = true or b.type in :types)
          and (:allVehicles = true or b.vehicleId in :vehicleIds)
          and (:allBranches = true or b.branchId in :branchIds)
          and (:open = -1
               or (:open = 1 and b.serviceOutAt is null)
               or (:open = 0 and b.serviceOutAt is not null))
          and b.occurredAt >= :from and b.occurredAt < :to
          and (:term = ''
               or lower(coalesce(b.location, '')) like :term escape '\\'
               or lower(coalesce(b.description, '')) like :term escape '\\'
               or exists (select 1 from Vehicle v
                          where v.id = b.vehicleId and lower(v.plate) like :term escape '\\'))
        """)
    Page<Breakdown> search(
        @Param("allTypes") boolean allTypes,
        @Param("types") Collection<BreakdownType> types,
        @Param("allVehicles") boolean allVehicles,
        @Param("vehicleIds") Collection<UUID> vehicleIds,
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds,
        @Param("open") int open,
        @Param("from") Instant from,
        @Param("to") Instant to,
        @Param("term") String term,
        Pageable pageable);

    /** Duruşu {@code [from, to)} ile kesişen kayıtlar (süren duruş açık uçludur). */
    @Query(
        """
        select b from Breakdown b
        where b.occurredAt < :to and (b.serviceOutAt is null or b.serviceOutAt > :from)
        """)
    List<Breakdown> overlapping(@Param("from") Instant from, @Param("to") Instant to);

    /** Verilen araçlardan {@code at} anında duruşta olanların kayıtları. */
    @Query(
        """
        select b from Breakdown b
        where b.vehicleId in :vehicleIds and b.occurredAt <= :at
          and (b.serviceOutAt is null or b.serviceOutAt > :at)
        order by b.occurredAt desc
        """)
    List<Breakdown> downAt(
        @Param("vehicleIds") Collection<UUID> vehicleIds, @Param("at") Instant at);

    @Query(
        """
        select b from Breakdown b
        where b.vehicleId = :vehicleId and b.occurredAt >= :from and b.occurredAt < :to
        order by b.occurredAt
        """)
    List<Breakdown> forLedger(
        @Param("vehicleId") UUID vehicleId, @Param("from") Instant from, @Param("to") Instant to);
  }
}
