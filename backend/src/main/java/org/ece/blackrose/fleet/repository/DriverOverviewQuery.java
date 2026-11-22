package org.ece.blackrose.fleet.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Sürücü listesinin sayfa başına toplu verisi (P4b-B2a/B2b): her biri tek sorgu, N+1 yok. Sefer
 * tablolarına yalnız okuma için SQL ile bakılır (filo → sevkiyat sınıf bağımlılığı yok).
 */
@Repository
public class DriverOverviewQuery {

  /** Güncel araç: eşlemenin geçerlilik aralığı bugünü kapsar. */
  public record CurrentVehicle(UUID vehicleId, String plate) {}

  @PersistenceContext private EntityManager entityManager;

  public Map<UUID, CurrentVehicle> currentVehicles(Collection<UUID> driverIds, LocalDate today) {
    Map<UUID, CurrentVehicle> result = new HashMap<>();
    List<?> rows =
        entityManager
            .createNativeQuery(
                """
                select a.driver_id, v.id, v.plate
                from vehicle_driver_assignment a join vehicle v on v.id = a.vehicle_id
                where a.driver_id in (:ids) and a.deleted = false
                  and a.valid_from <= :today and (a.valid_to is null or a.valid_to >= :today)
                order by a.valid_from
                """)
            .setParameter("ids", driverIds)
            .setParameter("today", today)
            .getResultList();
    for (Object row : rows) {
      Object[] c = (Object[]) row;
      result.put(uuid(c[0]), new CurrentVehicle(uuid(c[1]), (String) c[2]));
    }
    return result;
  }

  /** Yüklenmiş ya da yoldaki (LOADED/IN_TRANSIT) seferde etabı olan sürücüler. */
  public Set<UUID> onTrip(Collection<UUID> driverIds) {
    List<?> rows =
        entityManager
            .createNativeQuery(
                """
                select distinct l.driver_id
                from shipment_leg l join shipment s on s.id = l.shipment_id
                where l.driver_id in (:ids) and l.deleted = false and s.deleted = false
                  and s.status in ('LOADED', 'IN_TRANSIT')
                """)
            .setParameter("ids", driverIds)
            .getResultList();
    Set<UUID> result = new HashSet<>();
    rows.forEach(row -> result.add(uuid(row)));
    return result;
  }

  /** Açık (SUBMITTED, SENT_TO_FINANCE, APPROVED) avans talebi sayısı. */
  public Map<UUID, Integer> pendingAdvanceRequests(Collection<UUID> driverIds) {
    return counts(
        """
        select driver_id, count(*) from driver_advance_request
        where driver_id in (:ids) and deleted = false
          and status in ('SUBMITTED', 'SENT_TO_FINANCE', 'APPROVED')
        group by driver_id
        """,
        driverIds);
  }

  /** Bekleyen (SUBMITTED) izin talebi sayısı (P4b-B2b). */
  public Map<UUID, Integer> pendingLeaveRequests(Collection<UUID> driverIds) {
    return counts(
        """
        select driver_id, count(*) from driver_leave_request
        where driver_id in (:ids) and deleted = false and status = 'SUBMITTED'
        group by driver_id
        """,
        driverIds);
  }

  /** Bugünü kapsayan onaylı izni olan sürücüler (P4b-B2b; "izinde" türetilir, saklanmaz). */
  public Set<UUID> onApprovedLeave(Collection<UUID> driverIds, LocalDate today) {
    List<?> rows =
        entityManager
            .createNativeQuery(
                """
                select distinct driver_id from driver_leave_request
                where driver_id in (:ids) and deleted = false and status = 'APPROVED'
                  and start_date <= :today and end_date >= :today
                """)
            .setParameter("ids", driverIds)
            .setParameter("today", today)
            .getResultList();
    Set<UUID> result = new HashSet<>();
    rows.forEach(row -> result.add(uuid(row)));
    return result;
  }

  /** Onay bekleyen sürücü masrafı sayısı. */
  public Map<UUID, Integer> pendingExpenses(Collection<UUID> driverIds) {
    return counts(
        """
        select driver_id, count(*) from driver_expense
        where driver_id in (:ids) and deleted = false and status = 'PENDING'
        group by driver_id
        """,
        driverIds);
  }

  /**
   * Ayın sürüş günü (karar 7): teklif ve iptal dışındaki seferlerdeki etapların planlanan başlangıç
   * ve bitiş günleri arasındaki takvim günleri (firma saat dilimiyle), {@code [from, to]} ile
   * kırpılır; aynı gün birden çok etapta bir kez sayılır.
   */
  public Map<UUID, Integer> drivingDays(
      Collection<UUID> driverIds, LocalDate from, LocalDate to, String zone) {
    List<?> rows =
        entityManager
            .createNativeQuery(
                """
                select x.driver_id, count(distinct x.day) from (
                  select l.driver_id,
                         generate_series(
                           greatest(cast(l.planned_start at time zone :zone as date), :from),
                           least(cast(l.planned_end at time zone :zone as date), :to),
                           interval '1 day') as day
                  from shipment_leg l join shipment s on s.id = l.shipment_id
                  where l.driver_id in (:ids) and l.deleted = false and s.deleted = false
                    and s.status not in ('QUOTED', 'CANCELLED')
                    and cast(l.planned_start at time zone :zone as date) <= :to
                    and cast(l.planned_end at time zone :zone as date) >= :from
                ) x
                group by x.driver_id
                """)
            .setParameter("ids", driverIds)
            .setParameter("from", from)
            .setParameter("to", to)
            .setParameter("zone", zone)
            .getResultList();
    Map<UUID, Integer> result = new HashMap<>();
    for (Object row : rows) {
      Object[] c = (Object[]) row;
      result.put(uuid(c[0]), ((Number) c[1]).intValue());
    }
    return result;
  }

  private Map<UUID, Integer> counts(String sql, Collection<UUID> driverIds) {
    Map<UUID, Integer> result = new HashMap<>();
    for (Object row :
        entityManager.createNativeQuery(sql).setParameter("ids", driverIds).getResultList()) {
      Object[] c = (Object[]) row;
      result.put(uuid(c[0]), ((Number) c[1]).intValue());
    }
    return result;
  }

  private static UUID uuid(Object value) {
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }
}
