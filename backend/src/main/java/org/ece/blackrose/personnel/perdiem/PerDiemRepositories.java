package org.ece.blackrose.personnel.perdiem;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.PerDiemStatus;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.TariffScope;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Harcırah depoları (P8-B3). */
public final class PerDiemRepositories {

  private PerDiemRepositories() {}

  public interface PerDiemTariffRepository extends JpaRepository<PerDiemTariff, UUID> {

    /** Görünür şirketlerin tarifeleri; {@code all} ise tüm şirketler. */
    @Query(
        """
        select t from PerDiemTariff t
        where (:all = true or t.companyId in :companies)
        order by t.scope, t.validFrom desc
        """)
    List<PerDiemTariff> visible(
        @Param("all") boolean all, @Param("companies") Collection<UUID> companies);

    /** Aynı şirket + kapsamda verilen aralıkla kesişen diğer tarifeler. */
    @Query(
        """
        select t from PerDiemTariff t
        where t.companyId = :company and t.scope = :scope and t.id <> :self
          and t.validFrom <= :end and (t.validTo is null or t.validTo >= :start)
        """)
    List<PerDiemTariff> overlapping(
        @Param("company") UUID companyId,
        @Param("scope") TariffScope scope,
        @Param("self") UUID self,
        @Param("start") LocalDate start,
        @Param("end") LocalDate end);

    /** Verilen günde geçerli tarife (en geç başlayan önce). */
    @Query(
        """
        select t from PerDiemTariff t
        where t.companyId = :company and t.scope = :scope and t.validFrom <= :day
          and (t.validTo is null or t.validTo >= :day)
        order by t.validFrom desc
        """)
    List<PerDiemTariff> applicable(
        @Param("company") UUID companyId,
        @Param("scope") TariffScope scope,
        @Param("day") LocalDate day);
  }

  public interface PerDiemRepository extends JpaRepository<PerDiem, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PerDiem p where p.id = :id")
    Optional<PerDiem> findForUpdate(@Param("id") UUID id);

    List<PerDiem> findByShipmentIdAndStatusNot(UUID shipmentId, PerDiemStatus status);

    Optional<PerDiem> findBySettlementId(UUID settlementId);

    @Query(
        """
        select p from PerDiem p
        where (:all = true or p.branchId in :branches)
          and (:status is null or p.status = :status)
          and (:driver is null or p.driverId = :driver)
          and (:shipment is null or p.shipmentId = :shipment)
        order by p.approvalDate desc, p.createdAt desc
        """)
    List<PerDiem> list(
        @Param("all") boolean all,
        @Param("branches") Collection<UUID> branches,
        @Param("status") PerDiemStatus status,
        @Param("driver") UUID driverId,
        @Param("shipment") UUID shipmentId);
  }
}
