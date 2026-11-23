package org.ece.blackrose.fleet.asset;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.fleet.asset.AssetTypes.AssignmentStatus;
import org.ece.blackrose.fleet.service.LedgerEntry;
import org.ece.blackrose.fleet.service.LedgerEntrySource;
import org.ece.blackrose.fleet.service.LedgerEntryType;
import org.springframework.stereotype.Component;

/**
 * Araç ve sürücü dökümünün zimmet kaynağı (P7-B7). Zimmet tarihinde tek satır; tutar yoktur (gider
 * değil), durum zimmetin güncel durumudur (açık, iade, kayıp, hurda). Başvuru seri no ya da kod.
 */
@Component
class AssetLedgerSource implements LedgerEntrySource {

  private static final String SQL =
      """
      select x.id, x.assigned_on, x.vehicle_id, v.plate, x.driver_id, d.full_name,
             a.name, x.quantity, coalesce(a.serial_no, a.code), x.status, x.closed_on
      from fleet_asset_assignment x
        join fleet_asset a on a.id = x.asset_id
        left join vehicle v on v.id = x.vehicle_id
        left join driver d on d.id = x.driver_id
      where x.deleted = false and %s
        and x.assigned_on between :from and :to
      order by x.assigned_on
      """;

  private static final DateTimeFormatter DATE_TR = DateTimeFormatter.ofPattern("dd.MM.yyyy");

  @PersistenceContext private EntityManager em;

  @Override
  public Set<LedgerEntryType> types() {
    return Set.of(LedgerEntryType.ASSET_ASSIGNMENT);
  }

  @Override
  public List<LedgerEntry> vehicleEntries(UUID vehicleId, LocalDate from, LocalDate to) {
    return query("x.vehicle_id = :id", vehicleId, from, to);
  }

  @Override
  public List<LedgerEntry> driverEntries(UUID driverId, LocalDate from, LocalDate to) {
    return query("x.driver_id = :id", driverId, from, to);
  }

  @SuppressWarnings("unchecked")
  private List<LedgerEntry> query(String condition, UUID id, LocalDate from, LocalDate to) {
    List<Object[]> rows =
        em.createNativeQuery(SQL.formatted(condition))
            .setParameter("id", id)
            .setParameter("from", from)
            .setParameter("to", to)
            .getResultList();
    return rows.stream().map(AssetLedgerSource::entry).toList();
  }

  static LedgerEntry entry(Object[] r) {
    AssignmentStatus status = AssignmentStatus.valueOf(r[9].toString());
    int quantity = ((Number) r[7]).intValue();
    StringBuilder text = new StringBuilder("Zimmet: ").append(r[6]);
    if (quantity > 1) {
      text.append(" × ").append(quantity);
    }
    if (status != AssignmentStatus.ACTIVE) {
      text.append(" · ").append(status.label());
      if (r[10] != null) {
        text.append(' ').append(date(r[10]).format(DATE_TR));
      }
    }
    return new LedgerEntry(
        date(r[1]),
        LedgerEntryType.ASSET_ASSIGNMENT,
        uuid(r[0]),
        r[8] == null ? null : r[8].toString(),
        text.toString(),
        null,
        uuid(r[2]),
        r[3] == null ? null : r[3].toString(),
        uuid(r[4]),
        r[5] == null ? null : r[5].toString(),
        null,
        null,
        null,
        status.name());
  }

  private static UUID uuid(Object value) {
    if (value == null) {
      return null;
    }
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }

  private static LocalDate date(Object value) {
    if (value instanceof LocalDate d) {
      return d;
    }
    if (value instanceof java.sql.Date d) {
      return d.toLocalDate();
    }
    return LocalDate.parse(value.toString().substring(0, 10));
  }
}
