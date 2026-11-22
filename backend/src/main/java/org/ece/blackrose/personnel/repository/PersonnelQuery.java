package org.ece.blackrose.personnel.repository;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Personel listesinin süzgeçli sayfa ve süzgeç adedi sorguları (P5-B4). SQL sabit parçalardan
 * kurulur, her değer bağlı parametredir; sıralama ifadesi çağıranın beyaz listesinden. Adet kendi
 * alanı hariç diğer süzgeçlerle sayılır (kaskad). Kapsam kartın iş yeridir.
 */
@Repository
public class PersonnelQuery {

  /** Görevi boş kartların süzgeç değeri. */
  public static final String NO_POSITION = "-";

  /** Süzgeç alanları; {@code key} uçta ve yanıtta kullanılan ad. */
  public enum FacetField {
    COMPANY("company", "cast(p.company_id as varchar)", "c.short_name"),
    BRANCH("branch", "cast(p.branch_id as varchar)", "b.name"),
    POSITION("position", "coalesce(p.position, '-')", "coalesce(p.position, '-')"),
    STATUS("status", "p.status", "p.status"),
    DRIVER(
        "driver",
        "case when p.driver_id is null then 'false' else 'true' end",
        "case when p.driver_id is null then 'false' else 'true' end");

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
   * Ölçütler. {@code scope} null = tüm iş yerleri. {@code search} küçük harfli; {@code
   * nationalIdHash} dolu ise T.C. no eşleşmesi de aranır. Boş küme/null = süzgeç yok.
   */
  @Schema(name = "PersonnelQueryCriteria")
  public record Criteria(
      Collection<UUID> scope,
      String search,
      String nationalIdHash,
      Collection<UUID> companyIds,
      Collection<UUID> branchIds,
      Collection<String> positions,
      Collection<String> statuses,
      Boolean driver) {}

  @Schema(name = "PersonnelFacetRow")
  public record FacetRow(String value, String label, long count) {}

  private static final String FROM =
      " from personnel p join company c on c.id = p.company_id"
          + " join branch b on b.id = p.branch_id where ";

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
    return query.getResultList().stream().map(PersonnelQuery::uuid).toList();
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
              columns[0].toString(), columns[1].toString(), ((Number) columns[2]).longValue()));
    }
    return rows;
  }

  private static Where where(Criteria criteria, FacetField skip) {
    StringBuilder sql = new StringBuilder("p.deleted = false");
    Map<String, Object> params = new HashMap<>();
    if (criteria.scope() != null) {
      sql.append(" and p.branch_id in (:scope)");
      params.put("scope", criteria.scope().isEmpty() ? List.of(new UUID(0, 0)) : criteria.scope());
    }
    if (criteria.search() != null && !criteria.search().isBlank()) {
      sql.append(
          " and (lower(p.full_name) like :search or lower(coalesce(p.position, '')) like :search");
      params.put("search", "%" + criteria.search() + "%");
      if (criteria.nationalIdHash() != null) {
        sql.append(" or p.national_id_hash = :nationalIdHash");
        params.put("nationalIdHash", criteria.nationalIdHash());
      }
      sql.append(")");
    }
    if (skip != FacetField.COMPANY && present(criteria.companyIds())) {
      sql.append(" and p.company_id in (:companies)");
      params.put("companies", criteria.companyIds());
    }
    if (skip != FacetField.BRANCH && present(criteria.branchIds())) {
      sql.append(" and p.branch_id in (:branches)");
      params.put("branches", criteria.branchIds());
    }
    if (skip != FacetField.POSITION && present(criteria.positions())) {
      sql.append(" and coalesce(p.position, '-') in (:positions)");
      params.put("positions", criteria.positions());
    }
    if (skip != FacetField.STATUS && present(criteria.statuses())) {
      sql.append(" and p.status in (:statuses)");
      params.put("statuses", criteria.statuses());
    }
    if (skip != FacetField.DRIVER && criteria.driver() != null) {
      sql.append(criteria.driver() ? " and p.driver_id is not null" : " and p.driver_id is null");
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
