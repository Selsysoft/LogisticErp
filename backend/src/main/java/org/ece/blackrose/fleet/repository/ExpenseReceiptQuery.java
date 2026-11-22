package org.ece.blackrose.fleet.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Mükerrer fiş sorgusu (P4b-B3): aynı şirket, fiş no (büyük/küçük harf ve baş/son boşluk duyarsız)
 * ve tarihte araç masrafı ya da reddedilmemiş sürücü masrafı. Araç masrafında karşı taraf
 * (tedarikçi carisi, yoksa istasyon) ikisinde de doluysa eşit olmalıdır; sürücü masrafının karşı
 * tarafı yoktur, her zaman eşleşir. Silinmiş (ters kaydı alınmış) masraf sayılmaz.
 */
@Repository
public class ExpenseReceiptQuery {

  private static final String VEHICLE_PARTY =
      "coalesce(cast(supplier_account_id as varchar), lower(trim(station)), '')";

  @PersistenceContext private EntityManager entityManager;

  /**
   * @param receipt küçük harfli, kırpılmış fiş no
   * @param party karşı taraf anahtarı; yoksa boş metin
   */
  public boolean exists(UUID companyId, String receipt, LocalDate date, String party) {
    Number vehicle =
        (Number)
            entityManager
                .createNativeQuery(
                    "select count(*) from vehicle_expense where deleted = false"
                        + " and company_id = :company and receipt_no is not null"
                        + " and lower(receipt_no) = :receipt and expense_date = :date"
                        + " and (:party = '' or "
                        + VEHICLE_PARTY
                        + " = '' or "
                        + VEHICLE_PARTY
                        + " = :party)")
                .setParameter("company", companyId)
                .setParameter("receipt", receipt)
                .setParameter("date", date)
                .setParameter("party", party)
                .getSingleResult();
    if (vehicle.longValue() > 0) {
      return true;
    }
    Number driver =
        (Number)
            entityManager
                .createNativeQuery(
                    "select count(*) from driver_expense where deleted = false"
                        + " and status <> 'REJECTED' and company_id = :company"
                        + " and receipt_no is not null and lower(receipt_no) = :receipt"
                        + " and expense_date = :date")
                .setParameter("company", companyId)
                .setParameter("receipt", receipt)
                .setParameter("date", date)
                .getSingleResult();
    return driver.longValue() > 0;
  }
}
