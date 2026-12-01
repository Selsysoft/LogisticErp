package org.ece.blackrose.fleet.policy;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.fleet.policy.PolicyTypes.PolicyStatus;
import org.ece.blackrose.fleet.policy.PolicyTypes.PolicyType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Poliçe/MTV kayıtları (P7-B6). */
public interface VehiclePolicyRepository extends JpaRepository<VehiclePolicy, UUID> {

  List<VehiclePolicy> findByVehicleIdOrderByStartDateDescIdDesc(UUID vehicleId);

  /** Aracın verilen durumdaki, dönemi [from, to] ile kesişen kayıtları. */
  @Query(
      """
      select p from VehiclePolicy p
      where p.vehicleId = :vehicleId and p.status = :status
        and p.startDate <= :to and p.endDate >= :from
      order by p.startDate, p.id
      """)
  List<VehiclePolicy> activeOverlapping(
      @Param("vehicleId") UUID vehicleId,
      @Param("from") LocalDate from,
      @Param("to") LocalDate to,
      @Param("status") PolicyStatus status);

  /**
   * Mükerrer poliçe: aynı araç ve türde, poliçe no eşit ({@code policyNo} "" ise bakılmaz) ya da
   * dönemi birebir aynı etkin kayıt var mı.
   */
  @Query(
      """
      select count(p) > 0 from VehiclePolicy p
      where p.vehicleId = :vehicleId and p.type = :type and p.status = :status
        and ((:policyNo <> '' and lower(p.policyNo) = lower(:policyNo))
             or (p.startDate = :from and p.endDate = :to))
      """)
  boolean activeDuplicateExists(
      @Param("vehicleId") UUID vehicleId,
      @Param("type") PolicyType type,
      @Param("status") PolicyStatus status,
      @Param("policyNo") String policyNo,
      @Param("from") LocalDate from,
      @Param("to") LocalDate to);

  boolean existsByVehicleExpenseIdAndStatus(UUID vehicleExpenseId, PolicyStatus status);

  /** Uyarı merkezi (Paket 15 K4): verilen durum ve türlerdeki tüm kayıtlar, tek sorgu. */
  List<VehiclePolicy> findByStatusAndTypeIn(PolicyStatus status, Collection<PolicyType> types);
}
