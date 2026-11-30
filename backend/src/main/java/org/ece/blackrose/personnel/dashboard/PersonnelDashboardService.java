package org.ece.blackrose.personnel.dashboard;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceStatus;
import org.ece.blackrose.fleet.domain.DriverLeaveTypes.LeaveStatus;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.personnel.dashboard.PersonnelDashboardDtos.LastPayment;
import org.ece.blackrose.personnel.dashboard.PersonnelDashboardDtos.MoneyTotal;
import org.ece.blackrose.personnel.dashboard.PersonnelDashboardDtos.PersonnelDashboardResponse;
import org.ece.blackrose.personnel.domain.PersonnelTypes.PersonnelStatus;
import org.ece.blackrose.personnel.payroll.PayrollTypes.LineKind;
import org.ece.blackrose.personnel.payroll.PayrollTypes.SalaryPaymentStatus;
import org.ece.blackrose.personnel.service.AdvanceOffsets;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Personel panosu (P11-B3, 9.24): aktif, izinde, müsait personel; açık avans, açık borç, son ödeme.
 * Her sayı kayıtlardan anlık hesaplanır (saklı sonuç yok). Açık avans {@link AdvanceOffsets}, açık
 * borç devreden kesinti − borç mahsubu (eksiye düşmez); DriverEarningsService ile aynı tanım. Mali
 * alanlar yalnız PAYROLL_VIEW ile.
 */
@Service
public class PersonnelDashboardService {

  private static final String PAYROLL_VIEW = "PAYROLL_VIEW";
  private static final Set<ShipmentStatus> ON_ROAD =
      Set.of(ShipmentStatus.LOADED, ShipmentStatus.IN_TRANSIT);

  @PersistenceContext private EntityManager entityManager;
  private final BranchScopeService scope;
  private final AdvanceOffsets advanceOffsets;
  private final TenantClock clock;

  public PersonnelDashboardService(
      BranchScopeService scope, AdvanceOffsets advanceOffsets, TenantClock clock) {
    this.scope = scope;
    this.advanceOffsets = advanceOffsets;
    this.clock = clock;
  }

  /** Personel satırı (pano için gerekli alanlar). */
  private record Card(UUID id, UUID driverId, PersonnelStatus status, String fullName) {}

  @Transactional(readOnly = true)
  public PersonnelDashboardResponse dashboard(UUID companyId, List<UUID> branchIds) {
    BranchFilter filter = scope.filter(companyId, branchIds);
    LocalDate today = clock.today();
    List<Card> cards = cards(filter);
    List<Card> active = cards.stream().filter(c -> c.status() == PersonnelStatus.ACTIVE).toList();
    Set<UUID> activeDrivers = new HashSet<>();
    for (Card c : active) {
      if (c.driverId() != null) {
        activeDrivers.add(c.driverId());
      }
    }
    Set<UUID> onLeave = onLeave(activeDrivers, today);
    Set<UUID> onTrip = onTrip(activeDrivers);
    Set<UUID> busy = new HashSet<>(onLeave);
    busy.addAll(onTrip);
    long available = active.size() - busy.size();
    boolean money = hasPayrollView();
    return new PersonnelDashboardResponse(
        today,
        active.size(),
        cards.size() - active.size(),
        onLeave.size(),
        onTrip.size(),
        available,
        money ? openAdvance(cards) : null,
        money ? openDebt(cards) : null,
        money ? lastPayment(cards) : null);
  }

  @SuppressWarnings("unchecked")
  private List<Card> cards(BranchFilter filter) {
    List<Object[]> rows =
        entityManager
            .createQuery(
                "select p.id, p.driverId, p.status, p.fullName from Personnel p"
                    + " where (:allBranches = true or p.branchId in :branchIds)"
                    + " and (:company is null or p.companyId = :company)")
            .setParameter("allBranches", filter.allBranches())
            .setParameter("branchIds", filter.branchIds())
            .setParameter("company", filter.companyId())
            .getResultList();
    return rows.stream()
        .map(r -> new Card((UUID) r[0], (UUID) r[1], (PersonnelStatus) r[2], (String) r[3]))
        .toList();
  }

  @SuppressWarnings("unchecked")
  private Set<UUID> onLeave(Collection<UUID> drivers, LocalDate today) {
    if (drivers.isEmpty()) {
      return Set.of();
    }
    return new HashSet<UUID>(
        entityManager
            .createQuery(
                "select distinct r.driverId from DriverLeaveRequest r"
                    + " where r.driverId in :drivers and r.deleted = false"
                    + " and r.status = :status and r.startDate <= :today and r.endDate >= :today")
            .setParameter("drivers", drivers)
            .setParameter("status", LeaveStatus.APPROVED)
            .setParameter("today", today)
            .getResultList());
  }

