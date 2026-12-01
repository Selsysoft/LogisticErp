package org.ece.blackrose.costshare.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.costshare.domain.CostShareTypes.Party;
import org.springframework.stereotype.Repository;

/** Paylaştırmanın yerel sorguları (P4b-B4); tüm değerler bağlı parametredir. */
@Repository
public class CostShareQuery {

  @PersistenceContext private EntityManager entityManager;

  /**
   * Kaynağın payları üzerinde işlem sonuna dek süren danışma kilidi: aynı masrafa eşzamanlı iki
   * takım yazılamaz.
   */
  public void lockSource(String sourceType, UUID sourceId) {
    entityManager
        .createNativeQuery("select cast(pg_advisory_xact_lock(hashtextextended(:key, 0)) as text)")
        .setParameter("key", "cost_share:" + sourceType + ":" + sourceId)
        .getSingleResult();
  }

  /**
   * Sefer giderinin kapanışta açılmış (iptal edilmemiş) ödeme planı var mı. Plan, gider hareketiyle
   * aynı cari, iş yeri, para birimi ve açıklamayı taşır; tutar düşülen pay kadar farklı olabilir.
   */
  public boolean hasPlan(UUID tripCostId) {
    Object result =
        entityManager
            .createNativeQuery(
                """
                select exists (
                  select 1 from account_transaction t
                    join payment_plan p on p.account_id = t.account_id
                     and p.branch_id = t.branch_id and p.currency = t.currency
                     and p.description is not distinct from t.description
                   where t.source_type = 'TRIP_COST' and t.source_id = :costId
                     and t.deleted = false and p.purchase_invoice_id is null
                     and p.deleted = false and p.status <> 'CANCELLED')
                """)
            .setParameter("costId", tripCostId)
            .getSingleResult();
    return Boolean.TRUE.equals(result);
  }

  /**
   * Seferlerin geçerli müşteri paylarının TL toplamı (yansıtılacak gider gelir tahmini). Pay sefere
   * sefer gideri ya da sefere bağlı araç masrafı üzerinden bağlanır.
   */
  public Map<UUID, BigDecimal> customerTlByShipment(Collection<UUID> shipmentIds) {
    Map<UUID, BigDecimal> totals = new HashMap<>();
    if (shipmentIds.isEmpty()) {
      return totals;
    }
    for (Object item :
        entityManager
            .createNativeQuery(
                """
                select coalesce(tc.shipment_id, vtc.shipment_id), sum(cs.tl_amount)
                from cost_share cs
                left join trip_cost tc on cs.source_type = 'TRIP_COST' and tc.id = cs.source_id
                     and tc.deleted = false and tc.status <> 'REVERSED'
                left join vehicle_expense ve on cs.source_type = 'VEHICLE_EXPENSE'
                     and ve.id = cs.source_id and ve.deleted = false
                left join trip_cost vtc on vtc.vehicle_expense_id = ve.id and vtc.deleted = false
                where cs.deleted = false and cs.party = 'CUSTOMER' and cs.status <> 'REVERSED'
                  and coalesce(tc.shipment_id, vtc.shipment_id) in (:ids)
                group by 1
                """)
            .setParameter("ids", shipmentIds)
            .getResultList()) {
      Object[] row = (Object[]) item;
      UUID id = row[0] instanceof UUID uuid ? uuid : UUID.fromString(row[0].toString());
      totals.put(id, (BigDecimal) row[1]);
    }
    return totals;
  }

  /**
   * Sefere bağlı pay (Paket 16b). {@code tripCostId} payın bağlandığı sefer gideri (kayıtlı
   * masrafta boş); {@code expense} kaynak sefer bağlamlı kayıtlı masraftır; {@code invoiced}
   * yansıtma faturası kesilmiş; {@code netTl} KDV hariç TL (araç masrafı ve kayıtlı masrafta pay
   * net oranında; sefer giderinin tutarı zaten nettir).
   */
  public record ShipmentShare(
      UUID shipmentId,
      UUID tripCostId,
      Party party,
      boolean expense,
      boolean invoiced,
      BigDecimal netTl) {}

  /**
   * Seferlerin sürücü/taşeron payları (sefer gideri, sefere bağlı araç masrafı ya da sefer bağlamlı
   * kayıtlı masraf üzerinden) ve sefer bağlamlı kayıtlı masrafın müşteri payları. Tek sorgu.
   */
  public List<ShipmentShare> sharesByShipment(Collection<UUID> shipmentIds) {
    List<ShipmentShare> result = new ArrayList<>();
    if (shipmentIds.isEmpty()) {
      return result;
    }
    for (Object item :
        entityManager
            .createNativeQuery(
                """
                select coalesce(tc.shipment_id, vtc.shipment_id, e.shipment_id),
                       coalesce(tc.id, vtc.id), cs.party, cs.source_type, cs.status,
                       case
                         when ve.id is not null and ve.net_amount is not null and ve.amount <> 0
                           then round(cs.tl_amount * ve.net_amount / ve.amount, 2)
                         when e.id is not null and e.total_amount <> 0
                           then round(cs.tl_amount * e.net_amount / e.total_amount, 2)
                         else cs.tl_amount end
                from cost_share cs
                left join trip_cost tc on cs.source_type = 'TRIP_COST' and tc.id = cs.source_id
                     and tc.deleted = false and tc.status <> 'REVERSED'
                left join vehicle_expense ve on cs.source_type = 'VEHICLE_EXPENSE'
                     and ve.id = cs.source_id and ve.deleted = false
                left join trip_cost vtc on vtc.vehicle_expense_id = ve.id and vtc.deleted = false
                left join expense e on cs.source_type = 'EXPENSE' and e.id = cs.source_id
                     and e.status = 'POSTED' and e.deleted = false
                where cs.deleted = false and cs.status <> 'REVERSED'
                  and (cs.party in ('DRIVER', 'SUBCONTRACTOR')
                       or (cs.party = 'CUSTOMER' and cs.source_type = 'EXPENSE'))
                  and coalesce(tc.shipment_id, vtc.shipment_id, e.shipment_id) in (:ids)
                """)
            .setParameter("ids", shipmentIds)
            .getResultList()) {
      Object[] row = (Object[]) item;
      result.add(
          new ShipmentShare(
              uuid(row[0]),
              row[1] == null ? null : uuid(row[1]),
              Party.valueOf(row[2].toString()),
              "EXPENSE".equals(row[3].toString()),
              "INVOICED".equals(row[4].toString()),
              (BigDecimal) row[5]));
    }
    return result;
  }

  private static UUID uuid(Object value) {
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }
}
