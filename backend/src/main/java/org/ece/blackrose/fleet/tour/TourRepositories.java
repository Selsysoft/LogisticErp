package org.ece.blackrose.fleet.tour;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.ListFilters;
import org.ece.blackrose.fleet.tour.TourTypes.TourStatus;
import org.ece.blackrose.organization.BranchFilter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Tur kartı ve sabit gider tanımı depoları (K12). */
public final class TourRepositories {

  private TourRepositories() {}

  public interface VehicleTourRepository extends JpaRepository<VehicleTour, UUID> {

    @Query(value = "select nextval('vehicle_tour_no_seq')", nativeQuery = true)
    long nextNumber();

    /**
     * Aramalı süzgeçli liste; boş liste bayrağı "hepsi"; {@code term} {@link ListFilters#likeTerm}
     * deseni ya da "". Arama tur no, not, çekici/dorse plakası ve sürücü adında.
     */
    @Query(
        """
        select t from VehicleTour t
        where (:allBranches = true or t.branchId in :branchIds)
          and (:allCompanies = true or t.companyId in :companyIds)
          and (:allVehicles = true or t.tractorId in :vehicleIds or t.trailerId in :vehicleIds)
          and (:allDrivers = true or t.driverId in :driverIds)
          and (:allStatuses = true or t.status in :statuses)
          and t.endDate >= :from and t.startDate <= :to
          and (:term = ''
               or lower(t.tourNo) like :term escape '\\'
               or lower(coalesce(t.note, '')) like :term escape '\\'
               or exists (select 1 from Vehicle v
                          where (v.id = t.tractorId or v.id = t.trailerId)
                            and lower(v.plate) like :term escape '\\')
               or exists (select 1 from Driver d
                          where d.id = t.driverId and lower(d.fullName) like :term escape '\\'))
        """)
    @SuppressWarnings("java:S107")
    Page<VehicleTour> search(
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds,
        @Param("allCompanies") boolean allCompanies,
        @Param("companyIds") Collection<UUID> companyIds,
        @Param("allVehicles") boolean allVehicles,
        @Param("vehicleIds") Collection<UUID> vehicleIds,
        @Param("allDrivers") boolean allDrivers,
        @Param("driverIds") Collection<UUID> driverIds,
        @Param("allStatuses") boolean allStatuses,
        @Param("statuses") Collection<TourStatus> statuses,
        @Param("from") LocalDate from,
        @Param("to") LocalDate to,
        @Param("term") String term,
        Pageable pageable);

    @SuppressWarnings("java:S107")
    default Page<VehicleTour> search(
        BranchFilter filter,
        Collection<UUID> companyIds,
        Collection<UUID> vehicleIds,
        Collection<UUID> driverIds,
        Collection<TourStatus> statuses,
        LocalDate from,
        LocalDate to,
        String search,
        Pageable pageable) {
      return search(
          filter.allBranches(),
          filter.branchIds(),
          ListFilters.all(companyIds),
          ListFilters.orPlaceholder(companyIds, BranchFilter.NONE),
          ListFilters.all(vehicleIds),
          ListFilters.orPlaceholder(vehicleIds, BranchFilter.NONE),
          ListFilters.all(driverIds),
          ListFilters.orPlaceholder(driverIds, BranchFilter.NONE),
          ListFilters.all(statuses),
          ListFilters.orPlaceholder(statuses, TourStatus.DRAFT),
          ListFilters.fromOrMin(from),
          ListFilters.toOrMax(to),
          ListFilters.likeTerm(search),
          pageable);
    }

    /** Araç-ay mutabakatı: çekicilerin [from, to] ile kesişen turları. */
    @Query(
        """
        select t from VehicleTour t
        where t.tractorId in :tractorIds and t.startDate <= :to and t.endDate >= :from
        order by t.tractorId, t.startDate
        """)
    List<VehicleTour> overlappingMonth(
        @Param("tractorIds") Collection<UUID> tractorIds,
        @Param("from") LocalDate from,
        @Param("to") LocalDate to);
  }

  /** Kapanış anlık görüntüsü (K12b). */
  public interface VehicleTourFixedShareRepository
      extends JpaRepository<VehicleTourFixedShare, UUID> {

    List<VehicleTourFixedShare> findByTourIdOrderByLineNoAsc(UUID tourId);

    List<VehicleTourFixedShare> findByTourIdInOrderByLineNoAsc(Collection<UUID> tourIds);
  }

