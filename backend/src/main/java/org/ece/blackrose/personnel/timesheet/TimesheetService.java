package org.ece.blackrose.personnel.timesheet;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.changelog.ChangeSubject;
import org.ece.blackrose.common.changelog.EntityChangeLogService;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.personnel.installment.InstallmentMath;
import org.ece.blackrose.personnel.timesheet.TimesheetDtos.TimesheetDayRequest;
import org.ece.blackrose.personnel.timesheet.TimesheetDtos.TimesheetDayResponse;
import org.ece.blackrose.personnel.timesheet.TimesheetDtos.TimesheetResponse;
import org.ece.blackrose.personnel.timesheet.TimesheetDtos.TimesheetRowResponse;
import org.ece.blackrose.personnel.timesheet.TimesheetGrid.Cell;
import org.ece.blackrose.personnel.timesheet.TimesheetGrid.Manual;
import org.ece.blackrose.personnel.timesheet.TimesheetGrid.Span;
import org.ece.blackrose.personnel.timesheet.TimesheetTypes.TimesheetCode;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Aylık puantaj (K9, 9.10): satır sürücü, sütun gün. Seferde olunan günler iptal/teklif dışındaki
 * seferlerin etap planından, izinli günler onaylı izin talebinden anlık hesaplanır; yalnız elle
 * girilen günler saklanır. Elle değişiklik sürücü kartının alan günlüğüne ({@code timesheet:<gün>})
 * iz yazar. İş yeri kapsamı sunucuda; ayrılmış (LEFT) sürücü listelenmez. Tutar yoktur.
 */
@Service
public class TimesheetService {

  static final String FIELD = "timesheet:";

  private static final String DRIVERS_SQL =
      """
      select d.id, d.code, d.full_name, d.branch_id, b.name
      from driver d join branch b on b.id = d.branch_id
      where d.deleted = false and d.status <> 'LEFT' and %s
      order by d.full_name, d.code
      """;

  private static final String TRIPS_SQL =
      """
      select l.driver_id, l.planned_start, l.planned_end
      from shipment_leg l
        join shipment s on s.id = l.shipment_id and s.deleted = false
      where l.deleted = false and s.status not in ('QUOTED', 'CANCELLED')
        and l.driver_id in (:ids) and l.planned_start < :to and l.planned_end >= :from
      """;

  private static final String LEAVES_SQL =
      """
      select driver_id, leave_type, start_date, end_date from driver_leave_request
      where deleted = false and status = 'APPROVED' and driver_id in (:ids)
        and start_date <= :to and end_date >= :from
      """;

  /** Ekranda bir ay için en çok bu kadar sürücü (75 araçlı filo için geniş pay). */
  static final int MAX_ROWS = 2000;

  @PersistenceContext private EntityManager em;

  private final TimesheetDayRepository days;
  private final DriverRepository drivers;
  private final BranchScopeService scope;
  private final TenantClock clock;
  private final EntityChangeLogService changeLog;

  public TimesheetService(
      TimesheetDayRepository days,
      DriverRepository drivers,
      BranchScopeService scope,
      TenantClock clock,
      EntityChangeLogService changeLog) {
    this.days = days;
    this.drivers = drivers;
    this.scope = scope;
    this.clock = clock;
    this.changeLog = changeLog;
  }

  /** Ayın ızgarası; {@code branchIds} kapsamla kesişir, {@code search} ad ya da kod. */
  @Transactional(readOnly = true)
  public TimesheetResponse month(String monthText, Collection<UUID> branchIds, String search) {
    YearMonth month = InstallmentMath.period(monthText);
    List<Object[]> people = people(branchIds, search);
    List<UUID> ids = people.stream().map(r -> (UUID) r[0]).toList();
    LocalDate from = month.atDay(1);
    LocalDate to = month.atEndOfMonth();
    Map<UUID, List<Span>> trips = new HashMap<>();
    Map<UUID, List<Span>> paid = new HashMap<>();
    Map<UUID, List<Span>> unpaid = new HashMap<>();
    Map<UUID, Map<LocalDate, Manual>> manual = new HashMap<>();
    if (!ids.isEmpty()) {
      loadTrips(ids, from, to, trips);
      loadLeaves(ids, from, to, paid, unpaid);
      for (TimesheetDay day :
          days.findByDriverIdInAndWorkDateBetweenAndDeletedFalse(ids, from, to)) {
        manual
            .computeIfAbsent(day.getDriverId(), k -> new HashMap<>())
            .put(
                day.getWorkDate(),
                new Manual(day.getCode(), day.getNote(), day.getUpdatedBy(), day.getUpdatedAt()));
      }
    }
    List<TimesheetRowResponse> rows = new ArrayList<>();
    for (Object[] r : people) {
      UUID id = (UUID) r[0];
      List<Cell> cells =
          TimesheetGrid.cells(
              month,
              trips.getOrDefault(id, List.of()),
              paid.getOrDefault(id, List.of()),
              unpaid.getOrDefault(id, List.of()),
              manual.getOrDefault(id, Map.of()));
      rows.add(
          new TimesheetRowResponse(
              id,
              (String) r[1],
              (String) r[2],
              (UUID) r[3],
              (String) r[4],
              cells.stream().map(TimesheetService::toResponse).toList(),
              TimesheetGrid.totals(cells)));
    }
    return new TimesheetResponse(month.toString(), month.lengthOfMonth(), rows);
  }

