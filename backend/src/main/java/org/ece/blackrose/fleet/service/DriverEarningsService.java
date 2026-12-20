package org.ece.blackrose.fleet.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceStatus;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.web.DriverEarningsDtos.DriverEarningsLine;
import org.ece.blackrose.fleet.web.DriverEarningsDtos.DriverEarningsResponse;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.personnel.domain.Personnel;
import org.ece.blackrose.personnel.payroll.PayrollTypes.LineKind;
import org.ece.blackrose.personnel.payroll.PayrollTypes.SalaryPaymentStatus;
import org.ece.blackrose.personnel.repository.PersonnelRepository;
import org.ece.blackrose.personnel.service.AdvanceOffsets;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sürücü özet kartları (P8-B4, 9.25, 9.27): personel carisinin dönem toplamları. Kaynak cari
 * ekstresinin kendisidir ({@code account_transaction}); ters kayıt, orijinalin kaynak türüne
 * sayılır, böylece kart toplamı ekstreyle aynı kalır. Maaş (resmi/elden), ödeme, izin kesintisi ve
 * devreden borç alanları ofis ucunda {@code PAYROLL_VIEW} ister (kesinti ve gün sayısından maaş
 * türetilebilir); eski sürücü ödemesindeki maaş türleri maaş kovalarına sayılır. Sürücü kendi
 * verisini (kimlik parametresi yok) tam görür.
 */
@Service
public class DriverEarningsService {

  private static final int DEFAULT_MONTHS = 3;

  /** Maaş alanı kapısı. */
  private static final String PAYROLL_VIEW = "PAYROLL_VIEW";

  /** Diğer personel finansı alanları: maaş izni ya da personel cari izinleri. */
  private static final Set<String> PERSONNEL_FINANCE_READERS =
      Set.of(
          PAYROLL_VIEW,
          "FINANCE_EMPLOYEE_VIEW",
          "FLEET_EDIT",
          "FINANCE_APPROVE",
          "FINANCE_PAYMENT_CREATE");

  /** Defter sorgusunda TL karşılığının taşındığı iç anahtar (kova adı değildir). */
  private static final String TL_KEY = "#TL";

  private static final String LEDGER_SQL =
      """
      select x.account_id as account_id, x.currency as currency,
             case when x.cat = 'SALARY_ACCRUAL' and a.part = 'OFFICIAL' then 'OFFICIAL'
                  when x.cat = 'SALARY_ACCRUAL' then 'CASH'
                  when x.cat = 'TRIP_FEE' then 'TRIP_FEE'
                  when x.cat = 'DRIVER_EXPENSE' then 'EXPENSE'
                  when x.cat in ('COST_SHARE', 'DRIVER_DEDUCTION', 'ASSET_LOSS') then 'CHARGE'
                  when x.cat = 'PER_DIEM' then 'PER_DIEM'
                  when x.cat = 'SALARY_BONUS' then 'BONUS'
                  when x.cat in ('SALARY_DEDUCTION', 'SALARY_DEDUCTION_CARRY') then 'DEDUCTION'
                  when x.cat = 'SETTLEMENT' and ar.id is not null then 'ADVANCE'
                  when x.cat = 'DRIVER_CASH_COLLECTION_DRIVER' then 'ADVANCE'
                  when x.cat = 'SETTLEMENT' then 'PAID'
                  when x.cat in ('PAYMENT_FX_OUT', 'PAYMENT_FX_IN') then 'PAID'
                  when x.cat = 'DRIVER_PAYMENT' and dp.kind = 'SALARY_OFFICIAL' then 'OFFICIAL'
                  when x.cat = 'DRIVER_PAYMENT' and dp.kind = 'SALARY_CASH' then 'CASH'
                  when x.cat = 'DRIVER_PAYMENT' and dp.kind = 'PER_DIEM' then 'PER_DIEM'
                  when x.cat = 'DRIVER_PAYMENT' and dp.kind = 'BONUS' then 'BONUS'
                  else 'OTHER' end as bucket,
             sum(x.net) as net,
             sum(x.tl_net) as tl_net
      from (select t.account_id as account_id, t.currency as currency,
                   coalesce(o.source_type, t.source_type) as cat,
                   coalesce(o.source_id, t.source_id) as sid,
                   case when t.direction = 'CREDIT' then t.amount else -t.amount end as net,
                   case when t.direction = 'CREDIT' then t.tl_amount else -t.tl_amount end
                     as tl_net
            from account_transaction t
            left join account_transaction o
              on t.source_type = 'REVERSAL' and o.id = t.source_id
            where t.account_id in (:accounts) and t.deleted = false
              and t.transaction_date between :from and :to) x
      left join salary_accrual a on x.cat = 'SALARY_ACCRUAL' and a.id = x.sid
      left join driver_advance_request ar on x.cat = 'SETTLEMENT' and ar.settlement_id = x.sid
      left join driver_payment dp on x.cat = 'DRIVER_PAYMENT' and dp.id = x.sid
      group by x.account_id, x.currency, bucket
      """;

