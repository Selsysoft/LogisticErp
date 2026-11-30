package org.ece.blackrose.personnel.performance;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.MoneyRounding;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.service.DriverEarningsService;
import org.ece.blackrose.fleet.web.DriverEarningsDtos.DriverEarningsLine;
import org.ece.blackrose.fleet.web.DriverEarningsDtos.DriverEarningsResponse;
import org.ece.blackrose.organization.Branch;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.personnel.performance.PerformanceDtos.PerformanceReport;
import org.ece.blackrose.personnel.performance.PerformanceDtos.PerformanceRow;
import org.ece.blackrose.personnel.performance.PerformanceDtos.PerformanceTotals;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.service.ProfitBasis;
import org.ece.blackrose.shipment.service.ProfitBasis.LegShare;
import org.ece.blackrose.shipment.service.ProfitBasis.ShipmentProfit;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Maaş performansı raporu (P11-B3, R.41, 9.5): sürücü başına sefer, km, ciro, kâr ile maaş (resmi +
 * elden tahakkuk), prim ve harcırah yan yana; ücret/sefer, ücret/km, ücret/ciro. Gelir ve kâr
 * yalnız {@link ProfitBasis}'ten (etap payı km oranında), ücret kalemleri yalnız {@link
 * DriverEarningsService}'ten (personel carisi ekstresi) gelir; rapor kendi toplamını saklamaz.
 * Brüt-net hesaplayıcı yoktur (maaş dışarıda hesaplanır).
 */
@Service
public class PersonnelPerformanceService {

  private static final String PAYROLL_VIEW = "PAYROLL_VIEW";
  private static final int MAX_PERIOD_DAYS = 366 * 5;
  private static final int PER_KM_SCALE = 4;

  /** Sürücü birikimi. */
  private static final class Acc {
    private final Set<UUID> shipments = new HashSet<>();
    private BigDecimal km = BigDecimal.ZERO;
    private BigDecimal revenue = BigDecimal.ZERO;
    private BigDecimal cost = BigDecimal.ZERO;
    private boolean revenueIncomplete;
  }

  @PersistenceContext private EntityManager entityManager;
  private final BranchScopeService scope;
  private final ProfitBasis profitBasis;
  private final ShipmentRepository shipments;
  private final DriverRepository drivers;
  private final BranchRepository branches;
  private final DriverEarningsService earnings;
  private final ExchangeRateService rates;
  private final TenantClock clock;

