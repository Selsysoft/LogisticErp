package org.ece.blackrose.shipment.repository;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Nokta kartı listesinin süzgeçli sayfa ve süzgeç adedi sorguları (DA-1 1.18). SQL sabit
 * parçalardan kurulur, her değer bağlı parametredir; sıralama sütunu çağıranın beyaz listesinden.
 * Adet kendi alanı hariç diğer süzgeçlerle sayılır (kaskad).
 */
@Repository
public class LocationPointQuery {

  /** Süzgeç alanları; {@code key} uçta ve yanıtta kullanılan ad. */
  public enum FacetField {
    CITY("city", "p.city", "p.city"),
    ACCOUNT("account", "cast(p.account_id as varchar)", "a.name"),
    BRANCH("branch", "cast(p.branch_id as varchar)", "b.name");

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
   * Ölçütler. {@code scope} null = tüm iş yerleri; değilse iş yeri boş (ortak) ya da bu kümede olan
   * noktalar. {@code search} küçük harfli. Boş küme/null = süzgeç yok.
   */
  @Schema(name = "LocationPointQueryCriteria")
  public record Criteria(
      Collection<UUID> scope,
      String search,
      Collection<String> cities,
      Collection<UUID> accountIds,
      Collection<UUID> branchIds,
      Boolean active) {}

  public record FacetRow(String value, String label, long count) {}

  private static final String FROM =
      " from location_point p left join account a on a.id = p.account_id"
          + " left join branch b on b.id = p.branch_id where ";

  @PersistenceContext private EntityManager entityManager;

  public List<UUID> ids(Criteria criteria, String orderBy, int limit, long offset) {
    Where where = where(criteria, null);
    Query query =
        entityManager.createNativeQuery(
            "select p.id"
                + FROM
                + where.sql
                + " order by "
                + orderBy
                + ", p.id limit :limit offset :offset");
    where.bind(query);
    query.setParameter("limit", limit);
    query.setParameter("offset", offset);
    return query.getResultList().stream().map(LocationPointQuery::uuid).toList();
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
    String sql = where.sql + " and " + field.value + " is not null";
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

  private static Where where(Criteria criteria, FacetField skip) {
    StringBuilder sql = new StringBuilder("p.deleted = false");
    Map<String, Object> params = new HashMap<>();
    if (criteria.scope() != null) {
      sql.append(" and (p.branch_id is null or p.branch_id in (:scope))");
      params.put("scope", nonEmpty(criteria.scope()));
    }
    if (criteria.search() != null && !criteria.search().isBlank()) {
      sql.append(
          " and (lower(p.name) like :search or lower(coalesce(p.address, '')) like :search"
              + " or lower(coalesce(p.city, '')) like :search"
              + " or lower(coalesce(p.district, '')) like :search"
              + " or lower(coalesce(p.contact_name, '')) like :search"
              + " or lower(coalesce(a.name, '')) like :search)");
      params.put("search", "%" + criteria.search() + "%");
    }
    if (skip != FacetField.CITY && present(criteria.cities())) {
      sql.append(" and p.city in (:cities)");
      params.put("cities", criteria.cities());
    }
    if (skip != FacetField.ACCOUNT && present(criteria.accountIds())) {
      sql.append(" and p.account_id in (:accounts)");
      params.put("accounts", criteria.accountIds());
    }
    if (skip != FacetField.BRANCH && present(criteria.branchIds())) {
      sql.append(" and p.branch_id in (:branches)");
      params.put("branches", criteria.branchIds());
    }
    if (criteria.active() != null) {
      sql.append(" and p.active = :active");
      params.put("active", criteria.active());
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