  /** Para birimi başına kovalar (NET: alacak pozitif) ve açık kalemler. */
  private static final class Buckets {
    final Map<String, BigDecimal> net = new HashMap<>();
    BigDecimal openAdvance = BigDecimal.ZERO;
    BigDecimal openDebt = BigDecimal.ZERO;

    /** Dönem değişiminin TL karşılığı (işlem günü kurlarıyla, satırların {@code tl_amount}). */
    BigDecimal tlNet = BigDecimal.ZERO;

    BigDecimal get(String bucket) {
      return net.getOrDefault(bucket, BigDecimal.ZERO);
    }

    boolean empty() {
      return net.isEmpty() && openAdvance.signum() == 0 && openDebt.signum() == 0;
    }
  }

  @PersistenceContext private EntityManager entityManager;
  private final DriverRepository drivers;
  private final PersonnelRepository personnel;
  private final BranchScopeService scope;
  private final CurrentDriver currentDriver;
  private final TenantClock clock;
  private final AdvanceOffsets advanceOffsets;

  public DriverEarningsService(
      DriverRepository drivers,
      PersonnelRepository personnel,
      BranchScopeService scope,
      CurrentDriver currentDriver,
      TenantClock clock,
      AdvanceOffsets advanceOffsets) {
    this.advanceOffsets = advanceOffsets;
    this.drivers = drivers;
    this.personnel = personnel;
    this.scope = scope;
    this.currentDriver = currentDriver;
    this.clock = clock;
  }

  /** Ofis ucu: kapsam dışı ya da bilinmeyen sürücü 404; maaş alanları izne bağlı. */
  @Transactional(readOnly = true)
  public DriverEarningsResponse forOffice(UUID driverId, LocalDate from, LocalDate to) {
    return forOffice(List.of(driverId), from, to).get(driverId);
  }