  @SuppressWarnings("java:S107")
  public PersonnelPerformanceService(
      BranchScopeService scope,
      ProfitBasis profitBasis,
      ShipmentRepository shipments,
      DriverRepository drivers,
      BranchRepository branches,
      DriverEarningsService earnings,
      ExchangeRateService rates,
      TenantClock clock) {
    this.scope = scope;
    this.profitBasis = profitBasis;
    this.shipments = shipments;
    this.drivers = drivers;
    this.branches = branches;
    this.earnings = earnings;
    this.rates = rates;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public PerformanceReport report(
      LocalDate from, LocalDate to, UUID companyId, List<UUID> branchIds, String search) {
    LocalDate end = to != null ? to : clock.today();
    LocalDate start = from != null ? from : end.withDayOfMonth(1);
    if (end.isBefore(start)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_INVALID", "Bitiş tarihi başlangıçtan önce olamaz.");
    }
    if (start.plusDays(MAX_PERIOD_DAYS).isBefore(end)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_TOO_LONG", "Rapor dönemi en çok 5 yıl olabilir.");
    }
    BranchFilter filter = scope.filter(companyId, branchIds);
    List<ShipmentLeg> legs = legs(start, end, filter);
    Map<UUID, ShipmentProfit> profit = profit(legs);
    Map<UUID, Acc> byDriver = accumulate(legs, profit);
    Map<UUID, UUID> cardOfDriver = cardsOfDrivers(filter);

    Set<UUID> candidates = new HashSet<>(byDriver.keySet());
    candidates.addAll(cardOfDriver.keySet());
    Map<UUID, Driver> known =
        drivers.findAllById(candidates).stream()
            .collect(Collectors.toMap(Driver::getId, d -> d, (a, b) -> a));
    Map<UUID, UUID> companyOfBranch = new HashMap<>();
    String needle =
        search == null || search.isBlank() ? null : search.trim().toLowerCase(Locale.ROOT);

    boolean money = FinancialMask.visible();
    boolean pay = hasPayrollView();
    List<Driver> inScope = new ArrayList<>();
    for (Driver driver : known.values()) {
      if (inFilter(driver, filter, companyOfBranch)
          && (needle == null || driver.getFullName().toLowerCase(Locale.ROOT).contains(needle))) {
        inScope.add(driver);
      }
    }
    // Ücret kalemleri sürücü sayısından bağımsız tek toplu çağrıyla (N+1 yok).
    Map<UUID, DriverEarningsResponse> pays =
        pay
            ? earnings.forOffice(inScope.stream().map(Driver::getId).toList(), start, end)
            : Map.of();
    // Yuvarlama ve kur sürücü başına değil bir kez okunur (sorgu sayısı sabit kalır).
    Fx fx = new Fx(pay ? rates.currentRounding() : null, new HashMap<>());
    List<PerformanceRow> rows = new ArrayList<>();
    for (Driver driver : inScope) {
      PerformanceRow row =
          row(
              driver,
              cardOfDriver.get(driver.getId()),
              byDriver.get(driver.getId()),
              money,
              pay ? pays.get(driver.getId()) : null,
              fx,
              end);
      if (row != null) {
        rows.add(row);
      }
    }
    rows.sort(
        Comparator.comparing(PerformanceRow::fullName, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(PerformanceRow::driverId));
    return new PerformanceReport(start, end, rows, totals(rows, money, pay));
  }

  private PerformanceRow row(
      Driver driver,
      UUID personnelId,
      Acc acc,
      boolean money,
      DriverEarningsResponse earned,
      Fx fx,
      LocalDate end) {
    boolean pay = earned != null;
    Acc a = acc == null ? new Acc() : acc;
    BigDecimal salary = BigDecimal.ZERO;
    BigDecimal bonus = BigDecimal.ZERO;
    BigDecimal perDiem = BigDecimal.ZERO;
    boolean payIncomplete = false;
    if (pay) {
      for (DriverEarningsLine line : earned.lines()) {
        BigDecimal rate = fx.rate(line.currency(), end);
        if (rate == null) {
          payIncomplete = true;
          continue;
        }
        salary = salary.add(fx.tl(nz(line.officialSalary()).add(nz(line.cashSalary())), rate));
        bonus = bonus.add(fx.tl(nz(line.bonus()), rate));
        perDiem = perDiem.add(fx.tl(nz(line.perDiem()), rate));
      }
    }
    boolean noPay = salary.signum() == 0 && bonus.signum() == 0 && perDiem.signum() == 0;
    if (a.shipments.isEmpty() && noPay) {
      return null;
    }
    BigDecimal revenue = money ? a.revenue : null;
    BigDecimal margin = money ? a.revenue.subtract(a.cost) : null;
    BigDecimal totalPay = pay ? PerformanceMath.sum(salary, bonus, perDiem) : null;
    long trips = a.shipments.size();
    return new PerformanceRow(
        driver.getId(),
        personnelId,
        driver.getFullName(),
        trips,
        a.km,
        revenue,
        margin,
        pay ? salary : null,
        pay ? bonus : null,
        pay ? perDiem : null,
        totalPay,
        PerformanceMath.per(totalPay, BigDecimal.valueOf(trips), 2),
        PerformanceMath.per(totalPay, a.km, PER_KM_SCALE),
        PerformanceMath.percent(totalPay, revenue),
        money && a.revenueIncomplete,
        pay && payIncomplete);
  }

  private PerformanceTotals totals(List<PerformanceRow> rows, boolean money, boolean pay) {
    long trips = 0;
    BigDecimal km = BigDecimal.ZERO;
    BigDecimal revenue = BigDecimal.ZERO;
    BigDecimal margin = BigDecimal.ZERO;
    BigDecimal salary = BigDecimal.ZERO;
    BigDecimal bonus = BigDecimal.ZERO;
    BigDecimal perDiem = BigDecimal.ZERO;
    for (PerformanceRow r : rows) {
      trips += r.trips();
      km = km.add(r.km());
      revenue = revenue.add(money ? r.revenueTl() : BigDecimal.ZERO);
      margin = margin.add(money ? r.marginTl() : BigDecimal.ZERO);
      salary = salary.add(pay ? r.salaryTl() : BigDecimal.ZERO);
      bonus = bonus.add(pay ? r.bonusTl() : BigDecimal.ZERO);
      perDiem = perDiem.add(pay ? r.perDiemTl() : BigDecimal.ZERO);
    }
    BigDecimal totalPay = pay ? salary.add(bonus).add(perDiem) : null;
    BigDecimal totalRevenue = money ? revenue : null;
    return new PerformanceTotals(
        trips,
        km,
        totalRevenue,
        money ? margin : null,
        pay ? salary : null,
        pay ? bonus : null,
        pay ? perDiem : null,
        totalPay,
        PerformanceMath.percent(totalPay, totalRevenue));
  }

  // ---------------------------------------------------------------- veri

  /**
   * Dönemde (planlanan alış günü) sürücüsü atanmış, teklif/iptal dışı seferlerin etapları; yalnız
   * kapsamdaki (iş yeri/şirket süzgecine uyan) sürücülerinki — kârlılık tabanı da yalnız bunlar
   * için hesaplanır ({@link #inFilter} ile aynı kural, sorguda).
   */
  @SuppressWarnings("unchecked")
  private List<ShipmentLeg> legs(LocalDate start, LocalDate end, BranchFilter filter) {
    return entityManager
        .createQuery(
            "select l from ShipmentLeg l, Shipment s where s.id = l.shipmentId"
                + " and l.driverId is not null and s.deleted = false"
                + " and s.status not in (:excluded)"
                + " and s.plannedPickup >= :start and s.plannedPickup < :end"
                + " and l.driverId in (select d.id from Driver d where"
                + " (:allBranches = true or d.branchId in :branchIds)"
                + " and (:company is null or exists (select b.id from Branch b"
                + " where b.id = d.branchId and b.companyId = :company)))")
        .setParameter("allBranches", filter.allBranches())
        .setParameter("branchIds", filter.branchIds())
        .setParameter("company", filter.companyId())
        .setParameter("excluded", List.of(ShipmentStatus.QUOTED, ShipmentStatus.CANCELLED))
        .setParameter("start", clock.startOf(start))
        .setParameter("end", clock.startOf(end.plusDays(1)))
        .getResultList();
  }

  private Map<UUID, ShipmentProfit> profit(List<ShipmentLeg> legs) {
    Set<UUID> ids = legs.stream().map(ShipmentLeg::getShipmentId).collect(Collectors.toSet());
    List<Shipment> list = shipments.findAllById(ids);
    Map<UUID, ShipmentProfit> result = new HashMap<>();
    for (ShipmentProfit p : profitBasis.of(list)) {
      result.put(p.shipmentId(), p);
    }
    return result;
  }

  private Map<UUID, Acc> accumulate(List<ShipmentLeg> legs, Map<UUID, ShipmentProfit> profit) {
    Map<UUID, Map<UUID, LegShare>> shares = new HashMap<>();
    profit.forEach(
        (id, p) -> {
          Map<UUID, LegShare> byLeg = new LinkedHashMap<>();
          for (LegShare share : p.legs()) {
            if (share.legId() != null) {
              byLeg.put(share.legId(), share);
            }
          }
          shares.put(id, byLeg);
        });
    Map<UUID, Acc> result = new HashMap<>();
    for (ShipmentLeg leg : legs) {
      Acc acc = result.computeIfAbsent(leg.getDriverId(), k -> new Acc());
      acc.shipments.add(leg.getShipmentId());
      acc.km = acc.km.add(km(leg));
      LegShare share = shares.getOrDefault(leg.getShipmentId(), Map.of()).get(leg.getId());
      if (share != null) {
        acc.revenue = acc.revenue.add(share.billedRevenueTl()).add(nz(share.estimatedRevenueTl()));
        acc.cost = acc.cost.add(share.costTl());
        acc.revenueIncomplete |= share.estimatedRevenueTl() == null;
      }
    }
    return result;
  }

  /** Kapsamdaki sürücü personel kartları: sürücü kimliği → kart kimliği. */
  @SuppressWarnings("unchecked")
  private Map<UUID, UUID> cardsOfDrivers(BranchFilter filter) {
    List<Object[]> rows =
        entityManager
            .createQuery(
                "select p.driverId, p.id from Personnel p where p.driverId is not null"
                    + " and (:allBranches = true or p.branchId in :branchIds)"
                    + " and (:company is null or p.companyId = :company)")
            .setParameter("allBranches", filter.allBranches())
            .setParameter("branchIds", filter.branchIds())
            .setParameter("company", filter.companyId())
            .getResultList();
    Map<UUID, UUID> result = new HashMap<>();
    for (Object[] r : rows) {
      result.put((UUID) r[0], (UUID) r[1]);
    }
    return result;
  }

  private boolean inFilter(Driver driver, BranchFilter filter, Map<UUID, UUID> companyOfBranch) {
    UUID branch = driver.getBranchId();
    if (!filter.allBranches() && !filter.branchIds().contains(branch)) {
      return false;
    }
    if (filter.companyId() == null) {
      return true;
    }
    UUID company =
        companyOfBranch.computeIfAbsent(
            branch, id -> branches.findById(id).map(Branch::getCompanyId).orElse(null));
    return filter.companyId().equals(company);
  }

  /** Etabın km'si (ProfitBasis ile aynı tanım): gerçek km, yoksa sayaç farkı; yoksa 0. */
  static BigDecimal km(ShipmentLeg leg) {
    if (leg.getActualKm() != null && leg.getActualKm().signum() > 0) {
      return leg.getActualKm();
    }
    if (leg.getStartOdometer() != null && leg.getEndOdometer() != null) {
      BigDecimal diff = leg.getEndOdometer().subtract(leg.getStartOdometer());
      return diff.signum() > 0 ? diff : BigDecimal.ZERO;
    }
    return BigDecimal.ZERO;
  }

  /** Rapor boyunca tek yuvarlama ve para birimi başına tek kur araması. */
  private final class Fx {
    private final MoneyRounding rounding;
    private final Map<String, BigDecimal> cache;

    Fx(MoneyRounding rounding, Map<String, BigDecimal> cache) {
      this.rounding = rounding;
      this.cache = cache;
    }

    BigDecimal rate(String currency, LocalDate day) {
      return cache.computeIfAbsent(currency, c -> rates.findRate(c, day).orElse(null));
    }

    BigDecimal tl(BigDecimal amount, BigDecimal rate) {
      return rounding.apply(amount.multiply(rate));
    }
  }

  private static BigDecimal nz(BigDecimal value) {
    return value == null ? BigDecimal.ZERO : value;
  }

  /** Oturumsuz sistem işi her alanı görür; oturumda izin aranır. */
  private static boolean hasPayrollView() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    return auth == null
        || auth.getAuthorities().stream().anyMatch(a -> PAYROLL_VIEW.equals(a.getAuthority()));
  }
}
