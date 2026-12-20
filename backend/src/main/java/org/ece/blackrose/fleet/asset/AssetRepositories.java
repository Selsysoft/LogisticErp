package org.ece.blackrose.fleet.asset;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.common.ListFilters;
import org.ece.blackrose.fleet.asset.AssetTypes.AssetStatus;
import org.ece.blackrose.fleet.asset.AssetTypes.AssignmentStatus;
import org.ece.blackrose.organization.BranchFilter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Demirbaş ve zimmet depoları (P7-B7). */
public final class AssetRepositories {

  private AssetRepositories() {}

  public interface FleetAssetRepository extends JpaRepository<FleetAsset, UUID> {

    /** Stok yazımı yarışsız: zimmet ve kapanış kartı kilitler. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from FleetAsset a where a.id = :id")
    Optional<FleetAsset> findForUpdate(@Param("id") UUID id);

    boolean existsBySerialNoIgnoreCaseAndIdNot(String serialNo, UUID id);

    /**
     * Süzgeçli liste: boş liste bayrağı "hepsi"; {@code assigned} -1 hepsi, 1 etkin zimmeti olan, 0
     * olmayan; arama ad, kod, seri no ve kategoride.
     */
    @Query(
        """
        select a from FleetAsset a
        where (:allCategories = true or a.category in :categories)
          and (:companyId is null or a.companyId = :companyId)
          and (:allBranches = true or a.branchId in :branchIds)
          and (:allStatuses = true or a.status in :statuses)
          and (:assigned = -1
               or (:assigned = 1 and exists (select 1 from FleetAssetAssignment x
                   where x.assetId = a.id
                     and x.status = org.ece.blackrose.fleet.asset.AssetTypes.AssignmentStatus.ACTIVE))
               or (:assigned = 0 and not exists (select 1 from FleetAssetAssignment x
                   where x.assetId = a.id
                     and x.status = org.ece.blackrose.fleet.asset.AssetTypes.AssignmentStatus.ACTIVE)))
          and (:term = ''
               or lower(a.name) like :term escape '\\'
               or lower(a.category) like :term escape '\\'
               or lower(coalesce(a.code, '')) like :term escape '\\'
               or lower(coalesce(a.serialNo, '')) like :term escape '\\')
        """)
    @SuppressWarnings("java:S107")
    Page<FleetAsset> search(
        @Param("allCategories") boolean allCategories,
        @Param("categories") Collection<String> categories,
        @Param("companyId") UUID companyId,
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds,
        @Param("allStatuses") boolean allStatuses,
        @Param("statuses") Collection<AssetStatus> statuses,
        @Param("assigned") int assigned,
        @Param("term") String term,
        Pageable pageable);

    /** Liste süzgeci; {@code filter} şirket ve kullanıcının iş yeri kapsamını taşır. */
    default Page<FleetAsset> search(
        Collection<String> categories,
        BranchFilter filter,
        Collection<AssetStatus> statuses,
        Boolean assigned,
        String term,
        Pageable pageable) {
      return search(
          ListFilters.all(categories),
          ListFilters.orPlaceholder(categories, ""),
          filter.companyId(),
          filter.allBranches(),
          filter.branchIds(),
          ListFilters.all(statuses),
          ListFilters.orPlaceholder(statuses, AssetStatus.ACTIVE),
          assigned == null ? -1 : assigned ? 1 : 0,
          term == null ? "" : term,
          pageable);
    }

    /** Hatırlatma: etkin, stoğu olan, bitişi {@code until} içinde ya da geçmiş kartlar. */
    @Query(
        """
        select a from FleetAsset a
        where a.status = org.ece.blackrose.fleet.asset.AssetTypes.AssetStatus.ACTIVE
          and a.quantity > 0 and a.endDate is not null and a.endDate <= :until
          and (:allBranches = true or a.branchId in :branchIds)
        order by a.endDate, a.name, a.id
        """)
    List<FleetAsset> dueBy(
        @Param("until") LocalDate until,
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds);

    /** Süzgeç seçenekleri: kapsamdaki kartların kategorileri. */
    @Query(
        """
        select distinct a.category from FleetAsset a
        where (:allBranches = true or a.branchId in :branchIds)
        order by a.category
        """)
    List<String> categories(
        @Param("allBranches") boolean allBranches, @Param("branchIds") Collection<UUID> branchIds);
  }

