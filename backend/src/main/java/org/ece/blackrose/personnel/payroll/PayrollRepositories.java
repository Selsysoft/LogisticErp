package org.ece.blackrose.personnel.payroll;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.fleet.domain.DriverAdvanceRequest;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceStatus;
import org.ece.blackrose.fleet.domain.DriverLeaveRequest;
import org.ece.blackrose.fleet.domain.DriverLeaveTypes.LeaveStatus;
import org.ece.blackrose.fleet.domain.DriverLeaveTypes.LeaveType;
import org.ece.blackrose.personnel.domain.Personnel;
import org.ece.blackrose.personnel.payroll.PayrollTypes.AccrualStatus;
import org.ece.blackrose.personnel.payroll.PayrollTypes.LineKind;
import org.ece.blackrose.personnel.payroll.PayrollTypes.SalaryPart;
import org.ece.blackrose.personnel.payroll.PayrollTypes.SalaryPaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Maaş tahakkuku, ödemesi ve satırı depoları (P8-B2). */
public final class PayrollRepositories {

  private PayrollRepositories() {}

  /** Sefer ücreti tahakkuku (DA-20b P3). */
  public interface TripFeeAccrualRepository extends JpaRepository<TripFeeAccrual, UUID> {

    List<TripFeeAccrual> findByPersonnelIdAndPeriodAndStatus(
        UUID personnelId, String period, String status);

    List<TripFeeAccrual> findByShipmentIdAndStatus(UUID shipmentId, String status);
  }

  public interface SalaryAccrualRepository extends JpaRepository<SalaryAccrual, UUID> {

    Optional<SalaryAccrual> findByPersonnelIdAndPeriodAndPartAndStatus(
        UUID personnelId, String period, SalaryPart part, AccrualStatus status);

    List<SalaryAccrual> findByPersonnelIdInAndPeriodAndStatus(
        Collection<UUID> personnelIds, String period, AccrualStatus status);

    /**
     * Liste: dönemde tahakkuku ya da dönemle kesişen maaş tanımı olan personel. {@code allBranches}
     * yanlışsa yalnız {@code branchIds}; {@code anyCompany} yanlışsa yalnız {@code companyIds};
     * {@code search} boş dizgi = süzgeç yok.
     */
    @Query(
        """
        select p from Personnel p
        where (:allBranches = true or p.branchId in :branchIds)
          and (:anyCompany = true or p.companyId in :companyIds)
          and (:search = '' or lower(p.fullName) like :search)
          and (exists (select a.id from SalaryAccrual a
                       where a.personnelId = p.id and a.period = :period)
               or exists (select s.id from SalaryDefinition s
                          where s.personnelId = p.id and s.validFrom <= :end
                            and (s.validTo is null or s.validTo >= :start)))
        order by p.fullName, p.id
        """)
    List<Personnel> payrollPeople(
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds,
        @Param("anyCompany") boolean anyCompany,
        @Param("companyIds") Collection<UUID> companyIds,
        @Param("search") String search,
        @Param("period") String period,
        @Param("start") LocalDate start,
        @Param("end") LocalDate end);
  }

  public interface SalaryPaymentRepository extends JpaRepository<SalaryPayment, UUID> {

    Optional<SalaryPayment> findByClientKey(String clientKey);

    Optional<SalaryPayment> findBySettlementId(UUID settlementId);

    Optional<SalaryPayment> findByAccrualIdAndStatus(UUID accrualId, SalaryPaymentStatus status);

    List<SalaryPayment> findByPersonnelIdInAndPeriodAndStatus(
        Collection<UUID> personnelIds, String period, SalaryPaymentStatus status);
  }

  /** Kişi + satır türü toplamı (tüm dönemler, kayıtlı ödemeler). */
  interface KindTotal {
    UUID getPersonnelId();

    LineKind getKind();

    BigDecimal getTotal();
  }

  public interface SalaryPaymentLineRepository extends JpaRepository<SalaryPaymentLine, UUID> {

    List<SalaryPaymentLine> findByPaymentIdIn(Collection<UUID> paymentIds);

    @Query(
        """
        select p.personnelId as personnelId, l.kind as kind, sum(l.amount) as total
        from SalaryPaymentLine l, SalaryPayment p
        where p.id = l.paymentId and p.personnelId in :people and p.status = :posted
          and l.kind in :kinds
        group by p.personnelId, l.kind
        """)
    List<KindTotal> kindTotals(
        @Param("people") Collection<UUID> personnelIds,
        @Param("posted") SalaryPaymentStatus posted,
        @Param("kinds") Collection<LineKind> kinds);

    /** Aynı personel + dönem + sefer (ikisi de boş olabilir) için kayıtlı prim var mı. */
    @Query(
        """
        select count(l) > 0 from SalaryPaymentLine l, SalaryPayment p
        where p.id = l.paymentId and p.personnelId = :person and p.period = :period
          and p.status = :posted and l.kind = :bonus
          and ((:shipment is null and l.shipmentId is null) or l.shipmentId = :shipment)
        """)
    boolean bonusExists(
        @Param("person") UUID personnelId,
        @Param("period") String period,
        @Param("shipment") UUID shipmentId,
        @Param("posted") SalaryPaymentStatus posted,
        @Param("bonus") LineKind bonus);

    /** Dönemle kesişen onaylı ücretsiz izinler. */
    @Query(
        """
        select r from DriverLeaveRequest r
        where r.driverId in :drivers and r.deleted = false and r.status = :status
          and r.leaveType = :type and r.startDate <= :end and r.endDate >= :start
        """)
    List<DriverLeaveRequest> leaves(
        @Param("drivers") Collection<UUID> driverIds,
        @Param("status") LeaveStatus status,
        @Param("type") LeaveType type,
        @Param("start") LocalDate start,
        @Param("end") LocalDate end);

    /** Ödenmiş (PAID) avanslar. */
    @Query(
        """
        select r from DriverAdvanceRequest r
        where r.driverId in :drivers and r.deleted = false and r.status = :status
        """)
    List<DriverAdvanceRequest> advances(
        @Param("drivers") Collection<UUID> driverIds, @Param("status") AdvanceStatus status);

    @Query("select count(s) > 0 from Shipment s where s.id = :id")
    boolean shipmentExists(@Param("id") UUID id);
  }
}
