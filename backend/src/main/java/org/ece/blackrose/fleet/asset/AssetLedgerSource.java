package org.ece.blackrose.fleet.asset;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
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

  private static final String LOSS_SQL =
      """
      select x.id, x.closed_on, x.vehicle_id, v.plate, x.driver_id, d.full_name,
             a.name, x.quantity, coalesce(a.serial_no, a.code), x.deduction_amount,
             x.deduction_currency, x.charge_driver, x.status, x.deduction_reversed_on
      from fleet_asset_assignment x
        join fleet_asset a on a.id = x.asset_id
        left join vehicle v on v.id = x.vehicle_id
        left join driver d on d.id = x.driver_id
      where x.deleted = false and %s and x.deduction_amount is not null
        and x.closed_on between :from and :to
      order by x.closed_on
      """;

  private static final DateTimeFormatter DATE_TR = DateTimeFormatter.ofPattern("dd.MM.yyyy");

  private static final Locale TR = Locale.forLanguageTag("tr");

  @PersistenceContext private EntityManager em;

  @Override
  public Set<LedgerEntryType> types() {
    return Set.of(LedgerEntryType.ASSET_ASSIGNMENT, LedgerEntryType.ASSET_LOSS);
  }

  @Override
  public List<LedgerEntry> vehicleEntries(UUID vehicleId, LocalDate from, LocalDate to) {
    return all("x.vehicle_id = :id", vehicleId, from, to);
  }

  @Override
  public List<LedgerEntry> driverEntries(UUID driverId, LocalDate from, LocalDate to) {
    return all("x.driver_id = :id", driverId, from, to);
  }

  @Override
  public List<LedgerEntry> driversEntries(
      Collection<UUID> driverIds, LocalDate from, LocalDate to) {
    return driverIds.isEmpty() ? List.of() : all("x.driver_id in (:id)", driverIds, from, to);
  }

  private List<LedgerEntry> all(String condition, Object id, LocalDate from, LocalDate to) {
    List<LedgerEntry> rows = new ArrayList<>(query(condition, id, from, to));
    rows.addAll(losses(condition, id, from, to));
    return rows;
  }

  /** Kayıp/hurda kesintisi satırları (kapanış tarihinde). */
  @SuppressWarnings("unchecked")
  private List<LedgerEntry> losses(String condition, Object id, LocalDate from, LocalDate to) {
    List<Object[]> rows =
        em.createNativeQuery(LOSS_SQL.formatted(condition))
            .setParameter("id", id)
            .setParameter("from", from)
            .setParameter("to", to)
            .getResultList();
    return rows.stream().map(AssetLedgerSource::lossEntry).toList();
  }

  static LedgerEntry lossEntry(Object[] r) {
    AssignmentStatus status = AssignmentStatus.valueOf(r[12].toString());
    BigDecimal amount = new BigDecimal(r[9].toString());
    String currency = r[10].toString().trim();
    boolean charged = Boolean.parseBoolean(r[11].toString());
    StringBuilder text = new StringBuilder("Zimmet ").append(status.label().toLowerCase(TR));
    text.append(" kesintisi: ").append(r[6]);
    if (((Number) r[7]).intValue() > 1) {
      text.append(" × ").append(r[7]);
    }
    text.append(" · ").append(amount.toPlainString()).append(' ').append(currency);
    text.append(charged ? " · sürücü carisine borç yazıldı" : " · cariye yazılmadı");
    // İptal edilmiş kesinti (Paket 13) satırda kalır ama tutarı toplamlara girmez.
    boolean reversed = r.length > 13 && r[13] != null;
    if (reversed) {
      text.append(" · kesinti iptal edildi (").append(DATE_TR.format(date(r[13]))).append(')');
    }
    return new LedgerEntry(
        date(r[1]),
        LedgerEntryType.ASSET_LOSS,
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
        "TRY".equals(currency) && !reversed ? amount : null,
        status.name());
  }

  @SuppressWarnings("unchecked")
  private List<LedgerEntry> query(String condition, Object id, LocalDate from, LocalDate to) {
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