  @SuppressWarnings("unchecked")
  private Set<UUID> onTrip(Collection<UUID> drivers) {
    if (drivers.isEmpty()) {
      return Set.of();
    }
    return new HashSet<UUID>(
        entityManager
            .createQuery(
                "select distinct l.driverId from ShipmentLeg l, Shipment s"
                    + " where s.id = l.shipmentId and s.status in :statuses"
                    + " and l.driverId in :drivers")
            .setParameter("statuses", ON_ROAD)
            .setParameter("drivers", drivers)
            .getResultList());
  }

  /** Ödenmiş avans eksi maaş/harcırah mahsubu, para birimi başına. */
  @SuppressWarnings("unchecked")
  private List<MoneyTotal> openAdvance(List<Card> cards) {
    List<UUID> drivers = cards.stream().map(Card::driverId).filter(d -> d != null).toList();
    if (drivers.isEmpty()) {
      return List.of();
    }
    List<Object[]> advances =
        entityManager
            .createQuery(
                "select r.id, r.currency, r.amount from DriverAdvanceRequest r"
                    + " where r.driverId in :drivers and r.deleted = false and r.status = :paid")
            .setParameter("drivers", drivers)
            .setParameter("paid", AdvanceStatus.PAID)
            .getResultList();
    Map<UUID, BigDecimal> used =
        advanceOffsets.used(advances.stream().map(r -> (UUID) r[0]).toList());
    Map<String, BigDecimal> totals = new TreeMap<>();
    for (Object[] r : advances) {
      BigDecimal rest =
          ((BigDecimal) r[2]).subtract(used.getOrDefault((UUID) r[0], BigDecimal.ZERO));
      if (rest.signum() > 0) {
        totals.merge((String) r[1], rest, BigDecimal::add);
      }
    }
    return toList(totals);
  }

  /** Kişi başına devreden kesinti − borç mahsubu (eksiye düşmez), para birimine toplanır. */
  @SuppressWarnings("unchecked")
  private List<MoneyTotal> openDebt(List<Card> cards) {
    List<UUID> people = cards.stream().map(Card::id).toList();
    if (people.isEmpty()) {
      return List.of();
    }
    List<Object[]> rows =
        entityManager
            .createQuery(
                "select p.personnelId, l.currency, l.kind, sum(l.amount)"
                    + " from SalaryPaymentLine l, SalaryPayment p"
                    + " where p.id = l.paymentId and p.personnelId in :people"
                    + " and p.status = :posted and l.kind in :kinds"
                    + " group by p.personnelId, l.currency, l.kind")
            .setParameter("people", people)
            .setParameter("posted", SalaryPaymentStatus.POSTED)
            .setParameter("kinds", List.of(LineKind.DEDUCTION_CARRY, LineKind.DEBT_OFFSET))
            .getResultList();
    Map<String, BigDecimal> perPerson = new HashMap<>();
    for (Object[] r : rows) {
      BigDecimal amount = (BigDecimal) r[3];
      perPerson.merge(
          r[0] + "|" + r[1],
          r[2] == LineKind.DEDUCTION_CARRY ? amount : amount.negate(),
          BigDecimal::add);
    }
    Map<String, BigDecimal> totals = new TreeMap<>();
    perPerson.forEach(
        (key, debt) -> {
          if (debt.signum() > 0) {
            totals.merge(key.substring(key.indexOf('|') + 1), debt, BigDecimal::add);
          }
        });
    return toList(totals);
  }

  @SuppressWarnings("unchecked")
  private LastPayment lastPayment(List<Card> cards) {
    List<UUID> people = cards.stream().map(Card::id).toList();
    if (people.isEmpty()) {
      return null;
    }
    List<Object[]> rows =
        entityManager
            .createQuery(
                "select p.personnelId, p.paymentDate, p.amount, p.currency from SalaryPayment p"
                    + " where p.personnelId in :people and p.status = :posted"
                    + " order by p.paymentDate desc, p.createdAt desc, p.id desc")
            .setParameter("people", people)
            .setParameter("posted", SalaryPaymentStatus.POSTED)
            .setMaxResults(1)
            .getResultList();
    if (rows.isEmpty()) {
      return null;
    }
    Object[] r = rows.get(0);
    String name =
        cards.stream()
            .filter(c -> c.id().equals(r[0]))
            .map(Card::fullName)
            .findFirst()
            .orElse(null);
    return new LastPayment(name, (LocalDate) r[1], (BigDecimal) r[2], (String) r[3]);
  }

  private static List<MoneyTotal> toList(Map<String, BigDecimal> totals) {
    return totals.entrySet().stream().map(e -> new MoneyTotal(e.getKey(), e.getValue())).toList();
  }

  /** Oturumsuz sistem işi her alanı görür; oturumda izin aranır. */
  private static boolean hasPayrollView() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    return auth == null
        || auth.getAuthorities().stream().anyMatch(a -> PAYROLL_VIEW.equals(a.getAuthority()));
  }
}
