package org.ece.blackrose.driverapp.repository;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Sürücü masrafı inceleme listesinin süzgeçli sayfa ve süzgeç adedi sorguları (P4b-B3). SQL sabit
 * parçalardan kurulur, her değer bağlı parametredir; sıralama ifadesi çağıranın beyaz listesinden.
 * Adet kendi alanı hariç diğer süzgeçlerle sayılır (kaskad). Kapsam masrafın iş yeridir (seferin,
 * ya da sefersizse sürücünün iş yeri).
 */
@Repository
public class DriverExpenseQuery {

  /** Süzgeç alanları; {@code key} uçta ve yanıtta kullanılan ad. */
  public enum FacetField {
    STATUS("status", "e.status", "e.status"),
    DRIVER("driver", "cast(e.driver_id as varchar)", "d.full_name"),
    KIND("kind", "e.kind", "e.kind"),
    BRANCH("branch", "cast(e.branch_id as varchar)", "b.name");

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
   * Ölçütler. {@code scope} null = tüm iş yerleri. {@code search} küçük harfli. {@code from}/{@code
   * to}: masraf tarihi (ikisi dahil). Boş küme/null = süzgeç yok.
   */
  @Schema(name = "DriverExpenseQueryCriteria")
  public record Criteria(
      Collection<UUID> scope,
      String search,
      Collection<String> statuses,
      Collection<UUID> driverIds,
      Collection<UUID> shipmentIds,
      Collection<String> kinds,
      Collection<UUID> branchIds,
      LocalDate from,
      LocalDate to) {}

  @Schema(name = "DriverExpenseFacetRow")
  public record FacetRow(String value, String label, long count) {}

  private static final String FROM =
      " from driver_expense e join driver d on d.id = e.driver_id"
          + " join branch b on b.id = e.branch_id"
          + " left join shipment s on s.id = e.shipment_id where ";

  @PersistenceContext private EntityManager entityManager;

  public List<UUID> ids(Criteria criteria, String orderBy, int limit, long offset) {
    Where where = where(criteria, null);
    Query query =
        entityManager.createNativeQuery(
            "select e.id"
                + FROM
                + where.sql
                + " order by "
                + orderBy
                + ", e.id limit :limit offset :offset");
    where.bind(query);
    query.setParameter("limit", limit);
    query.setParameter("offset", offset);
    return query.getResultList().stream().map(DriverExpenseQuery::uuid).toList();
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
      where.params.put("facetSearch", "%" + search.trim().toLowerCase(Locale.ROOT) + "%");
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

  private static Where where(Criteria criteria, FacetField skip) {
    StringBuilder sql = new StringBuilder("e.deleted = false");
    Map<String, Object> params = new HashMap<>();
    if (criteria.scope() != null) {
      sql.append(" and e.branch_id in (:scope)");
      params.put("scope", criteria.scope().isEmpty() ? List.of(new UUID(0, 0)) : criteria.scope());
    }
    if (criteria.search() != null && !criteria.search().isBlank()) {
      sql.append(
          " and (lower(d.full_name) like :search or lower(coalesce(d.code, '')) like :search"
              + " or lower(coalesce(e.description, '')) like :search"
              + " or lower(coalesce(e.receipt_no, '')) like :search"
              + " or lower(coalesce(s.number, '')) like :search)");
      params.put("search", "%" + criteria.search() + "%");
    }
    if (skip != FacetField.STATUS && present(criteria.statuses())) {
      sql.append(" and e.status in (:statuses)");
      params.put("statuses", criteria.statuses());
    }
    if (skip != FacetField.DRIVER && present(criteria.driverIds())) {
      sql.append(" and e.driver_id in (:drivers)");
      params.put("drivers", criteria.driverIds());
    }
    if (present(criteria.shipmentIds())) {
      sql.append(" and e.shipment_id in (:shipments)");
      params.put("shipments", criteria.shipmentIds());
    }
    if (skip != FacetField.KIND && present(criteria.kinds())) {
      sql.append(" and e.kind in (:kinds)");
      params.put("kinds", criteria.kinds());
    }
    if (skip != FacetField.BRANCH && present(criteria.branchIds())) {
      sql.append(" and e.branch_id in (:branches)");
      params.put("branches", criteria.branchIds());
    }
    if (criteria.from() != null) {
      sql.append(" and e.expense_date >= :from");
      params.put("from", criteria.from());
    }
    if (criteria.to() != null) {
      sql.append(" and e.expense_date <= :to");
      params.put("to", criteria.to());
    }
    return new Where(sql.toString(), params);
  }

  private static boolean present(Collection<?> values) {
    return values != null && !values.isEmpty();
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
