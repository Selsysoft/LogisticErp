package org.ece.blackrose.personnel.salary;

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
 * Maaş tanımı listesi (P8-B1): personel kartları ve {@code asOf} gününde geçerli tanımları. SQL
 * sabit parçalardan kurulur, her değer bağlı parametredir; sıralama ifadesi çağıranın beyaz
 * listesinden. Adet kendi alanı hariç diğer süzgeçlerle sayılır (kaskad). Kapsam kartın iş yeridir.
 */
@Repository
public class SalaryDefinitionQuery {

  /** Süzgeç alanları; {@code key} uçta ve yanıtta kullanılan ad. */
  public enum FacetField {
    COMPANY("company", "cast(p.company_id as varchar)", "c.short_name"),
    BRANCH("branch", "cast(p.branch_id as varchar)", "b.name"),
    POSITION("position", "coalesce(p.position, '-')", "coalesce(p.position, '-')"),
    DEFINED(
        "defined",
        "case when s.id is null then 'false' else 'true' end",
        "case when s.id is null then 'false' else 'true' end");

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

  /** Ölçütler. {@code scope} null = tüm iş yerleri; boş küme/null süzgeç = süzgeç yok. */
  @Schema(name = "SalaryDefinitionQueryCriteria")
  public record Criteria(
      Collection<UUID> scope,
      String search,
      Collection<UUID> companyIds,
      Collection<UUID> branchIds,
      Collection<String> positions,
      Boolean defined,
      LocalDate asOf) {}

  /** Sayfa satırı: kart ve (varsa) geçerli tanım. */
  @Schema(name = "SalaryDefinitionQueryRow")
  public record Row(UUID personnelId, UUID definitionId) {}

  @Schema(name = "SalaryDefinitionFacetRow")
  public record FacetRow(String value, String label, long count) {}

  private static final String FROM =
      " from personnel p join company c on c.id = p.company_id"
          + " join branch b on b.id = p.branch_id"
          + " left join salary_definition s on s.personnel_id = p.id and s.deleted = false"
          + " and s.valid_from <= :asOf and (s.valid_to is null or s.valid_to >= :asOf)"
          + " where ";

  @PersistenceContext private EntityManager entityManager;

  public List<Row> rows(Criteria criteria, String orderBy, int limit, long offset) {
    Where where = where(criteria, null);
    Query query =
        entityManager.createNativeQuery(
            "select p.id, s.id as definition_id"
                + FROM
                + where.sql
                + " order by "
                + orderBy
                + ", p.id limit :limit offset :offset");
    where.bind(query);
    query.setParameter("limit", limit);
    query.setParameter("offset", offset);
    List<Row> rows = new ArrayList<>();
    for (Object row : query.getResultList()) {
      Object[] columns = (Object[]) row;
      rows.add(new Row(uuid(columns[0]), columns[1] == null ? null : uuid(columns[1])));
    }
    return rows;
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
    params.put("asOf", criteria.asOf());
    if (criteria.scope() != null) {
      sql.append(" and p.branch_id in (:scope)");
      params.put("scope", criteria.scope().isEmpty() ? List.of(new UUID(0, 0)) : criteria.scope());
    }
    if (criteria.search() != null && !criteria.search().isBlank()) {
      sql.append(
          " and (lower(p.full_name) like :search or lower(coalesce(p.position, '')) like :search)");
      params.put("search", "%" + criteria.search() + "%");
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
    if (skip != FacetField.DEFINED && criteria.defined() != null) {
      sql.append(criteria.defined() ? " and s.id is not null" : " and s.id is null");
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
