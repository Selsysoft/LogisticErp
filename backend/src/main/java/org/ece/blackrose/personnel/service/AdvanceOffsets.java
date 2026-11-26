package org.ece.blackrose.personnel.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.personnel.payroll.PayrollTypes.SalaryPaymentStatus;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.PerDiemStatus;
import org.springframework.stereotype.Component;

/**
 * Sürücü avansının mahsup edilmiş kısmı için tek hesap (P8 düzeltme): maaş ödemesi mahsubu (kayıtlı
 * ödemedeki avans satırları) + ödenmiş harcırah mahsubu. Maaş, harcırah ve sürücü özet kartı aynı
 * açık avansı görür; aynı avans iki yerde düşülemez. Mahsup öncesi avans satırları {@code FOR
 * UPDATE} ile kilitlenir; eşzamanlı iki mahsup sıraya girer.
 */
@Component
public class AdvanceOffsets {

  @PersistenceContext private EntityManager entityManager;

  /** Avans başına kullanılmış mahsup (maaş + harcırah); kullanılmamış avans haritada yoktur. */
  public Map<UUID, BigDecimal> used(Collection<UUID> advanceIds) {
    Map<UUID, BigDecimal> used = new HashMap<>();
    if (advanceIds.isEmpty()) {
      return used;
    }
    List<Object[]> payroll =
        entityManager
            .createQuery(
                "select l.advanceRequestId, sum(l.amount) from SalaryPaymentLine l, SalaryPayment p"
                    + " where p.id = l.paymentId and p.status = :posted"
                    + " and l.advanceRequestId in :ids group by l.advanceRequestId",
                Object[].class)
            .setParameter("posted", SalaryPaymentStatus.POSTED)
            .setParameter("ids", advanceIds)
            .getResultList();
    List<Object[]> perDiem =
        entityManager
            .createQuery(
                "select p.advanceRequestId, sum(p.offsetAmount) from PerDiem p"
                    + " where p.status = :paid and p.advanceRequestId in :ids"
                    + " group by p.advanceRequestId",
                Object[].class)
            .setParameter("paid", PerDiemStatus.PAID)
            .setParameter("ids", advanceIds)
            .getResultList();
    for (List<Object[]> rows : List.of(payroll, perDiem)) {
      for (Object[] row : rows) {
        used.merge((UUID) row[0], (BigDecimal) row[1], BigDecimal::add);
      }
    }
    return used;
  }

  /** Mahsup edilecek avans satırlarını kimlik sırasıyla kilitler (kilitlenme sırası sabit). */
  public void lock(Collection<UUID> advanceIds) {
    if (advanceIds.isEmpty()) {
      return;
    }
    entityManager
        .createNativeQuery(
            "select id from driver_advance_request where id in (:ids) order by id for update")
        .setParameter("ids", advanceIds)
        .getResultList();
  }
}