  /**
   * Toplu ofis ucu (maaş performansı raporu): sürücü kümesi için {@link #forOffice(UUID, LocalDate,
   * LocalDate)} ile aynı kural ve aynı ekstre kaynağı; cari ekstresi, açık avans ve açık borç
   * sorguları sürücü sayısından bağımsız tek sorgudur. Bilinmeyen ya da kapsam dışı sürücü 404.
   */
  @Transactional(readOnly = true)
  public Map<UUID, DriverEarningsResponse> forOffice(
      Collection<UUID> driverIds, LocalDate from, LocalDate to) {
    Set<UUID> ids = new LinkedHashSet<>(driverIds);
    if (ids.isEmpty()) {
      return Map.of();
    }
    Map<UUID, Driver> known = new HashMap<>();
    drivers.findAllById(ids).forEach(d -> known.put(d.getId(), d));
    List<Driver> ordered = new ArrayList<>();
    for (UUID id : ids) {
      Driver driver = known.get(id);
      if (driver == null) {
        throw new BusinessException(HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı.");
      }
      scope.requireVisible(driver.getBranchId());
      ordered.add(driver);
    }
    return buildAll(
        ordered, from, to, hasAny(Set.of(PAYROLL_VIEW)), hasAny(PERSONNEL_FINANCE_READERS));
  }

  /** Sürücü ucu: yalnız oturumdaki sürücünün kendisi; hiçbir alan gizlenmez. */
  @Transactional(readOnly = true)
  public DriverEarningsResponse forSelf(LocalDate from, LocalDate to) {
    Driver driver = currentDriver.require();
    return buildAll(List.of(driver), from, to, true, true).get(driver.getId());
  }

  private Map<UUID, DriverEarningsResponse> buildAll(
      List<Driver> list, LocalDate from, LocalDate to, boolean payroll, boolean finance) {
    LocalDate end = to != null ? to : clock.today();
    LocalDate start = from != null ? from : end.minusMonths(DEFAULT_MONTHS);
    if (end.isBefore(start)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_INVALID", "Bitiş tarihi başlangıçtan önce olamaz.");
    }
    List<UUID> driverIds = list.stream().map(Driver::getId).toList();
    Map<UUID, Personnel> cards = cardsOf(driverIds);
    Map<UUID, UUID> accountOf = new HashMap<>();
    for (Driver driver : list) {
      Personnel card = cards.get(driver.getId());
      UUID account = card != null ? card.getAccountId() : driver.getAccountId();
      if (account != null) {
        accountOf.put(driver.getId(), account);
      }
    }
    Map<UUID, Map<String, Map<String, BigDecimal>>> ledger =
        ledger(new LinkedHashSet<>(accountOf.values()), start, end);
    Map<UUID, Map<String, BigDecimal>> advances = openAdvances(driverIds);
    Map<UUID, Map<String, BigDecimal>> debts =
        openDebts(cards.values().stream().map(Personnel::getId).toList());

    Map<UUID, DriverEarningsResponse> result = new LinkedHashMap<>();
    for (Driver driver : list) {
      Map<String, Buckets> byCurrency = new TreeMap<>();
      UUID account = accountOf.get(driver.getId());
      if (account != null) {
        ledger
            .getOrDefault(account, Map.of())
            .forEach(
                (currency, net) -> {
                  Buckets buckets = byCurrency.computeIfAbsent(currency, k -> new Buckets());
                  net.forEach(
                      (bucket, value) -> {
                        if (TL_KEY.equals(bucket)) {
                          buckets.tlNet = value;
                        } else {
                          buckets.net.put(bucket, value);
                        }
                      });
                });
      }
      advances
          .getOrDefault(driver.getId(), Map.of())
          .forEach(
              (currency, rest) ->
                  byCurrency.computeIfAbsent(currency, k -> new Buckets()).openAdvance = rest);
      Personnel card = cards.get(driver.getId());
      if (card != null) {
        debts
            .getOrDefault(card.getId(), Map.of())
            .forEach(
                (currency, debt) ->
                    byCurrency.computeIfAbsent(currency, k -> new Buckets()).openDebt = debt);
      }
      List<DriverEarningsLine> lines = new ArrayList<>();
      byCurrency.forEach(
          (currency, buckets) -> {
            if (!buckets.empty()) {
              lines.add(line(currency, buckets, payroll, finance));
            }
          });
      result.put(
          driver.getId(),
          new DriverEarningsResponse(driver.getId(), driver.getFullName(), start, end, lines));
    }
    return result;
  }

  private static DriverEarningsLine line(
      String currency, Buckets b, boolean payroll, boolean finance) {
    BigDecimal remaining = b.net.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    // DA-20b P4: aylık hak ediş = resmi + elden + sefer ücreti + harcırah + prim + şirket adına
    // masraf − izin kesintisi − şahsi kesinti; kalan = hak ediş − ödemeler (avans dahil).
    BigDecimal earned =
        b.get("OFFICIAL")
            .add(b.get("CASH"))
            .add(b.get("TRIP_FEE"))
            .add(b.get("PER_DIEM"))
            .add(b.get("BONUS"))
            .add(b.get("EXPENSE"))
            .add(b.get("DEDUCTION"))
            .add(b.get("CHARGE"));
    return new DriverEarningsLine(
        currency,
        payroll ? b.get("OFFICIAL") : null,
        payroll ? b.get("CASH") : null,
        finance ? b.get("PER_DIEM") : null,
        finance ? b.get("BONUS") : null,
        payroll ? b.get("DEDUCTION").negate() : null,
        payroll ? b.get("PAID").negate() : null,
        finance ? b.get("ADVANCE").negate() : null,
        finance ? b.get("OTHER") : null,
        payroll ? remaining : null,
        payroll ? b.tlNet : null,
        finance ? b.openAdvance : null,
        payroll ? b.openDebt : null,
        payroll ? b.get("TRIP_FEE") : null,
        finance ? b.get("EXPENSE") : null,
        finance ? b.get("CHARGE").negate() : null,
        payroll ? earned : null);
  }

  /** Sürücü kimliği → personel kartı (tek sorgu). */
  private Map<UUID, Personnel> cardsOf(Collection<UUID> driverIds) {
    Map<UUID, Personnel> result = new HashMap<>();
    if (driverIds.isEmpty()) {
      return result;
    }
    entityManager
        .createQuery("select p from Personnel p where p.driverId in :ids", Personnel.class)
        .setParameter("ids", driverIds)
        .getResultList()
        .forEach(p -> result.putIfAbsent(p.getDriverId(), p));
    return result;
  }

  /** Cari kimliği → para birimi → kova → net (tek sorgu). */
  @SuppressWarnings("unchecked")
  private Map<UUID, Map<String, Map<String, BigDecimal>>> ledger(
      Collection<UUID> accounts, LocalDate from, LocalDate to) {
    Map<UUID, Map<String, Map<String, BigDecimal>>> out = new HashMap<>();
    if (accounts.isEmpty()) {
      return out;
    }
    List<Object[]> rows =
        entityManager
            .createNativeQuery(LEDGER_SQL)
            .setParameter("accounts", accounts)
            .setParameter("from", from)
            .setParameter("to", to)
            .getResultList();
    for (Object[] row : rows) {
      Map<String, BigDecimal> byBucket =
          out.computeIfAbsent((UUID) row[0], k -> new HashMap<>())
              .computeIfAbsent((String) row[1], k -> new HashMap<>());
      byBucket.put((String) row[2], (BigDecimal) row[3]);
      byBucket.merge(
          TL_KEY, row[4] == null ? BigDecimal.ZERO : (BigDecimal) row[4], BigDecimal::add);
    }
    return out;
  }

  /**
   * Mahsup edilmemiş avans (tüm zamanlar): ödenmiş avans eksi maaş ve harcırah mahsubu ({@link
   * AdvanceOffsets}); sürücü → para birimi → kalan.
   */
  @SuppressWarnings("unchecked")
  private Map<UUID, Map<String, BigDecimal>> openAdvances(Collection<UUID> driverIds) {
    Map<UUID, Map<String, BigDecimal>> out = new HashMap<>();
    if (driverIds.isEmpty()) {
      return out;
    }
    List<Object[]> advances =
        entityManager
            .createQuery(
                "select r.id, r.currency, r.amount, r.driverId from DriverAdvanceRequest r"
                    + " where r.driverId in :drivers and r.deleted = false and r.status = :paid")
            .setParameter("drivers", driverIds)
            .setParameter("paid", AdvanceStatus.PAID)
            .getResultList();
    if (advances.isEmpty()) {
      return out;
    }
    Map<UUID, BigDecimal> used =
        advanceOffsets.used(advances.stream().map(r -> (UUID) r[0]).toList());
    for (Object[] r : advances) {
      BigDecimal rest =
          ((BigDecimal) r[2]).subtract(used.getOrDefault((UUID) r[0], BigDecimal.ZERO));
      if (rest.signum() > 0) {
        out.computeIfAbsent((UUID) r[3], k -> new HashMap<>())
            .merge((String) r[1], rest, BigDecimal::add);
      }
    }
    return out;
  }

  /**
   * Devreden açık borç (tüm zamanlar): devreden kesinti eksi borç mahsubu, eksiye düşmez; personel
   * → para birimi → borç.
   */
  @SuppressWarnings("unchecked")
  private Map<UUID, Map<String, BigDecimal>> openDebts(Collection<UUID> personnelIds) {
    Map<UUID, Map<String, BigDecimal>> out = new HashMap<>();
    if (personnelIds.isEmpty()) {
      return out;
    }
    List<Object[]> rows =
        entityManager
            .createQuery(
                "select p.personnelId, l.currency, l.kind, sum(l.amount)"
                    + " from SalaryPaymentLine l, SalaryPayment p"
                    + " where p.id = l.paymentId and p.personnelId in :persons"
                    + " and p.status = :posted and l.kind in :kinds"
                    + " group by p.personnelId, l.currency, l.kind")
            .setParameter("persons", personnelIds)
            .setParameter("posted", SalaryPaymentStatus.POSTED)
            .setParameter("kinds", List.of(LineKind.DEDUCTION_CARRY, LineKind.DEBT_OFFSET))
            .getResultList();
    Map<UUID, Map<String, BigDecimal>> signed = new HashMap<>();
    for (Object[] r : rows) {
      BigDecimal amount = (BigDecimal) r[3];
      signed
          .computeIfAbsent((UUID) r[0], k -> new HashMap<>())
          .merge(
              (String) r[1],
              r[2] == LineKind.DEDUCTION_CARRY ? amount : amount.negate(),
              BigDecimal::add);
    }
    signed.forEach(
        (person, byCurrency) ->
            byCurrency.forEach(
                (currency, debt) -> {
                  if (debt.signum() > 0) {
                    out.computeIfAbsent(person, k -> new HashMap<>()).put(currency, debt);
                  }
                }));
    return out;
  }

  /** Oturumsuz sistem işi her alanı görür; oturumda izin aranır. */
  private static boolean hasAny(Set<String> authorities) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    return auth == null
        || auth.getAuthorities().stream().anyMatch(a -> authorities.contains(a.getAuthority()));
  }
}
