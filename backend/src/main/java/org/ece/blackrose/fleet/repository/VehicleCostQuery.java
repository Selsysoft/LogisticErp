package org.ece.blackrose.fleet.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Araç maliyeti raporunun araç masrafı dışındaki kalemleri (P4b-B4). Sefer giderleri etap aracı
 * üzerinden araca bağlanır; taşeron gideri, araç masrafına bağlı sefer gideri (araç masrafı olarak
 * sayılır) ve sürücü masrafından doğan sefer gideri (sürücü masrafı olarak sayılır) hariçtir.
 * Onaylı sürücü masrafı aracına, sefer giderinin etap aracına ya da (sürücünün uygulamadan girdiği
 * etapsız sefer masrafında) sürücünün o seferdeki etabının aracına bağlanır; gideri silinmiş/ters
 * çevrilmiş masraf sayılmaz. Geri kazanılan tutarlar geçerli payların TL karşılığıdır (brüt
 * maliyetten düşülmez, karar 35). Tüm değerler bağlı parametredir.
 */
@Repository
public class VehicleCostQuery {

  /** Araç başına ek tutarlar (TL). */
  public record Extra(
      BigDecimal tripCostTl,
      BigDecimal driverExpenseTl,
      BigDecimal customerRecoveredTl,
      BigDecimal carrierRecoveredTl,
      BigDecimal driverRecoveredTl) {}

  private static final String SQL =
      """
      select x.vehicle_id, sum(x.trip), sum(x.driver), sum(x.customer), sum(x.carrier),
             sum(x.recovered)
      from (
        select l.vehicle_id, tc.tl_amount as trip, 0 as driver, 0 as customer, 0 as carrier,
               0 as recovered
        from trip_cost tc
        join shipment s on s.id = tc.shipment_id
        join shipment_leg l on l.id = tc.leg_id
        where tc.deleted = false and tc.status <> 'REVERSED' and tc.kind <> 'SUBCONTRACTOR'
          and tc.vehicle_expense_id is null and l.vehicle_id is not null
          and not exists (select 1 from driver_expense d where d.trip_cost_id = tc.id)
          and coalesce(tc.cost_date, cast(tc.created_at as date)) between :from and :to
          and (:allBranches or s.branch_id in (:branchIds))
        union all
        select coalesce(de.vehicle_id, dl.vehicle_id, sl.vehicle_id), 0,
               coalesce(dtc.tl_amount, case when de.currency = 'TRY' then de.amount else 0 end),
               0, 0, 0
        from driver_expense de
        left join trip_cost dtc on dtc.id = de.trip_cost_id
             and dtc.deleted = false and dtc.status <> 'REVERSED'
        left join shipment_leg dl on dl.id = dtc.leg_id
        left join lateral (
          select x.vehicle_id from shipment_leg x
          where x.shipment_id = de.shipment_id and x.driver_id = de.driver_id
            and x.deleted = false and x.vehicle_id is not null
          order by x.sequence_no limit 1) sl on true
        where de.deleted = false and de.status = 'APPROVED'
          and (de.trip_cost_id is null or dtc.id is not null)
          and de.expense_date between :from and :to
          and (:allBranches or de.branch_id in (:branchIds))
        union all
        select coalesce(ve.vehicle_id, l.vehicle_id, de.vehicle_id, e.vehicle_id, tl.vehicle_id),
               0, 0,
               case when cs.party = 'CUSTOMER' then cs.tl_amount else 0 end,
               case when cs.party = 'SUBCONTRACTOR' then cs.tl_amount else 0 end,
               case when cs.party = 'DRIVER' then cs.tl_amount else 0 end
        from cost_share cs
        left join trip_cost tc on cs.source_type = 'TRIP_COST' and tc.id = cs.source_id
        left join shipment_leg l on l.id = tc.leg_id
        left join driver_expense tde on tde.trip_cost_id = tc.id
        left join lateral (
          select x.vehicle_id from shipment_leg x
          where tc.leg_id is null and x.shipment_id = tc.shipment_id
            and x.driver_id = tde.driver_id and x.deleted = false and x.vehicle_id is not null
          order by x.sequence_no limit 1) tl on true
        left join vehicle_expense ve on cs.source_type = 'VEHICLE_EXPENSE' and ve.id = cs.source_id
        left join driver_expense de on cs.source_type = 'DRIVER_EXPENSE' and de.id = cs.source_id
        left join expense e on cs.source_type = 'EXPENSE' and e.id = cs.source_id
        where cs.deleted = false and cs.status <> 'REVERSED' and cs.party <> 'OURS'
          and coalesce(tc.cost_date, ve.expense_date, de.expense_date, e.invoice_date,
                       cs.share_date) between :from and :to
          and (:allBranches or cs.branch_id in (:branchIds))
      ) x
      where x.vehicle_id is not null
      group by x.vehicle_id
      """;

  @PersistenceContext private EntityManager entityManager;

  public Map<UUID, Extra> extras(
      LocalDate from, LocalDate to, boolean allBranches, Collection<UUID> branchIds) {
    Map<UUID, Extra> result = new HashMap<>();
    for (Object item :
        entityManager
            .createNativeQuery(SQL)
            .setParameter("from", from)
            .setParameter("to", to)
            .setParameter("allBranches", allBranches)
            .setParameter("branchIds", branchIds)
            .getResultList()) {
      Object[] row = (Object[]) item;
      UUID id = row[0] instanceof UUID uuid ? uuid : UUID.fromString(row[0].toString());
      result.put(
          id,
          new Extra(
              decimal(row[1]), decimal(row[2]), decimal(row[3]), decimal(row[4]), decimal(row[5])));
    }
    return result;
  }

  private static BigDecimal decimal(Object value) {
    if (value == null) {
      return BigDecimal.ZERO;
    }
    return value instanceof BigDecimal d ? d : new BigDecimal(value.toString());
  }
}
