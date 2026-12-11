package org.ece.blackrose.personnel.payroll;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.ece.blackrose.finance.service.LedgerDescriptions;
import org.ece.blackrose.finance.service.LedgerService;
import org.ece.blackrose.finance.service.LedgerService.Posting;
import org.ece.blackrose.personnel.domain.Personnel;
import org.ece.blackrose.personnel.payroll.PayrollRepositories.TripFeeAccrualRepository;
import org.ece.blackrose.personnel.salary.SalaryDefinition;
import org.ece.blackrose.personnel.salary.SalaryDefinition.PayModel;
import org.ece.blackrose.personnel.salary.SalaryDefinitionRepository;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.service.ShipmentStatusChanged;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Şoföre göre seçimli sefer ücreti (DA-20b P3). Yalnız maaş tanımı {@code TRIP_FEE} olan şoför için
 * çalışır; aylık modeldeki şoförde hiçbir şey yazılmaz (hak ediş resmi + elden maaştan yürür).
 *
 * <p>Teslim edilen (DELIVERED/INVOICED/CLOSED) her sefer, seferin günündeki tanımın ücreti kadar,
 * ücretin kendi parasında personel carisine "Sefer hakedişi" ALACAK yazar (kaynak {@code TRIP_FEE};
 * seferin günü: etapların en erken planlanan başlangıcı, yoksa planlanan yükleme). Ücret her şey
 * dahildir (DA-23): resmi maaş bu şoförde cariye ayrıca alacak yazmaz; bankadan ödendiği gün o
 * günün kuruyla ücret parasına çevrilip hak edişten düşülür ({@code PayrollService#pay}). Avans ve
 * diğer ödemeler de aynı hak edişten düşer; kalan elden ödenir. Her durum değişiminde ilgili
 * şoför-ay yeniden eşlenir: değişen satırın cari hareketi ters çevrilir, yenisi yazılır (silme yok,
 * idempotent). Eski satırlardaki ilk sefer mahsubu ({@code officialOffset}) yeniden eşlemede 0'a
 * döner.
 */
@Service
public class TripFeeService {

  public static final String SOURCE = "TRIP_FEE";
  private static final Set<ShipmentStatus> DONE =
      Set.of(ShipmentStatus.DELIVERED, ShipmentStatus.INVOICED, ShipmentStatus.CLOSED);

  private final TripFeeAccrualRepository accruals;
  private final SalaryDefinitionRepository definitions;
  private final LedgerService ledger;
  private final TenantClock clock;

  @PersistenceContext private EntityManager entityManager;

  public TripFeeService(
      TripFeeAccrualRepository accruals,
      SalaryDefinitionRepository definitions,
      LedgerService ledger,
      TenantClock clock) {
    this.accruals = accruals;
    this.definitions = definitions;
    this.ledger = ledger;
    this.clock = clock;
  }

  /** Teslim kümesine giriş/çıkış seferin şoför-aylarını yeniden eşler (aynı işlem). */
  @EventListener
  public void onStatusChanged(ShipmentStatusChanged event) {
    if (DONE.contains(event.from()) != DONE.contains(event.to())) {
      resyncShipment(event.shipmentId());
    }
  }

  /** Seferin eski (etkin tahakkuk) ve güncel (etap şoförü) şoför-aylarını yeniden eşler. */
  @Transactional
  public void resyncShipment(UUID shipmentId) {
    // Durum değişimi henüz yazılmadı; yerel sorgular güncel durumu görsün.
    entityManager.flush();
    Set<List<Object>> targets = new LinkedHashSet<>();
    for (TripFeeAccrual row :
        accruals.findByShipmentIdAndStatus(shipmentId, TripFeeAccrual.ACTIVE)) {
      targets.add(List.of(row.getPersonnelId(), YearMonth.parse(row.getPeriod())));
    }
    for (Object item :
        entityManager
            .createNativeQuery(
                "select vts2.shipment_id from vehicle_tour_shipment vts1"
                    + " join vehicle_tour vt on vt.id = vts1.tour_id and vt.deleted = false"
                    + " join vehicle_tour_shipment vts2 on vts2.tour_id = vt.id"
                    + " and vts2.deleted = false"
                    + " where vts1.shipment_id = :id and vts1.deleted = false")
            .setParameter("id", shipmentId)
            .getResultList()) {
      UUID siblingId = uuid(item);
      for (TripFeeAccrual row :
          accruals.findByShipmentIdAndStatus(siblingId, TripFeeAccrual.ACTIVE)) {
        targets.add(List.of(row.getPersonnelId(), YearMonth.parse(row.getPeriod())));
      }
    }
    List<?> personnel =
        entityManager
            .createNativeQuery(
                "select distinct p.id from shipment_leg l"
                    + " join personnel p on p.driver_id = l.driver_id and p.deleted = false"
                    + " where l.shipment_id = :id and l.deleted = false and exists (select 1"
                    + " from salary_definition d where d.personnel_id = p.id"
                    + " and d.deleted = false and d.pay_model = 'TRIP_FEE')")
            .setParameter("id", shipmentId)
            .getResultList();
    if (!personnel.isEmpty()) {
      YearMonth period = YearMonth.from(tripDate(shipmentId));
      for (Object id : personnel) {
        targets.add(List.of(uuid(id), period));
      }
    }
    for (List<Object> target : targets) {
      resync((UUID) target.get(0), (YearMonth) target.get(1));
    }
  }

  /**
   * Şoför-ayı yeniden eşler: o ayın teslim edilmiş, sefer ücretli tanıma düşen seferleri gün
   * sırasıyla, her biri tam ücretle. Farklı olan etkin satırlar ters kayıtla kapanır.
   */
  @Transactional
  public void resync(UUID personnelId, YearMonth period) {
    Personnel card = definitions.lockPersonnel(personnelId).orElse(null);
    if (card == null) {
      return;
    }
    Map<UUID, TripFeeAccrual> wanted = new HashMap<>();
    Map<UUID, String> tourLabels = new HashMap<>();
    if (card.getDriverId() != null) {
      List<SalaryDefinition> defs = definitions.findByPersonnelIdOrderByValidFrom(card.getId());
      for (Trip trip : trips(card.getDriverId(), period)) {
        SalaryDefinition def = covering(defs, trip.date());
        if (def == null || def.getPayModel() != PayModel.TRIP_FEE) {
          continue;
        }
        if (trip.tourNo() != null) {
          tourLabels.put(trip.id(), trip.tourNo());
        }
        wanted.put(
            trip.id(),
            new TripFeeAccrual(
                card,
                trip.id(),
                trip.date(),
                def.getTripFee(),
                BigDecimal.ZERO,
                def.getTripFeeCurrency(),
                def.getId()));
      }
    }
    Map<UUID, String> numbers = new HashMap<>();
    for (TripFeeAccrual old :
        accruals.findByPersonnelIdAndPeriodAndStatus(
            card.getId(), period.toString(), TripFeeAccrual.ACTIVE)) {
      TripFeeAccrual next = wanted.get(old.getShipmentId());
      if (next != null && next.sameAs(old)) {
        wanted.remove(old.getShipmentId());
        continue;
      }
      ledger.reverseSource(
          SOURCE,
          old.getId(),
          old.getTripDate(),
          LedgerDescriptions.fit(
              "Sefer ücreti düzeltmesi: " + number(numbers, old.getShipmentId())));
      old.markReversed();
      accruals.saveAndFlush(old);
    }
    List<TripFeeAccrual> fresh = new ArrayList<>(wanted.values());
    fresh.sort(Comparator.comparing(TripFeeAccrual::getTripDate));
    for (TripFeeAccrual row : fresh) {
      accruals.saveAndFlush(row);
      if (row.getAmount().signum() > 0) {
        String label =
            tourLabels.containsKey(row.getShipmentId())
                ? tourLabels.get(row.getShipmentId())
                : number(numbers, row.getShipmentId());
        String text = "Sefer hakedişi: " + label;
        ledger.post(
            new Posting(
                card.getAccountId(),
                card.getBranchId(),
                Direction.CREDIT,
                new Money(row.getAmount(), row.getCurrency()),
                row.getTripDate(),
                LedgerDescriptions.fit(text),
                SOURCE,
                row.getId(),
                null));
      }
    }
  }

  /** Şoför verilen günde sefer ücretli mi (tur hak edişindeki elle sefer ücreti engeli). */
  @Transactional(readOnly = true)
  public boolean automatic(UUID driverId, LocalDate date) {
    if (driverId == null || date == null) {
      return false;
    }
    Number count =
        (Number)
            entityManager
                .createNativeQuery(
                    "select count(*) from salary_definition d"
                        + " join personnel p on p.id = d.personnel_id and p.deleted = false"
                        + " where p.driver_id = :driver and d.deleted = false"
                        + " and d.pay_model = 'TRIP_FEE' and d.valid_from <= :day"
                        + " and (d.valid_to is null or d.valid_to >= :day)")
                .setParameter("driver", driverId)
                .setParameter("day", date)
                .getSingleResult();
    return count.longValue() > 0;
  }

  // --- iç

  private record Trip(UUID id, LocalDate date, String number, String tourNo) {}

  /**
   * Şoförün teslim edilmiş seferleri; aynı aktif turdaki birden çok sefer tek tur hakkedişi olarak
   * en erken sefere toplanır, günü (tenant saat dilimi) dönem içinde olanlar sıralı döner.
   */
  private List<Trip> trips(UUID driverId, YearMonth period) {
    Map<UUID, List<Trip>> byGroup = new LinkedHashMap<>();
    for (Object item :
        entityManager
            .createNativeQuery(
                "select s.id, coalesce(min(l2.planned_start), s.planned_pickup), s.number,"
                    + " vt.id, vt.tour_no"
                    + " from shipment s"
                    + " join shipment_leg l on l.shipment_id = s.id and l.deleted = false"
                    + " and l.driver_id = :driver"
                    + " left join shipment_leg l2 on l2.shipment_id = s.id and l2.deleted = false"
                    + " left join vehicle_tour_shipment vts"
                    + "   on vts.shipment_id = s.id and vts.deleted = false"
                    + " left join vehicle_tour vt on vt.id = vts.tour_id and vt.deleted = false"
                    + " where s.deleted = false and s.status in ('DELIVERED', 'INVOICED', 'CLOSED')"
                    + " and s.planned_pickup >= :from and s.planned_pickup < :to"
                    + " group by s.id, s.planned_pickup, s.number, vt.id, vt.tour_no")
            .setParameter("driver", driverId)
            .setParameter("from", clock.startOf(period.atDay(1).minusDays(45)))
            .setParameter("to", clock.startOf(period.atEndOfMonth().plusDays(46)))
            .getResultList()) {
      Object[] row = (Object[]) item;
      UUID shipmentId = uuid(row[0]);
      LocalDate day = clock.dateOf(instant(row[1]));
      String number = String.valueOf(row[2]);
      UUID groupKey = row[3] == null ? shipmentId : uuid(row[3]);
      String tourNo = row[4] == null ? null : String.valueOf(row[4]);
      byGroup
          .computeIfAbsent(groupKey, k -> new ArrayList<>())
          .add(new Trip(shipmentId, day, number, tourNo));
    }
    List<Trip> result = new ArrayList<>();
    for (List<Trip> group : byGroup.values()) {
      group.sort(Comparator.comparing(Trip::date).thenComparing(Trip::number));
      Trip first = group.get(0);
      if (YearMonth.from(first.date()).equals(period)) {
        result.add(first);
      }
    }
    result.sort(Comparator.comparing(Trip::date).thenComparing(Trip::number));
    return result;
  }

  private LocalDate tripDate(UUID shipmentId) {
    Object value =
        entityManager
            .createNativeQuery(
                "select coalesce(min(l.planned_start), s.planned_pickup) from shipment s"
                    + " left join shipment_leg l on l.shipment_id = s.id and l.deleted = false"
                    + " where s.id = :id group by s.planned_pickup")
            .setParameter("id", shipmentId)
            .getSingleResult();
    return clock.dateOf(instant(value));
  }

  private String number(Map<UUID, String> cache, UUID shipmentId) {
    return cache.computeIfAbsent(
        shipmentId,
        id -> {
          List<?> rows =
              entityManager
                  .createNativeQuery("select number from shipment where id = :id")
                  .setParameter("id", id)
                  .getResultList();
          return rows.isEmpty() ? id.toString() : String.valueOf(rows.get(0));
        });
  }

  private static SalaryDefinition covering(List<SalaryDefinition> defs, LocalDate day) {
    for (SalaryDefinition def : defs) {
      if (!def.getValidFrom().isAfter(day)
          && (def.getValidTo() == null || !def.getValidTo().isBefore(day))) {
        return def;
      }
    }
    return null;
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

  private static UUID uuid(Object value) {
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }
}
