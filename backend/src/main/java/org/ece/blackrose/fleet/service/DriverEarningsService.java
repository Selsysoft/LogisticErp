package org.ece.blackrose.fleet.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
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

  private static final String LEDGER_SQL =
      """
      select x.currency as currency,
             case when x.cat = 'SALARY_ACCRUAL' and a.part = 'OFFICIAL' then 'OFFICIAL'
                  when x.cat = 'SALARY_ACCRUAL' then 'CASH'
                  when x.cat = 'PER_DIEM' then 'PER_DIEM'
                  when x.cat = 'SALARY_BONUS' then 'BONUS'
                  when x.cat in ('SALARY_DEDUCTION', 'SALARY_DEDUCTION_CARRY') then 'DEDUCTION'
                  when x.cat = 'SETTLEMENT' and ar.id is not null then 'ADVANCE'
                  when x.cat = 'SETTLEMENT' then 'PAID'
                  when x.cat in ('PAYMENT_FX_OUT', 'PAYMENT_FX_IN') then 'PAID'
                  when x.cat = 'DRIVER_PAYMENT' and dp.kind = 'SALARY_OFFICIAL' then 'OFFICIAL'
                  when x.cat = 'DRIVER_PAYMENT' and dp.kind = 'SALARY_CASH' then 'CASH'
                  when x.cat = 'DRIVER_PAYMENT' and dp.kind = 'PER_DIEM' then 'PER_DIEM'
                  when x.cat = 'DRIVER_PAYMENT' and dp.kind = 'BONUS' then 'BONUS'
                  else 'OTHER' end as bucket,
             sum(x.net) as net
      from (select t.currency as currency,
                   coalesce(o.source_type, t.source_type) as cat,
                   coalesce(o.source_id, t.source_id) as sid,
                   case when t.direction = 'CREDIT' then t.amount else -t.amount end as net
            from account_transaction t
            left join account_transaction o
              on t.source_type = 'REVERSAL' and o.id = t.source_id
            where t.account_id = :account and t.deleted = false
              and t.transaction_date between :from and :to) x
      left join salary_accrual a on x.cat = 'SALARY_ACCRUAL' and a.id = x.sid
      left join driver_advance_request ar on x.cat = 'SETTLEMENT' and ar.settlement_id = x.sid
      left join driver_payment dp on x.cat = 'DRIVER_PAYMENT' and dp.id = x.sid
      group by x.currency, bucket
      """;

  /** Para birimi başına kovalar (NET: alacak pozitif) ve açık kalemler. */
  private static final class Buckets {
    final Map<String, BigDecimal> net = new HashMap<>();
    BigDecimal openAdvance = BigDecimal.ZERO;
    BigDecimal openDebt = BigDecimal.ZERO;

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
    Driver driver =
        drivers
            .findById(driverId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı."));
    scope.requireVisible(driver.getBranchId());
    return build(driver, from, to, hasAny(Set.of(PAYROLL_VIEW)), hasAny(PERSONNEL_FINANCE_READERS));
  }

  /** Sürücü ucu: yalnız oturumdaki sürücünün kendisi; hiçbir alan gizlenmez. */
  @Transactional(readOnly = true)
  public DriverEarningsResponse forSelf(LocalDate from, LocalDate to) {
    return build(currentDriver.require(), from, to, true, true);
  }

  private DriverEarningsResponse build(
      Driver driver, LocalDate from, LocalDate to, boolean payroll, boolean finance) {
    LocalDate end = to != null ? to : clock.today();
    LocalDate start = from != null ? from : end.minusMonths(DEFAULT_MONTHS);
    if (end.isBefore(start)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_INVALID", "Bitiş tarihi başlangıçtan önce olamaz.");
    }
    Personnel card = personnel.findByDriverId(driver.getId()).orElse(null);
    UUID account = card != null ? card.getAccountId() : driver.getAccountId();
    Map<String, Buckets> byCurrency = new TreeMap<>();
    if (account != null) {
      ledger(account, start, end, byCurrency);
    }
    openAdvances(driver.getId(), byCurrency);
    if (card != null) {
      openDebts(card.getId(), byCurrency);
    }
    List<DriverEarningsLine> lines = new ArrayList<>();
    byCurrency.forEach(
        (currency, buckets) -> {
          if (!buckets.empty()) {
            lines.add(line(currency, buckets, payroll, finance));
          }
        });
    return new DriverEarningsResponse(driver.getId(), driver.getFullName(), start, end, lines);
  }

  private static DriverEarningsLine line(
      String currency, Buckets b, boolean payroll, boolean finance) {
    BigDecimal remaining = b.net.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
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
        finance ? b.openAdvance : null,
        payroll ? b.openDebt : null);
  }

  @SuppressWarnings("unchecked")
  private void ledger(UUID account, LocalDate from, LocalDate to, Map<String, Buckets> out) {
    List<Object[]> rows =
        entityManager
            .createNativeQuery(LEDGER_SQL)
            .setParameter("account", account)
            .setParameter("from", from)
            .setParameter("to", to)
            .getResultList();
    for (Object[] row : rows) {
      out.computeIfAbsent((String) row[0], k -> new Buckets())
          .net
          .put((String) row[1], (BigDecimal) row[2]);
    }
  }

  /**
   * Mahsup edilmemiş avans (tüm zamanlar): ödenmiş avans eksi maaş ve harcırah mahsubu ({@link
   * AdvanceOffsets}).
   */
  @SuppressWarnings("unchecked")
  private void openAdvances(UUID driverId, Map<String, Buckets> out) {
    List<Object[]> advances =
        entityManager
            .createQuery(
                "select r.id, r.currency, r.amount from DriverAdvanceRequest r"
                    + " where r.driverId = :driver and r.deleted = false and r.status = :paid")
            .setParameter("driver", driverId)
            .setParameter("paid", AdvanceStatus.PAID)
            .getResultList();
    if (advances.isEmpty()) {
      return;
    }
    Map<UUID, BigDecimal> used =
        advanceOffsets.used(advances.stream().map(r -> (UUID) r[0]).toList());
    for (Object[] r : advances) {
      BigDecimal rest =
          ((BigDecimal) r[2]).subtract(used.getOrDefault((UUID) r[0], BigDecimal.ZERO));
      if (rest.signum() > 0) {
        Buckets b = out.computeIfAbsent((String) r[1], k -> new Buckets());
        b.openAdvance = b.openAdvance.add(rest);
      }
    }
  }

  /** Devreden açık borç (tüm zamanlar): devreden kesinti eksi borç mahsubu, eksiye düşmez. */
  @SuppressWarnings("unchecked")
  private void openDebts(UUID personnelId, Map<String, Buckets> out) {
    List<Object[]> rows =
        entityManager
            .createQuery(
                "select l.currency, l.kind, sum(l.amount)"
                    + " from SalaryPaymentLine l, SalaryPayment p"
                    + " where p.id = l.paymentId and p.personnelId = :person"
                    + " and p.status = :posted and l.kind in :kinds group by l.currency, l.kind")
            .setParameter("person", personnelId)
            .setParameter("posted", SalaryPaymentStatus.POSTED)
            .setParameter("kinds", List.of(LineKind.DEDUCTION_CARRY, LineKind.DEBT_OFFSET))
            .getResultList();
    Map<String, BigDecimal> signed = new HashMap<>();
    for (Object[] r : rows) {
      BigDecimal amount = (BigDecimal) r[2];
      signed.merge(
          (String) r[0],
          r[1] == LineKind.DEDUCTION_CARRY ? amount : amount.negate(),
          BigDecimal::add);
    }
    signed.forEach(
        (currency, debt) -> {
          if (debt.signum() > 0) {
            out.computeIfAbsent(currency, k -> new Buckets()).openDebt = debt;
          }
        });
  }

  /** Oturumsuz sistem işi her alanı görür; oturumda izin aranır. */
  private static boolean hasAny(Set<String> authorities) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    return auth == null
        || auth.getAuthorities().stream().anyMatch(a -> authorities.contains(a.getAuthority()));
  }
}
