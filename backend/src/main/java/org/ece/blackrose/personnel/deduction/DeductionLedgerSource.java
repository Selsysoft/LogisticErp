package org.ece.blackrose.personnel.deduction;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.fleet.service.LedgerEntry;
import org.ece.blackrose.fleet.service.LedgerEntrySource;
import org.ece.blackrose.fleet.service.LedgerEntryType;
import org.ece.blackrose.personnel.deduction.DeductionTypes.DeductionKind;
import org.springframework.stereotype.Component;

/**
 * Sürücü dökümünün kesinti kaynağı (K9): haciz/icra ödemesi ({@link LedgerEntryType#GARNISHMENT})
 * ve diğer kesinti ({@link LedgerEntryType#DRIVER_DEDUCTION}) ayrı türdür. Gider değildir
 * (sürücüden geri alınır); başvuru dosya no, TL tutar yalnız TL kesintide. İptal edilmiş kesinti
 * dökümde yoktur.
 */
@Component
class DeductionLedgerSource implements LedgerEntrySource {

  private static final String SQL =
      """
      select x.id, x.deduction_date, x.driver_id, d.full_name, x.kind, x.description,
             x.file_no, x.currency, x.amount
      from driver_deduction x join driver d on d.id = x.driver_id
      where x.deleted = false and x.status = 'POSTED' and %s
        and x.deduction_date between :from and :to
      order by x.deduction_date
      """;

  @PersistenceContext private EntityManager em;

  @Override
  public Set<LedgerEntryType> types() {
    return Set.of(LedgerEntryType.GARNISHMENT, LedgerEntryType.DRIVER_DEDUCTION);
  }

  @Override
  public List<LedgerEntry> driverEntries(UUID driverId, LocalDate from, LocalDate to) {
    return query("x.driver_id = :id", driverId, from, to);
  }

  @Override
  public List<LedgerEntry> driversEntries(
      Collection<UUID> driverIds, LocalDate from, LocalDate to) {
    return driverIds.isEmpty() ? List.of() : query("x.driver_id in (:id)", driverIds, from, to);
  }

  @SuppressWarnings("unchecked")
  private List<LedgerEntry> query(String condition, Object id, LocalDate from, LocalDate to) {
    List<Object[]> rows =
        em.createNativeQuery(SQL.formatted(condition))
            .setParameter("id", id)
            .setParameter("from", from)
            .setParameter("to", to)
            .getResultList();
    return rows.stream().map(DeductionLedgerSource::entry).toList();
  }

  static LedgerEntry entry(Object[] r) {
    DeductionKind kind = DeductionKind.valueOf(r[4].toString());
    String currency = r[7].toString().trim();
    BigDecimal amount = new BigDecimal(r[8].toString());
    return new LedgerEntry(
        r[1] instanceof LocalDate d ? d : ((java.sql.Date) r[1]).toLocalDate(),
        kind == DeductionKind.GARNISHMENT
            ? LedgerEntryType.GARNISHMENT
            : LedgerEntryType.DRIVER_DEDUCTION,
        uuid(r[0]),
        r[6] == null ? null : r[6].toString(),
        kind.label()
            + " · "
            + r[5]
            + ("TRY".equals(currency) ? "" : " · " + amount.toPlainString() + " " + currency),
        null,
        null,
        null,
        uuid(r[2]),
        r[3] == null ? null : r[3].toString(),
        null,
        null,
        "TRY".equals(currency) ? amount : null,
        "POSTED");
  }

  private static UUID uuid(Object value) {
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }
}
