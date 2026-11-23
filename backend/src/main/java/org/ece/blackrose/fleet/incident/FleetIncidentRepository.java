package org.ece.blackrose.fleet.incident;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.ListFilters;
import org.ece.blackrose.costshare.domain.CostShare;
import org.ece.blackrose.fleet.incident.IncidentTypes.IncidentStatus;
import org.ece.blackrose.fleet.incident.IncidentTypes.IncidentType;
import org.ece.blackrose.organization.BranchFilter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Ceza/hasar kayıtları (P7-B4). */
public interface FleetIncidentRepository extends JpaRepository<FleetIncident, UUID> {

  /** Masraf bu durumdaki bir olaya bağlı mı (masraf ters kayıt koruması). */
  boolean existsByVehicleExpenseIdAndStatus(UUID vehicleExpenseId, IncidentStatus status);

  /**
   * Süzgeçli liste: boş liste bayrağı "hepsi"; {@code paid} -1 hepsi, 0 ödenmemiş, 1 ödenmiş; arama
   * plaka, sürücü adı, yer, belge no ve açıklamada.
   */
  @Query(
      """
      select i from FleetIncident i
      where (:allTypes = true or i.type in :types)
        and (:allVehicles = true or i.vehicleId in :vehicleIds)
        and (:allDrivers = true or i.driverId in :driverIds)
        and (:allBranches = true or i.branchId in :branchIds)
        and (:paid = -1 or (:paid = 1 and i.paid = true) or (:paid = 0 and i.paid = false))
        and i.incidentDate >= :from and i.incidentDate <= :to
        and (:term = ''
             or lower(coalesce(i.location, '')) like :term escape '\\'
             or lower(coalesce(i.documentNo, '')) like :term escape '\\'
             or lower(coalesce(i.description, '')) like :term escape '\\'
             or exists (select 1 from Vehicle v
                        where v.id = i.vehicleId and lower(v.plate) like :term escape '\\')
             or exists (select 1 from Driver d
                        where d.id = i.driverId and lower(d.fullName) like :term escape '\\'))
      """)
  Page<FleetIncident> search(
      @Param("allTypes") boolean allTypes,
      @Param("types") Collection<IncidentType> types,
      @Param("allVehicles") boolean allVehicles,
      @Param("vehicleIds") Collection<UUID> vehicleIds,
      @Param("allDrivers") boolean allDrivers,
      @Param("driverIds") Collection<UUID> driverIds,
      @Param("allBranches") boolean allBranches,
      @Param("branchIds") Collection<UUID> branchIds,
      @Param("paid") int paid,
      @Param("from") LocalDate from,
      @Param("to") LocalDate to,
      @Param("term") String term,
      Pageable pageable);

  /** Liste süzgeci; {@code filter} kullanıcının iş yeri kapsamını taşır. */
  @SuppressWarnings("java:S107")
  default Page<FleetIncident> search(
      Collection<IncidentType> types,
      Collection<UUID> vehicleIds,
      Collection<UUID> driverIds,
      BranchFilter filter,
      Boolean paid,
      LocalDate from,
      LocalDate to,
      String term,
      Pageable pageable) {
    return search(
        ListFilters.all(types),
        ListFilters.orPlaceholder(types, IncidentType.TRAFFIC_FINE),
        ListFilters.all(vehicleIds),
        ListFilters.orPlaceholder(vehicleIds, BranchFilter.NONE),
        ListFilters.all(driverIds),
        ListFilters.orPlaceholder(driverIds, BranchFilter.NONE),
        filter.allBranches(),
        filter.branchIds(),
        paid == null ? -1 : paid ? 1 : 0,
        ListFilters.fromOrMin(from),
        ListFilters.toOrMax(to),
        term == null ? "" : term,
        pageable);
  }

  /** İndirimli ödeme günü {@code [from, to]} içinde olan ödenmemiş geçerli olaylar. */
  @Query(
      """
      select i from FleetIncident i
      where i.paid = false
        and i.status = org.ece.blackrose.fleet.incident.IncidentTypes.IncidentStatus.ACTIVE
        and i.discountDeadline >= :from and i.discountDeadline <= :to
        and (:allBranches = true or i.branchId in :branchIds)
      order by i.discountDeadline, i.incidentDate
      """)
  List<FleetIncident> discountDue(
      @Param("from") LocalDate from,
      @Param("to") LocalDate to,
      @Param("allBranches") boolean allBranches,
      @Param("branchIds") Collection<UUID> branchIds);

  /** Masrafların geçerli sürücü payları (bakiye saklanmaz, paydan okunur). */
  @Query(
      """
      select s from CostShare s
      where s.sourceType = org.ece.blackrose.costshare.domain.CostShareTypes.SourceType.VEHICLE_EXPENSE
        and s.sourceId in :expenseIds
        and s.party = org.ece.blackrose.costshare.domain.CostShareTypes.Party.DRIVER
        and s.status <> org.ece.blackrose.costshare.domain.CostShareTypes.Status.REVERSED
      """)
  List<CostShare> driverShares(@Param("expenseIds") Collection<UUID> expenseIds);
}
