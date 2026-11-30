package org.ece.blackrose.reporting.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Yönetim raporlarının ortak sorgu, kapsam ve dönüştürme yardımcıları (P11-B56). */
@Component
public class ManagementReportSupport {

  static final int MAX_PERIOD_DAYS = 1830;
  static final int MONEY = 2;

  /** Ortak süzgeç; boş alan süzmez. */
  public record ManagementFilter(
      LocalDate from,
      LocalDate to,
      UUID companyId,
      UUID branchId,
      UUID accountId,
      UUID vehicleId,
      UUID driverId,
      UUID stationId,
      Integer inactiveDays,
      boolean lossOnly,
      boolean onlyInactive) {}

  @PersistenceContext private EntityManager em;
  private final BranchScopeService scope;
  private final TenantClock clock;

  ManagementReportSupport(BranchScopeService scope, TenantClock clock) {
    this.scope = scope;
    this.clock = clock;
  }

  TenantClock clock() {
    return clock;
  }

  static void ensurePeriod(LocalDate from, LocalDate to) {
    if (from == null || to == null || to.isBefore(from)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "REPORT_PERIOD_INVALID",
          "Bitiş tarihi başlangıçtan önce olamaz.");
    }
    if (to.toEpochDay() - from.toEpochDay() > MAX_PERIOD_DAYS) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "REPORT_PERIOD_TOO_LONG",
          "Dönem en çok 5 yıl olabilir.");
    }
  }

  /**
   * Şirket ve iş yeri kapsamı; yalnız çağıranın verdiği sabit kolon adları birleştirilir, değerler
   * bağlı parametredir. LIMITED kullanıcı kapsam dışı şirket/iş yeri isterse 403.
   */
  String scopeClause(
      ManagementFilter filter,
      String branchColumn,
      String companyColumn,
      Map<String, Object> params,
      boolean allowNoBranch) {
    BranchFilter branch =
        scope.filter(
            filter.companyId(), filter.branchId() == null ? null : List.of(filter.branchId()));
    StringBuilder clause = new StringBuilder();
    if (branch.companyId() != null) {
      clause.append(" and ").append(companyColumn).append(" = :company");
      params.put("company", branch.companyId());
    }
    if (filter.branchId() != null) {
      clause.append(" and ").append(branchColumn).append(" = :branch");
      params.put("branch", filter.branchId());
    } else if (!branch.allBranches()) {
      clause.append(" and (");
      if (allowNoBranch) {
        clause.append(branchColumn).append(" is null or ");
      }
      clause.append(branchColumn).append(" in (:branches))");
      params.put("branches", branch.branchIds());
    }
    return clause.toString();
  }

  @SuppressWarnings("unchecked")
  List<Object[]> query(String sql, Map<String, Object> params, int limit) {
    Query query = em.createNativeQuery(sql + " limit " + limit);
    params.forEach(query::setParameter);
    return query.getResultList();
  }

  /** En çok {@link TableDownload#MAX_ROWS} satır; aşarsa 422 RESULT_TOO_LARGE. */
  List<Object[]> query(String sql, Map<String, Object> params) {
    List<Object[]> rows = query(sql, params, TableDownload.MAX_ROWS + 1);
    TableDownload.requireWithinLimit(rows.size());
    return rows;
  }

  Map<String, Object> params() {
    return new HashMap<>();
  }

  Instant startOf(LocalDate day) {
    return clock.startOf(day);
  }

  // ------------------------------------------------------------------ dönüştürücüler

  static UUID uuid(Object value) {
    return value == null ? null : value instanceof UUID id ? id : UUID.fromString(value.toString());
  }

  static BigDecimal dec(Object value) {
    if (value == null) {
      return null;
    }
    return value instanceof BigDecimal d ? d : new BigDecimal(value.toString());
  }

  static BigDecimal nz(BigDecimal value) {
    return value == null ? BigDecimal.ZERO : value;
  }

  static BigDecimal money(BigDecimal value) {
    return value == null ? null : value.setScale(MONEY, RoundingMode.HALF_UP);
  }

  static long lng(Object value) {
    return value == null ? 0L : ((Number) value).longValue();
  }

  static String text(Object value) {
    return value == null ? null : value.toString();
  }

  static LocalDate date(Object value) {
    if (value == null) {
      return null;
    }
    if (value instanceof java.sql.Date d) {
      return d.toLocalDate();
    }
    if (value instanceof LocalDate d) {
      return d;
    }
    return LocalDate.parse(value.toString().substring(0, 10));
  }

  static Instant instant(Object value) {
    if (value == null) {
      return null;
    }
    if (value instanceof Instant i) {
      return i;
    }
    if (value instanceof Timestamp t) {
      return t.toInstant();
    }
    if (value instanceof OffsetDateTime o) {
      return o.toInstant();
    }
    return Instant.parse(value.toString());
  }

  /** Pay/payda yüzdesi (2 hane); payda 0 ise null. */
  static BigDecimal percent(BigDecimal part, BigDecimal whole) {
    if (part == null || whole == null || whole.signum() == 0) {
      return null;
    }
    return part.multiply(BigDecimal.valueOf(100)).divide(whole, MONEY, RoundingMode.HALF_UP);
  }

  static BigDecimal ratio(BigDecimal part, BigDecimal whole, int scale) {
    if (part == null || whole == null || whole.signum() == 0) {
      return null;
    }
    return part.divide(whole, scale, RoundingMode.HALF_UP);
  }

  static String iso(LocalDate date) {
    return date == null ? null : date.toString();
  }
}