  public interface VehicleTourShipmentRepository extends JpaRepository<VehicleTourShipment, UUID> {

    List<VehicleTourShipment> findByTourIdOrderByCreatedAtAsc(UUID tourId);

    List<VehicleTourShipment> findByShipmentIdIn(Collection<UUID> shipmentIds);

    List<VehicleTourShipment> findByTourIdInOrderByCreatedAtAsc(Collection<UUID> tourIds);
  }

  public interface VehicleTourEntitlementRepository
      extends JpaRepository<VehicleTourEntitlement, UUID> {

    List<VehicleTourEntitlement> findByTourIdOrderByCreatedAtAsc(UUID tourId);

    List<VehicleTourEntitlement> findByTourIdInOrderByCreatedAtAsc(Collection<UUID> tourIds);
  }

  public interface FixedCostDefinitionRepository extends JpaRepository<FixedCostDefinition, UUID> {

    java.util.Optional<FixedCostDefinition> findByVehiclePolicyId(UUID vehiclePolicyId);

    /** Aracın aynı türdeki poliçe kaynaklı tanımları (elle tanım çakışma denetimi). */
    List<FixedCostDefinition> findByVehicleIdAndKindAndSource(
        UUID vehicleId, TourTypes.FixedCostKind kind, TourTypes.FixedCostSource source);

    /** Tur hesabı adayları: araç(lar), sürücü ve kiracı geneli; tarih süzgeci çağıranda. */
    @Query(
        """
        select f from FixedCostDefinition f
        where (f.companyId is null or f.companyId = :companyId)
          and (f.scope = :tenant
               or (f.scope = :vehicle and f.vehicleId in :vehicleIds)
               or (f.scope = :driverScope and f.driverId = :driverId))
        order by f.kind, f.label
        """)
    List<FixedCostDefinition> candidates(
        @Param("companyId") UUID companyId,
        @Param("vehicleIds") Collection<UUID> vehicleIds,
        @Param("driverId") UUID driverId,
        @Param("tenant") TourTypes.FixedCostScope tenant,
        @Param("vehicle") TourTypes.FixedCostScope vehicle,
        @Param("driverScope") TourTypes.FixedCostScope driverScope);

    default List<FixedCostDefinition> candidates(
        UUID companyId, Collection<UUID> vehicleIds, UUID driverId) {
      return candidates(
          companyId,
          vehicleIds,
          driverId,
          TourTypes.FixedCostScope.TENANT,
          TourTypes.FixedCostScope.VEHICLE,
          TourTypes.FixedCostScope.DRIVER);
    }

    /**
     * Araç-ay mutabakatı: kiracı geneli ve verilen araçların tanımları (tarih süzgeci çağıranda).
     */
    @Query(
        """
        select f from FixedCostDefinition f
        where f.scope = :tenant or (f.scope = :vehicle and f.vehicleId in :vehicleIds)
        order by f.kind, f.label
        """)
    List<FixedCostDefinition> forVehicles(
        @Param("vehicleIds") Collection<UUID> vehicleIds,
        @Param("tenant") TourTypes.FixedCostScope tenant,
        @Param("vehicle") TourTypes.FixedCostScope vehicle);

    default List<FixedCostDefinition> forVehicles(Collection<UUID> vehicleIds) {
      return forVehicles(
          vehicleIds, TourTypes.FixedCostScope.TENANT, TourTypes.FixedCostScope.VEHICLE);
    }

    /** Liste: boş liste bayrağı "hepsi"; vehicleId/driverId süzgeci kapsamla birlikte. */
    @Query(
        """
        select f from FixedCostDefinition f
        where (:allScopes = true or f.scope in :scopes)
          and (:allVehicles = true or f.vehicleId in :vehicleIds)
          and (:allDrivers = true or f.driverId in :driverIds)
          and (:term = '' or lower(f.label) like :term escape '\\')
        order by f.scope, f.kind, f.label
        """)
    @SuppressWarnings("java:S107")
    List<FixedCostDefinition> search(
        @Param("allScopes") boolean allScopes,
        @Param("scopes") Collection<TourTypes.FixedCostScope> scopes,
        @Param("allVehicles") boolean allVehicles,
        @Param("vehicleIds") Collection<UUID> vehicleIds,
        @Param("allDrivers") boolean allDrivers,
        @Param("driverIds") Collection<UUID> driverIds,
        @Param("term") String term);
  }
}
