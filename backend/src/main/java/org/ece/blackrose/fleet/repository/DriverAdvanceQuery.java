package org.ece.blackrose.fleet.repository;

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
import org.springframework.stereotype.Repository;

/**
 * Avans talebi listesinin süzgeçli sayfa ve süzgeç adedi sorguları (P4b-B2a). SQL sabit parçalardan
 * kurulur, her değer bağlı parametredir; sıralama ifadesi çağıranın beyaz listesinden. Adet kendi
 * alanı hariç diğer süzgeçlerle sayılır (kaskad).
 */
@Repository
public class DriverAdvanceQuery {

  /** Süzgeç alanları; {@code key} uçta ve yanıtta kullanılan ad. */
  public enum FacetField {
    STATUS("status", "r.status", "r.status"),
    DRIVER("driver", "cast(r.driver_id as varchar)", "d.full_name"),
    BRANCH("branch", "cast(r.branch_id as varchar)", "b.name");

    private final String key;
    private final String value;
    private final String label;

    FacetField(String key, String value, String label) {
      this.key = key;
      this.value = value;
      this.label = label;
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
   * Ölçütler. {@code scope} null = tüm iş yerleri. {@code search} küçük harfli. {@code from} dahil,
   * {@code to} hariç talep anı. Boş küme/null = süzgeç yok.
   */
  @Schema(name = "DriverAdvanceQueryCriteria")
  public record Criteria(
      Collection<UUID> scope,
      String search,
      Collection<String> statuses,
      Collection<UUID> driverIds,
      Collection<UUID> branchIds,
      Instant from,
      Instant to) {}

  @Schema(name = "DriverAdvanceFacetRow")
  public record FacetRow(String value, String label, long count) {}

  private static final String FROM =
      " from driver_advance_request r join driver d on d.id = r.driver_id"
          + " join branch b on b.id = r.branch_id where ";

  @PersistenceContext private EntityManager entityManager;

  public List<UUID> ids(Criteria criteria, String orderBy, int limit, long offset) {
    Where where = where(criteria, null);
    Query query =
        entityManager.createNativeQuery(
            "select r.id"
                + FROM
                + where.sql
                + " order by "
                + orderBy
                + ", r.id limit :limit offset :offset");
    where.bind(query);
    query.setParameter("limit", limit);
    query.setParameter("offset", offset);
    return query.getResultList().stream().map(DriverAdvanceQuery::uuid).toList();
  }

  public long count(Criteria criteria) {
    Where where = where(criteria, null);
    Query query = entityManager.createNativeQuery("select count(*)" + FROM + where.sql);
    where.bind(query);
    return ((Number) query.getSingleResult()).longValue();
  }

  /** Alanın değerleri ve adetleri, adede göre; {@code search} etikette (küçük harf) aranır. */
  public List<FacetRow> facet(FacetField field, Criteria criteria, String search, int limit) {
    Where where = where(criteria, field);
    String sql = where.sql;
    if (search != null && !search.isBlank()) {
      sql += " and lower(" + field.label + ") like :facetSearch";
      where.params.put("facetSearch", "%" + search.trim().toLowerCase() + "%");
    }
    Query query =
        entityManager.createNativeQuery(
            "select "
                + field.value
                + ", min("
                + field.label
                + "), count(*)"
                + FROM
                + sql
                + " group by "
                + field.value
                + " order by count(*) desc, min("
                + field.label
                + ") limit :limit");
    where.bind(query);
    query.setParameter("limit", limit);
    List<FacetRow> rows = new ArrayList<>();
    for (Object row : query.getResultList()) {
      Object[] columns = (Object[]) row;
      rows.add(
          new FacetRow(
              columns[0].toString(),
              columns[1] == null ? columns[0].toString() : columns[1].toString(),
              ((Number) columns[2]).longValue()));
    }
    return rows;
  }

  /** Sefer numaraları (yanıtta gösterim). */
  public Map<UUID, String> shipmentNumbers(Collection<UUID> ids) {
    Map<UUID, String> result = new HashMap<>();
    if (ids.isEmpty()) {
      return result;
    }
    for (Object row :
        entityManager
            .createNativeQuery("select id, number from shipment where id in (:ids)")
            .setParameter("ids", ids)
            .getResultList()) {
      Object[] c = (Object[]) row;
      result.put(uuid(c[0]), (String) c[1]);
    }
    return result;
  }

  /** Seferin iş yeri; sefer yoksa ya da silinmişse boş. */
  public UUID shipmentBranch(UUID shipmentId) {
    List<?> rows =
        entityManager
            .createNativeQuery("select branch_id from shipment where id = :id and deleted = false")
            .setParameter("id", shipmentId)
            .getResultList();
    return rows.isEmpty() ? null : uuid(rows.get(0));
  }

  private static Where where(Criteria criteria, FacetField skip) {
    StringBuilder sql = new StringBuilder("r.deleted = false");
    Map<String, Object> params = new HashMap<>();
    if (criteria.scope() != null) {
      sql.append(" and r.branch_id in (:scope)");
      params.put("scope", nonEmpty(criteria.scope()));
    }
    if (criteria.search() != null && !criteria.search().isBlank()) {
      sql.append(
          " and (lower(r.request_no) like :search or lower(d.full_name) like :search"
              + " or lower(coalesce(d.code, '')) like :search"
              + " or lower(coalesce(r.reason, '')) like :search)");
      params.put("search", "%" + criteria.search() + "%");
    }
    if (skip != FacetField.STATUS && present(criteria.statuses())) {
      sql.append(" and r.status in (:statuses)");
      params.put("statuses", criteria.statuses());
    }
    if (skip != FacetField.DRIVER && present(criteria.driverIds())) {
      sql.append(" and r.driver_id in (:drivers)");
      params.put("drivers", criteria.driverIds());
    }
    if (skip != FacetField.BRANCH && present(criteria.branchIds())) {
      sql.append(" and r.branch_id in (:branches)");
      params.put("branches", criteria.branchIds());
    }
    if (criteria.from() != null) {
      sql.append(" and r.requested_at >= :from");
      params.put("from", criteria.from());
    }
    if (criteria.to() != null) {
      sql.append(" and r.requested_at < :to");
      params.put("to", criteria.to());
    }
    return new Where(sql.toString(), params);
  }

  private static boolean present(Collection<?> values) {
    return values != null && !values.isEmpty();
  }

  private static Collection<UUID> nonEmpty(Collection<UUID> values) {
    return values.isEmpty() ? List.of(new UUID(0, 0)) : values;
  }

  private static UUID uuid(Object value) {
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }

  private record Where(String sql, Map<String, Object> params) {
    void bind(Query query) {
      params.forEach(query::setParameter);
    }
  }
}
