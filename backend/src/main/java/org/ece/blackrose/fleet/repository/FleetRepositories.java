package org.ece.blackrose.fleet.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.common.ListFilters;
import org.ece.blackrose.fleet.domain.ComplianceDocument;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.DriverDocument;
import org.ece.blackrose.fleet.domain.FleetSettings;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleKind;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleStatus;
import org.ece.blackrose.fleet.domain.PersonnelDocumentType;
import org.ece.blackrose.fleet.domain.ResourceBlock;
import org.ece.blackrose.fleet.domain.TrackingProvider;
import org.ece.blackrose.fleet.domain.TractorTrailerAssignment;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleDriverAssignment;
import org.ece.blackrose.fleet.domain.VehicleExpense;
import org.ece.blackrose.fleet.domain.VehicleOdometerReading;
import org.ece.blackrose.fleet.domain.VehicleOperationOverride;
import org.ece.blackrose.organization.BranchFilter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public final class FleetRepositories {

  /** Açık uçlu (bitişsiz) aralığın sorgudaki üst sınırı. */
  public static final LocalDate OPEN_END = LocalDate.of(9999, 12, 31);

  private FleetRepositories() {}

  public interface VehicleRepository extends JpaRepository<Vehicle, UUID> {

    Optional<Vehicle> findByPlate(String plate);

    List<Vehicle> findByPlateIn(Collection<String> plates);

    /** Aynı sağlayıcıda cihaz seri numarası tekildir (V44 {@code vehicle_tracking_device_uq}). */
    Optional<Vehicle> findFirstByTrackingProviderIdAndTrackingDeviceSerial(
        UUID trackingProviderId, String trackingDeviceSerial);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vehicle v where v.id = :id")
    Optional<Vehicle> findForUpdate(@Param("id") UUID id);

    @Query(
        """
        select v from Vehicle v
        where (:search = '' or lower(v.plate) like concat('%', :search, '%')
               or lower(coalesce(v.brand, '')) like concat('%', :search, '%'))
          and (:kind is null or v.kind = :kind)
          and (:status is null or v.status = :status)
          and (:allBranches = true or v.branchId is null or v.branchId in :branchIds)
        """)
    Page<Vehicle> search(
        @Param("search") String search,
        @Param("kind") VehicleKind kind,
        @Param("status") VehicleStatus status,
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds,
        Pageable pageable);

    /** Şubesiz araç her kullanıcıya görünür. Tür/durum boşsa süzülmez (2.7). */
    default Page<Vehicle> search(
        String search,
        VehicleKind kind,
        VehicleStatus status,
        BranchFilter filter,
        Pageable pageable) {
      return search(search, kind, status, filter.allBranches(), filter.branchIds(), pageable);
    }
  }

  public interface VehicleOperationOverrideRepository
      extends JpaRepository<VehicleOperationOverride, UUID> {

    Optional<VehicleOperationOverride> findByVehicleId(UUID vehicleId);

    List<VehicleOperationOverride> findByVehicleIdIn(Collection<UUID> vehicleIds);
  }

  public interface DriverRepository extends JpaRepository<Driver, UUID> {

    Optional<Driver> findByCode(String code);

    Optional<Driver> findByUserId(UUID userId);

    /** Kimlik no hash'i (PersonalDataProtector) tekildir; aramada da kullanılır. */
    Optional<Driver> findByNationalIdHash(String nationalIdHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Driver d where d.id = :id")
    Optional<Driver> findForUpdate(@Param("id") UUID id);

    @Query(
        """
        select d from Driver d
        where (:search = '' or lower(d.fullName) like concat('%', :search, '%')
               or lower(d.code) like concat('%', :search, '%'))
          and (:allBranches = true or d.branchId in :branchIds)
        """)
    Page<Driver> search(
        @Param("search") String search,
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds,
        Pageable pageable);

    /**
     * V46'dan beri her sürücünün iş yeri vardır; LIMITED kullanıcı yalnız kendi iş yerlerini görür.
     */
    default Page<Driver> search(String search, BranchFilter filter, Pageable pageable) {
      return search(search, filter.allBranches(), filter.branchIds(), pageable);
    }
  }

  /** Araç–sürücü eşlemesi; {@code validTo} boş = güncel. Aralıklar gün dahil kapalıdır. */
  public interface VehicleDriverAssignmentRepository
      extends JpaRepository<VehicleDriverAssignment, UUID> {

    Optional<VehicleDriverAssignment> findFirstByVehicleIdAndValidToIsNull(UUID vehicleId);

    Optional<VehicleDriverAssignment> findFirstByDriverIdAndValidToIsNull(UUID driverId);

    List<VehicleDriverAssignment> findByVehicleIdOrderByValidFromDesc(UUID vehicleId);

    List<VehicleDriverAssignment> findByDriverIdOrderByValidFromDesc(UUID driverId);

    List<VehicleDriverAssignment> findByVehicleIdInAndValidToIsNull(Collection<UUID> vehicleIds);

    @Query(
        """
        select a from VehicleDriverAssignment a
        where a.vehicleId = :vehicleId
          and a.validFrom <= :to
          and (a.validTo is null or a.validTo >= :from)
        """)
    List<VehicleDriverAssignment> overlappingByVehicleUntil(
        @Param("vehicleId") UUID vehicleId,
        @Param("from") LocalDate from,
        @Param("to") LocalDate to);

    /** [from, to] (gün dahil) ile kesişen eşlemeler; {@code to} boş = açık uç. */
    default List<VehicleDriverAssignment> overlappingByVehicle(
        UUID vehicleId, LocalDate from, LocalDate to) {
      return overlappingByVehicleUntil(vehicleId, from, to == null ? OPEN_END : to);
    }

    /** [from, to] ile kesişen tüm eşlemeler (takım önerisi için tek sorgu). */
    @Query(
        """
        select a from VehicleDriverAssignment a
        where a.validFrom <= :to
          and (a.validTo is null or a.validTo >= :from)
        """)
    List<VehicleDriverAssignment> overlappingAny(
        @Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query(
        """
        select a from VehicleDriverAssignment a
        where a.driverId = :driverId
          and a.validFrom <= :to
          and (a.validTo is null or a.validTo >= :from)
        """)
    List<VehicleDriverAssignment> overlappingByDriverUntil(
        @Param("driverId") UUID driverId, @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** [from, to] (gün dahil) ile kesişen eşlemeler; {@code to} boş = açık uç. */
    default List<VehicleDriverAssignment> overlappingByDriver(
        UUID driverId, LocalDate from, LocalDate to) {
      return overlappingByDriverUntil(driverId, from, to == null ? OPEN_END : to);
    }
  }

  /** Çekici–dorse eşlemesi; {@code validTo} boş = güncel. */
  public interface TractorTrailerAssignmentRepository
      extends JpaRepository<TractorTrailerAssignment, UUID> {

    Optional<TractorTrailerAssignment> findFirstByTractorIdAndValidToIsNull(UUID tractorId);

    Optional<TractorTrailerAssignment> findFirstByTrailerIdAndValidToIsNull(UUID trailerId);

    List<TractorTrailerAssignment> findByTractorIdOrderByValidFromDesc(UUID tractorId);

    List<TractorTrailerAssignment> findByTrailerIdOrderByValidFromDesc(UUID trailerId);

    List<TractorTrailerAssignment> findByTractorIdInAndValidToIsNull(Collection<UUID> tractorIds);

    List<TractorTrailerAssignment> findByTrailerIdInAndValidToIsNull(Collection<UUID> trailerIds);

    @Query(
        """
        select a from TractorTrailerAssignment a
        where a.tractorId = :tractorId
          and a.validFrom <= :to
          and (a.validTo is null or a.validTo >= :from)
        """)
    List<TractorTrailerAssignment> overlappingByTractorUntil(
        @Param("tractorId") UUID tractorId,
        @Param("from") LocalDate from,
        @Param("to") LocalDate to);

    /** [from, to] (gün dahil) ile kesişen eşlemeler; {@code to} boş = açık uç. */
    default List<TractorTrailerAssignment> overlappingByTractor(
        UUID tractorId, LocalDate from, LocalDate to) {
      return overlappingByTractorUntil(tractorId, from, to == null ? OPEN_END : to);
    }

    /** [from, to] ile kesişen tüm eşlemeler (takım önerisi için tek sorgu). */
    @Query(
        """
        select a from TractorTrailerAssignment a
        where a.validFrom <= :to
          and (a.validTo is null or a.validTo >= :from)
        """)
    List<TractorTrailerAssignment> overlappingAny(
        @Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query(
        """
        select a from TractorTrailerAssignment a
        where a.trailerId = :trailerId
          and a.validFrom <= :to
          and (a.validTo is null or a.validTo >= :from)
        """)
    List<TractorTrailerAssignment> overlappingByTrailerUntil(
        @Param("trailerId") UUID trailerId,
        @Param("from") LocalDate from,
        @Param("to") LocalDate to);

    /** [from, to] (gün dahil) ile kesişen eşlemeler; {@code to} boş = açık uç. */
    default List<TractorTrailerAssignment> overlappingByTrailer(
        UUID trailerId, LocalDate from, LocalDate to) {
      return overlappingByTrailerUntil(trailerId, from, to == null ? OPEN_END : to);
    }
  }

  public interface VehicleOdometerReadingRepository
      extends JpaRepository<VehicleOdometerReading, UUID> {

    Page<VehicleOdometerReading> findByVehicleIdOrderByReadingDateDescCreatedAtDesc(
        UUID vehicleId, Pageable pageable);

    /** En yüksek sayaç değeri (km geriye gidemez denetimi). */
    Optional<VehicleOdometerReading> findFirstByVehicleIdOrderByOdometerKmDesc(UUID vehicleId);

    /** Verilen gün ve öncesindeki en yüksek sayaç (geriye gitme denetimi, P2-A). */
    Optional<VehicleOdometerReading>
        findFirstByVehicleIdAndReadingDateLessThanEqualOrderByOdometerKmDesc(
            UUID vehicleId, LocalDate date);

    /** Verilen günden sonraki en düşük sayaç (geriye dönük kaydın üst sınırı, P2-A). */
    Optional<VehicleOdometerReading> findFirstByVehicleIdAndReadingDateAfterOrderByOdometerKmAsc(
        UUID vehicleId, LocalDate date);

    List<VehicleOdometerReading> findByShipmentLegId(UUID shipmentLegId);

    Optional<VehicleOdometerReading> findByIdAndVehicleId(UUID id, UUID vehicleId);
  }

  public interface TrackingProviderRepository extends JpaRepository<TrackingProvider, UUID> {

    List<TrackingProvider> findAllByOrderByNameAsc();

    List<TrackingProvider> findByEnabledTrueOrderByNameAsc();

    boolean existsByNameIgnoreCase(String name);
  }

  public interface PersonnelDocumentTypeRepository
      extends JpaRepository<PersonnelDocumentType, UUID> {

    List<PersonnelDocumentType> findAllByOrderByNameAsc();

    List<PersonnelDocumentType> findByActiveTrueOrderByNameAsc();

    Optional<PersonnelDocumentType> findByCode(String code);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, UUID id);
  }

  public interface DriverDocumentRepository extends JpaRepository<DriverDocument, UUID> {

    List<DriverDocument> findByDriverIdOrderByCreatedAtDesc(UUID driverId);

    List<DriverDocument> findByDriverIdIn(Collection<UUID> driverIds);

    boolean existsByDocumentTypeId(UUID documentTypeId);
  }

  public interface ComplianceDocumentRepository extends JpaRepository<ComplianceDocument, UUID> {

    List<ComplianceDocument> findBySubjectTypeAndSubjectIdOrderByExpiresOnDesc(
        SubjectType subjectType, UUID subjectId);

    List<ComplianceDocument> findBySubjectTypeAndSubjectIdIn(
        SubjectType subjectType, Collection<UUID> subjectIds);

    /** Her araç/sürücü ve belge türü için son geçerlilik tarihli belge. */
    @Query(
        value =
            """
            select * from (
              select distinct on (subject_type, subject_id, doc_type) *
              from compliance_document
              where deleted = false
              order by subject_type, subject_id, doc_type, expires_on desc
            ) latest
            where expires_on <= :until
            order by expires_on
            """,
        nativeQuery = true)
    List<ComplianceDocument> latestExpiringBy(@Param("until") LocalDate until);
  }

  public interface VehicleExpenseRepository extends JpaRepository<VehicleExpense, UUID> {

    /** Aracın giderlerde girilen en yüksek km'si (güncel sayacın yeniden hesabı). */
    Optional<VehicleExpense> findFirstByVehicleIdAndOdometerKmNotNullOrderByOdometerKmDesc(
        UUID vehicleId);

    /** Yakıt ekstresinin (iptal edilmemiş) satır giderleri. */
    List<VehicleExpense> findByFuelStatementId(UUID fuelStatementId);

    /**
     * Masraf listesi (Paket 4 düzeltmesi): boş liste bayrağı "hepsi" demektir; tarih sınırları
     * {@code ListFilters} nöbetçileriyle, {@code term} küçük harfli LIKE deseni ya da "" gelir.
     * Arama açıklama, istasyon ve plakada yapılır.
     */
    @Query(
        """
        select e from VehicleExpense e
        where (:allVehicles = true or e.vehicleId in :vehicleIds)
          and (:allKinds = true or e.kind in :kinds)
          and (:allBranches = true or e.branchId in :branchIds)
          and e.expenseDate >= :from and e.expenseDate <= :to
          and (:term = ''
               or lower(coalesce(e.description, '')) like :term escape '\\'
               or lower(coalesce(e.station, '')) like :term escape '\\'
               or exists (select 1 from Vehicle v
                          where v.id = e.vehicleId and lower(v.plate) like :term escape '\\'))
        """)
    Page<VehicleExpense> search(
        @Param("allVehicles") boolean allVehicles,
        @Param("vehicleIds") Collection<UUID> vehicleIds,
        @Param("allKinds") boolean allKinds,
        @Param("kinds") Collection<ExpenseKind> kinds,
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds,
        @Param("from") LocalDate from,
        @Param("to") LocalDate to,
        @Param("term") String term,
        Pageable pageable);

    /** Süzgeçli masraf listesi; {@code filter} kullanıcının iş yeri kapsamını taşır. */
    default Page<VehicleExpense> search(
        Collection<UUID> vehicleIds,
        Collection<ExpenseKind> kinds,
        BranchFilter filter,
        LocalDate from,
        LocalDate to,
        String term,
        Pageable pageable) {
      return search(
          ListFilters.all(vehicleIds),
          ListFilters.orPlaceholder(vehicleIds, BranchFilter.NONE),
          ListFilters.all(kinds),
          ListFilters.orPlaceholder(kinds, ExpenseKind.FUEL),
          filter.allBranches(),
          filter.branchIds(),
          ListFilters.fromOrMin(from),
          ListFilters.toOrMax(to),
          term == null ? "" : term,
          pageable);
    }

    List<VehicleExpense> findByExpenseDateBetween(LocalDate from, LocalDate to);

    List<VehicleExpense> findByVehicleIdInAndExpenseDateBetween(
        Collection<UUID> vehicleIds, LocalDate from, LocalDate to);

    List<VehicleExpense> findByVehicleIdAndKindOrderByOdometerKmAscExpenseDateAsc(
        UUID vehicleId, ExpenseKind kind);

    /** Her araç için son bakım planı. */
    @Query(
        value =
            """
            select distinct on (vehicle_id) * from vehicle_expense
            where deleted = false and (next_due_date is not null or next_due_km is not null)
            order by vehicle_id, expense_date desc, created_at desc
            """,
        nativeQuery = true)
    List<VehicleExpense> latestMaintenancePlans();
  }

  public interface ResourceBlockRepository extends JpaRepository<ResourceBlock, UUID> {

    List<ResourceBlock> findBySubjectTypeAndSubjectIdOrderByStartDateDesc(
        SubjectType subjectType, UUID subjectId);

    @Query(
        """
        select b from ResourceBlock b
        where b.subjectType = :type and b.startDate <= :end and b.endDate >= :start
        """)
    List<ResourceBlock> overlapping(
        @Param("type") SubjectType type,
        @Param("start") LocalDate start,
        @Param("end") LocalDate end);
  }

  public interface FleetSettingsRepository extends JpaRepository<FleetSettings, Integer> {}
}
