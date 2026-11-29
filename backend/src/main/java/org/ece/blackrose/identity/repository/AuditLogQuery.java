package org.ece.blackrose.identity.repository;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.identity.domain.AuditLog;
import org.springframework.stereotype.Repository;

/**
 * Denetim günlüğünün süzgeçli sayfa ve süzgeç adedi sorguları (P4b-B1). SQL sabit parçalardan
 * kurulur, her değer bağlı parametredir; sıralama sütunu çağıranın beyaz listesinden. Adet kendi
 * alanı hariç diğer süzgeçlerle sayılır (kaskad).
 */
@Repository
public class AuditLogQuery {

  /** Süzgeç alanları; {@code key} uçta ve yanıtta kullanılan ad. */
  public enum FacetField {
    EVENT_TYPE("eventType", "l.event_type"),
    ACTOR("actor", "l.actor_email");

    private final String key;
    private final String column;

    FacetField(String key, String column) {
      this.key = key;
      this.column = column;
    }

    public String key() {
      return key;
    }

    public static FacetField ofKey(String key) {
      for (FacetField field : values()) {
        if (field.key.equals(key)) {
          return field;
        }
      }
      return null;
    }
  }

  /**
   * Ölçütler. {@code search} küçük harfli; {@code from} dahil, {@code to} hariç an. Boş küme/null =
   * süzgeç yok. {@code scope} (P9-B5) null = tüm iş yerleri; doluysa yalnız bu iş yerlerine atanmış
   * kullanıcıların kayıtları, boşsa hiçbiri.
   */
  @Schema(name = "AuditLogQueryCriteria")
  public record Criteria(
      Collection<String> eventTypes,
      Collection<String> actors,
      Instant from,
      Instant to,
      String search,
      Collection<UUID> scope) {}

  @Schema(name = "AuditLogQueryFacetRow")
  public record FacetRow(String value, long count) {}

  private static final String FROM = " from audit_log l where ";

  @PersistenceContext private EntityManager entityManager;

  @SuppressWarnings("unchecked")
  public List<AuditLog> page(Criteria criteria, String orderBy, int limit, long offset) {
    Where where = where(criteria, null);
    Query query =
        entityManager.createNativeQuery(
            "select l.*"
                + FROM
                + where.sql
                + " order by "
                + orderBy
                + ", l.id limit :limit offset :offset",
            AuditLog.class);
    where.bind(query);
    query.setParameter("limit", limit);
    query.setParameter("offset", offset);
    return query.getResultList();
  }

  public long count(Criteria criteria) {
    Where where = where(criteria, null);
    Query query = entityManager.createNativeQuery("select count(*)" + FROM + where.sql);
    where.bind(query);
    return ((Number) query.getSingleResult()).longValue();
  }

  /** Alanın değerleri ve adetleri, adede göre; {@code search} değerde (küçük harf) aranır. */
  public List<FacetRow> facet(FacetField field, Criteria criteria, String search, int limit) {
    Where where = where(criteria, field);
    String sql = where.sql + " and " + field.column + " is not null";
    if (search != null && !search.isBlank()) {
      sql += " and lower(" + field.column + ") like :facetSearch";
      where.params.put("facetSearch", "%" + search.trim().toLowerCase() + "%");
    }
    Query query =
        entityManager.createNativeQuery(
            "select "
                + field.column
                + ", count(*)"
                + FROM
                + sql
                + " group by "
                + field.column
                + " order by count(*) desc, "
                + field.column
                + " limit :limit");
    where.bind(query);
    query.setParameter("limit", limit);
    List<FacetRow> rows = new ArrayList<>();
    for (Object row : query.getResultList()) {
      Object[] columns = (Object[]) row;
      rows.add(new FacetRow(columns[0].toString(), ((Number) columns[1]).longValue()));
    }
    return rows;
  }

  private static Where where(Criteria criteria, FacetField skip) {
    StringBuilder sql = new StringBuilder("1 = 1");
    Map<String, Object> params = new HashMap<>();
    if (criteria.scope() != null) {
      if (criteria.scope().isEmpty()) {
        sql.append(" and 1 = 0");
      } else {
        sql.append(
            " and exists (select 1 from user_branch ub"
                + " where ub.user_id = l.actor_id and ub.branch_id in (:scope))");
        params.put("scope", criteria.scope());
      }
    }
    if (skip != FacetField.EVENT_TYPE && present(criteria.eventTypes())) {
      sql.append(" and l.event_type in (:eventTypes)");
      params.put("eventTypes", criteria.eventTypes());
    }
    if (skip != FacetField.ACTOR && present(criteria.actors())) {
      sql.append(" and l.actor_email in (:actors)");
      params.put("actors", criteria.actors());
    }
    if (criteria.from() != null) {
      sql.append(" and l.created_at >= :from");
      params.put("from", criteria.from());
    }
    if (criteria.to() != null) {
      sql.append(" and l.created_at < :to");
      params.put("to", criteria.to());
    }
    if (criteria.search() != null && !criteria.search().isBlank()) {
      sql.append(
          " and (lower(l.event_type) like :search"
              + " or lower(coalesce(l.actor_email, '')) like :search"
              + " or lower(coalesce(l.target, '')) like :search"
              + " or lower(coalesce(l.details, '')) like :search)");
      params.put("search", "%" + criteria.search() + "%");
    }
    return new Where(sql.toString(), params);
  }

  private static boolean present(Collection<?> values) {
    return values != null && !values.isEmpty();
  }

  private record Where(String sql, Map<String, Object> params) {
    void bind(Query query) {
      params.forEach(query::setParameter);
    }
  }
}