  public interface FleetAssetAssignmentRepository
      extends JpaRepository<FleetAssetAssignment, UUID> {

    /** Kapanış yarışsız: ikinci kapanış ilkinin bitmesini bekler ve kapanmış zimmeti görür. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from FleetAssetAssignment a where a.id = :id")
    Optional<FleetAssetAssignment> findForUpdate(@Param("id") UUID id);

    boolean existsByAssetId(UUID assetId);

    boolean existsByAssetIdAndStatus(UUID assetId, AssignmentStatus status);

    /**
     * Bir araca aynı adlı demirbaşın daha önce verilip verilmediğini (tüm durumlar, en yeni başta)
     * sorgular; mükerrer ekipman/zimmet uyarısı içindir.
     */
    @Query(
        """
        select x from FleetAssetAssignment x
        where x.vehicleId = :vehicleId
          and exists (select 1 from FleetAsset a
                      where a.id = x.assetId and lower(a.name) = lower(:name))
        order by x.assignedOn desc, x.createdAt desc
        """)
    List<FleetAssetAssignment> findVehicleHistoryByAssetName(
        @Param("vehicleId") UUID vehicleId, @Param("name") String name);

    /** Kartların etkin zimmet adetleri: {@code [assetId, toplam]}. */
    @Query(
        """
        select x.assetId, sum(x.quantity) from FleetAssetAssignment x
        where x.status = org.ece.blackrose.fleet.asset.AssetTypes.AssignmentStatus.ACTIVE
          and x.assetId in :assetIds
        group by x.assetId
        """)
    List<Object[]> activeQuantities(@Param("assetIds") Collection<UUID> assetIds);

    /** Süzgeçli zimmet listesi; arama demirbaş adı/kodu/seri no, plaka, sürücü ve açıklamada. */
    @Query(
        """
        select x from FleetAssetAssignment x
        where (:allAssets = true or x.assetId in :assetIds)
          and (:allVehicles = true or x.vehicleId in :vehicleIds)
          and (:allDrivers = true or x.driverId in :driverIds)
          and (:allStatuses = true or x.status in :statuses)
          and (:companyId is null or x.companyId = :companyId)
          and (:allBranches = true or x.branchId in :branchIds)
          and (:term = ''
               or lower(coalesce(x.notes, '')) like :term escape '\\'
               or lower(coalesce(x.closureNote, '')) like :term escape '\\'
               or exists (select 1 from FleetAsset a where a.id = x.assetId
                          and (lower(a.name) like :term escape '\\'
                               or lower(coalesce(a.code, '')) like :term escape '\\'
                               or lower(coalesce(a.serialNo, '')) like :term escape '\\'))
               or exists (select 1 from Vehicle v
                          where v.id = x.vehicleId and lower(v.plate) like :term escape '\\')
               or exists (select 1 from Driver d
                          where d.id = x.driverId and lower(d.fullName) like :term escape '\\'))
        """)
    @SuppressWarnings("java:S107")
    Page<FleetAssetAssignment> search(
        @Param("allAssets") boolean allAssets,
        @Param("assetIds") Collection<UUID> assetIds,
        @Param("allVehicles") boolean allVehicles,
        @Param("vehicleIds") Collection<UUID> vehicleIds,
        @Param("allDrivers") boolean allDrivers,
        @Param("driverIds") Collection<UUID> driverIds,
        @Param("allStatuses") boolean allStatuses,
        @Param("statuses") Collection<AssignmentStatus> statuses,
        @Param("companyId") UUID companyId,
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds,
        @Param("term") String term,
        Pageable pageable);

    /** Liste süzgeci; {@code filter} şirket ve kullanıcının iş yeri kapsamını taşır. */
    @SuppressWarnings("java:S107")
    default Page<FleetAssetAssignment> search(
        Collection<UUID> assetIds,
        Collection<UUID> vehicleIds,
        Collection<UUID> driverIds,
        Collection<AssignmentStatus> statuses,
        BranchFilter filter,
        String term,
        Pageable pageable) {
      return search(
          ListFilters.all(assetIds),
          ListFilters.orPlaceholder(assetIds, BranchFilter.NONE),
          ListFilters.all(vehicleIds),
          ListFilters.orPlaceholder(vehicleIds, BranchFilter.NONE),
          ListFilters.all(driverIds),
          ListFilters.orPlaceholder(driverIds, BranchFilter.NONE),
          ListFilters.all(statuses),
          ListFilters.orPlaceholder(statuses, AssignmentStatus.ACTIVE),
          filter.companyId(),
          filter.allBranches(),
          filter.branchIds(),
          term == null ? "" : term,
          pageable);
    }
  }
}
