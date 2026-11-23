package org.ece.blackrose.fleet.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.tenant.TenantClock;

/** Yerel sorguyla çalışan döküm kaynaklarının ortak yardımcıları; değerler hep bağlı parametre. */
abstract class NativeLedgerSource implements LedgerEntrySource {

  @PersistenceContext private EntityManager em;

  private final TenantClock clock;

  NativeLedgerSource(TenantClock clock) {
    this.clock = clock;
  }

  @SuppressWarnings("unchecked")
  final List<Object[]> rows(String sql, Map<String, Object> params) {
    var query = em.createNativeQuery(sql);
    params.forEach(query::setParameter);
    return query.getResultList();
  }

  final Instant lower(LocalDate from) {
    return clock.startOf(from);
  }

  final Instant upper(LocalDate to) {
    return clock.startOf(to.plusDays(1));
  }

  static UUID uuid(Object value) {
    if (value == null) {
      return null;
    }
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }

  static BigDecimal decimal(Object value) {
    if (value == null) {
      return null;
    }
    return value instanceof BigDecimal d ? d : new BigDecimal(value.toString());
  }

  static LocalDate date(Object value) {
    if (value instanceof LocalDate d) {
      return d;
    }
    if (value instanceof java.sql.Date d) {
      return d.toLocalDate();
    }
    return LocalDate.parse(value.toString().substring(0, 10));
  }

  final LocalDate dateOfInstant(Object value) {
    if (value instanceof Instant i) {
      return clock.dateOf(i);
    }
    if (value instanceof OffsetDateTime o) {
      return clock.dateOf(o.toInstant());
    }
    if (value instanceof Timestamp t) {
      return clock.dateOf(t.toInstant());
    }
    return date(value);
  }

  static String text(Object value) {
    return value == null ? null : value.toString();
  }
}
