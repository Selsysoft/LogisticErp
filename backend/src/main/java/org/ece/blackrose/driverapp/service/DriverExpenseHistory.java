package org.ece.blackrose.driverapp.service;

import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Masraf dosyaları (en çok 6, SFR-021) ve ekleme-yalnız durum geçmişi (SFR-F06-004). Satırlar
 * çağıranın işlemine yazılır; geçmiş satırı silinmez, düzeltilmez.
 */
@Component
public class DriverExpenseHistory {

  public static final int MAX_FILES = 6;

  public enum Action {
    SUBMITTED,
    RESUBMITTED,
    APPROVED,
    REJECTED
  }

  public record Entry(Action action, String note, boolean byDriver, Instant at) {}

  private final EntityManager entityManager;

  public DriverExpenseHistory(EntityManager entityManager) {
    this.entityManager = entityManager;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void record(UUID expenseId, Action action, String note, boolean byDriver) {
    entityManager
        .createNativeQuery(
            """
            insert into driver_expense_event (id, expense_id, action, note, by_driver, actor, at)
            values (:id, :expense, :action, :note, :byDriver, :actor, :at)
            """)
        .setParameter("id", UUID.randomUUID())
        .setParameter("expense", expenseId)
        .setParameter("action", action.name())
        .setParameter("note", note)
        .setParameter("byDriver", byDriver)
        .setParameter(
            "actor", AuthenticatedUser.current().map(AuthenticatedUser::email).orElse(null))
        .setParameter("at", Timestamp.from(Instant.now()))
        .executeUpdate();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void attach(UUID expenseId, List<UUID> fileIds) {
    for (int i = 0; i < fileIds.size(); i++) {
      entityManager
          .createNativeQuery(
              "insert into driver_expense_file (expense_id, seq, file_id) values (:e, :s, :f)")
          .setParameter("e", expenseId)
          .setParameter("s", (short) (i + 1))
          .setParameter("f", fileIds.get(i))
          .executeUpdate();
    }
  }

  /** Masraf başına dosyalar, sırasıyla. */
  @Transactional(readOnly = true)
  public Map<UUID, List<UUID>> files(Collection<UUID> expenseIds) {
    Map<UUID, List<UUID>> result = new LinkedHashMap<>();
    if (expenseIds.isEmpty()) {
      return result;
    }
    @SuppressWarnings("unchecked")
    List<Object[]> rows =
        entityManager
            .createNativeQuery(
                "select expense_id, file_id from driver_expense_file"
                    + " where expense_id in (:ids) order by expense_id, seq")
            .setParameter("ids", expenseIds)
            .getResultList();
    for (Object[] row : rows) {
      result.computeIfAbsent((UUID) row[0], k -> new ArrayList<>()).add((UUID) row[1]);
    }
    return result;
  }

  /** Masraf başına geçmiş, eskiden yeniye. */
  @Transactional(readOnly = true)
  public Map<UUID, List<Entry>> history(Collection<UUID> expenseIds) {
    Map<UUID, List<Entry>> result = new LinkedHashMap<>();
    if (expenseIds.isEmpty()) {
      return result;
    }
    @SuppressWarnings("unchecked")
    List<Object[]> rows =
        entityManager
            .createNativeQuery(
                "select expense_id, action, note, by_driver, at from driver_expense_event"
                    + " where expense_id in (:ids) order by expense_id, at, id")
            .setParameter("ids", expenseIds)
            .getResultList();
    for (Object[] row : rows) {
      result
          .computeIfAbsent((UUID) row[0], k -> new ArrayList<>())
          .add(
              new Entry(
                  Action.valueOf((String) row[1]),
                  (String) row[2],
                  (Boolean) row[3],
                  instant(row[4])));
    }
    return result;
  }

  private static Instant instant(Object value) {
    if (value instanceof Instant instant) {
      return instant;
    }
    if (value instanceof java.time.OffsetDateTime offset) {
      return offset.toInstant();
    }
    return ((Timestamp) value).toInstant();
  }
}