  /** Günü elle yazar (otomatiği ezer); iz sürücü kartı günlüğüne. */
  @Transactional
  public TimesheetDayResponse set(UUID driverId, LocalDate date, TimesheetDayRequest request) {
    Driver driver = visibleDriver(driverId);
    TimesheetCode auto = autoCode(driver.getId(), date);
    TimesheetDay day =
        days.findByDriverIdAndWorkDateAndDeletedFalse(driverId, date)
            .orElseGet(() -> new TimesheetDay(driverId, date));
    TimesheetCode before = day.getCode() == null ? auto : day.getCode();
    String note = request.note() == null || request.note().isBlank() ? null : request.note().trim();
    day.set(request.code(), auto, note);
    days.saveAndFlush(day);
    changeLog.record(ChangeSubject.DRIVER, driverId, FIELD + date, before, request.code());
    return new TimesheetDayResponse(
        date, day.getCode(), auto, true, note, day.getUpdatedBy(), day.getUpdatedAt());
  }

  /** Elle kaydı kaldırır; gün otomatiğe döner. Kayıt yoksa bir şey yapmaz. */
  @Transactional
  public void clear(UUID driverId, LocalDate date) {
    visibleDriver(driverId);
    days.findByDriverIdAndWorkDateAndDeletedFalse(driverId, date)
        .ifPresent(
            day -> {
              day.markDeleted();
              days.saveAndFlush(day);
              changeLog.record(
                  ChangeSubject.DRIVER,
                  driverId,
                  FIELD + date,
                  day.getCode(),
                  autoCode(driverId, date));
            });
  }

  // --- iç

  private Driver visibleDriver(UUID driverId) {
    Driver driver =
        drivers
            .findById(driverId)
            .filter(d -> !d.isDeleted())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı."));
    scope.requireVisible(driver.getBranchId());
    return driver;
  }

  private TimesheetCode autoCode(UUID driverId, LocalDate date) {
    Map<UUID, List<Span>> trips = new HashMap<>();
    Map<UUID, List<Span>> paid = new HashMap<>();
    Map<UUID, List<Span>> unpaid = new HashMap<>();
    loadTrips(List.of(driverId), date, date, trips);
    loadLeaves(List.of(driverId), date, date, paid, unpaid);
    return TimesheetGrid.cells(
            YearMonth.from(date),
            trips.getOrDefault(driverId, List.of()),
            paid.getOrDefault(driverId, List.of()),
            unpaid.getOrDefault(driverId, List.of()),
            Map.of())
        .get(date.getDayOfMonth() - 1)
        .autoCode();
  }

  @SuppressWarnings("unchecked")
  private List<Object[]> people(Collection<UUID> requested, String search) {
    Set<UUID> allowed = scope.allowedOrNull();
    Set<UUID> branches = null;
    if (requested != null && !requested.isEmpty()) {
      branches = new HashSet<>(requested);
      if (allowed != null) {
        branches.retainAll(allowed);
      }
    } else if (allowed != null) {
      branches = allowed;
    }
    if (branches != null && branches.isEmpty()) {
      return List.of();
    }
    StringBuilder where = new StringBuilder("true");
    Map<String, Object> params = new HashMap<>();
    if (branches != null) {
      where.append(" and d.branch_id in (:branches)");
      params.put("branches", branches);
    }
    if (search != null && !search.isBlank()) {
      where.append(" and (lower(d.full_name) like :q or lower(d.code) like :q)");
      params.put("q", "%" + search.trim().toLowerCase(Locale.ROOT) + "%");
    }
    var query = em.createNativeQuery(DRIVERS_SQL.formatted(where)).setMaxResults(MAX_ROWS);
    params.forEach(query::setParameter);
    return ((List<Object[]>) query.getResultList())
        .stream()
            .map(
                r ->
                    new Object[] {
                      uuid(r[0]), (String) r[1], (String) r[2], uuid(r[3]), (String) r[4]
                    })
            .toList();
  }

  @SuppressWarnings("unchecked")
  private void loadTrips(
      List<UUID> ids, LocalDate from, LocalDate to, Map<UUID, List<Span>> target) {
    List<Object[]> rows =
        em.createNativeQuery(TRIPS_SQL)
            .setParameter("ids", ids)
            .setParameter("from", clock.startOf(from))
            .setParameter("to", clock.startOf(to.plusDays(1)))
            .getResultList();
    for (Object[] r : rows) {
      target
          .computeIfAbsent(uuid(r[0]), k -> new ArrayList<>())
          .add(new Span(clock.dateOf(instant(r[1])), clock.dateOf(instant(r[2]))));
    }
  }

  @SuppressWarnings("unchecked")
  private void loadLeaves(
      List<UUID> ids,
      LocalDate from,
      LocalDate to,
      Map<UUID, List<Span>> paid,
      Map<UUID, List<Span>> unpaid) {
    List<Object[]> rows =
        em.createNativeQuery(LEAVES_SQL)
            .setParameter("ids", ids)
            .setParameter("from", from)
            .setParameter("to", to)
            .getResultList();
    for (Object[] r : rows) {
      Map<UUID, List<Span>> target = "PAID".equals(String.valueOf(r[1])) ? paid : unpaid;
      target
          .computeIfAbsent(uuid(r[0]), k -> new ArrayList<>())
          .add(new Span(date(r[2]), date(r[3])));
    }
  }

  private static TimesheetDayResponse toResponse(Cell cell) {
    return new TimesheetDayResponse(
        cell.date(),
        cell.code(),
        cell.autoCode(),
        cell.manual(),
        cell.note(),
        cell.updatedBy(),
        cell.updatedAt());
  }

  static UUID uuid(Object value) {
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }

  static Instant instant(Object value) {
    if (value instanceof Instant i) {
      return i;
    }
    if (value instanceof OffsetDateTime o) {
      return o.toInstant();
    }
    return ((Timestamp) value).toInstant();
  }

  static LocalDate date(Object value) {
    if (value instanceof LocalDate d) {
      return d;
    }
    return ((java.sql.Date) value).toLocalDate();
  }
}
