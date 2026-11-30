package org.ece.blackrose.fleet.incident;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.fleet.incident.IncidentTypes.IncidentType;
import org.ece.blackrose.fleet.service.LedgerEntry;
import org.ece.blackrose.fleet.service.LedgerEntrySource;
import org.ece.blackrose.fleet.service.LedgerEntryType;
import org.springframework.stereotype.Component;

/**
 * Araç ve sürücü dökümünün ceza/hasar kaynağı (P7-B4). Tutar bağlı araç masrafının KDV hariç
 * TL'sidir (aynı masraf araç masrafı kaynağında ikinci kez sayılmaz). Sürücü payı ayrıca masraf
 * payı satırı olarak gelir. İptal edilmiş olay listede yoktur.
 */
@Component
class IncidentLedgerSource implements LedgerEntrySource {

  private static final String SQL =
      """
      select i.id, i.incident_date, i.vehicle_id, v.plate, i.driver_id, d.full_name,
             case when e.net_amount is null or e.amount = 0 then e.tl_amount
                  else round(e.tl_amount * e.net_amount / e.amount, 2) end,
             i.incident_type, i.location, i.document_no, i.paid
      from fleet_incident i
        join vehicle_expense e on e.id = i.vehicle_expense_id and e.deleted = false
        left join vehicle v on v.id = i.vehicle_id
        left join driver d on d.id = i.driver_id
      where i.deleted = false and i.status = 'ACTIVE' and %s
        and i.incident_date between :from and :to
      order by i.incident_date
      """;

  @PersistenceContext private EntityManager em;

  @Override
  public Set<LedgerEntryType> types() {
    return Set.of(LedgerEntryType.INCIDENT);
  }

  @Override
  public List<LedgerEntry> vehicleEntries(UUID vehicleId, LocalDate from, LocalDate to) {
    return query("i.vehicle_id = :id", vehicleId, from, to);
  }

  @Override
  public List<LedgerEntry> driverEntries(UUID driverId, LocalDate from, LocalDate to) {
    return query("i.driver_id = :id", driverId, from, to);
  }

  @Override
  public List<LedgerEntry> driversEntries(
      Collection<UUID> driverIds, LocalDate from, LocalDate to) {
    return driverIds.isEmpty() ? List.of() : query("i.driver_id in (:id)", driverIds, from, to);
  }

  @SuppressWarnings("unchecked")
  private List<LedgerEntry> query(String condition, Object id, LocalDate from, LocalDate to) {
    List<Object[]> rows =
        em.createNativeQuery(SQL.formatted(condition))
            .setParameter("id", id)
            .setParameter("from", from)
            .setParameter("to", to)
            .getResultList();
    return rows.stream().map(IncidentLedgerSource::entry).toList();
  }

  private static LedgerEntry entry(Object[] r) {
    IncidentType type = IncidentType.valueOf(r[7].toString());
    String location = r[8] == null ? "" : " · " + r[8];
    return new LedgerEntry(
        date(r[1]),
        LedgerEntryType.INCIDENT,
        uuid(r[0]),
        r[9] == null ? null : r[9].toString(),
        type.label() + location,
        null,
        uuid(r[2]),
        r[3] == null ? null : r[3].toString(),
        uuid(r[4]),
        r[5] == null ? null : r[5].toString(),
        null,
        null,
        r[6] == null ? null : new BigDecimal(r[6].toString()),
        Boolean.TRUE.equals(r[10]) ? "PAID" : "UNPAID");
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
