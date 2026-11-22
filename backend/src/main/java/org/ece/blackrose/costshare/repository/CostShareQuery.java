package org.ece.blackrose.costshare.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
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
}
