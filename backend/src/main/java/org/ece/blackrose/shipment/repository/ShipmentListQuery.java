package org.ece.blackrose.shipment.repository;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.shipment.domain.ShipmentTypes.Ownership;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentSource;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StatusGroup;
import org.springframework.stereotype.Repository;

/**
 * Sefer listesinin süzgeçli sayfa ve süzgeç adedi sorguları (DA-1 1.14). SQL yalnız sabit
 * parçalardan kurulur; her değer bağlı parametredir, sıralama sütunu çağıranın beyaz listesinden
 * gelir. Süzgeç adedi kendi alanı hariç diğer etkin süzgeçlerle sayılır (kaskad).
 */
@Repository
public class ShipmentListQuery {

  /** Süzgeç alanları; {@code key} uçta ve yanıtta kullanılan addır. */
  public enum FacetField {
    STATUS_GROUP("statusGroup"),
    ACCOUNT("account"),
    PLATE("plate"),
    DRIVER("driver"),
    BRANCH("branch"),
    OWNERSHIP("ownership"),
    SOURCE("source");

    private final String key;

    FacetField(String key) {
      this.key = key;
    }

    public String key() {
      return key;
    }

    public static FacetField ofKey(String key) {
      return Arrays.stream(values()).filter(f -> f.key.equals(key)).findFirst().orElse(null);
    }
  }

  /**
   * Liste ölçütleri. Boş küme/null = o süzgeç yok. {@code scope} kullanıcının iş yeri kapsamıdır
   * (her sorguya uygulanır); {@code branchIds} kullanıcının seçtiği iş yerleridir (kapsam içinde
   * doğrulanmış). {@code search} küçük harfli, {@code to} hariç üst sınırdır.
   */
  @Schema(name = "ShipmentListCriteria")
  public record Criteria(
      BranchFilter scope,
      ShipmentStatus status,
      Set<StatusGroup> statusGroups,
      String search,
      Collection<UUID> accountIds,
      Collection<UUID> vehicleIds,
      Collection<UUID> driverIds,
      Collection<UUID> branchIds,
      Instant from,
      Instant to,
      Set<Ownership> ownership,
      Set<ShipmentSource> sources) {}

  /** Süzgeç değeri: kimlik ya da enum adı, okunur etiket ve sefer adedi. */
  public record FacetRow(String value, String label, long count) {}

  private static final String LEG_EXISTS =
      "exists (select 1 from shipment_leg l where l.shipment_id = s.id and l.deleted = false and ";
  private static final String CARRIER_LEG = LEG_EXISTS + "l.carrier_account_id is not null)";

  @PersistenceContext private EntityManager entityManager;

  /** Sayfadaki sefer kimlikleri, verilen sırada ({@code orderBy} beyaz listeden). */
  public List<UUID> ids(Criteria criteria, String orderBy, int limit, long offset) {
    Where where = where(criteria, null);
    Query query =
        entityManager.createNativeQuery(
            "select s.id from shipment s where "
                + where.sql
                + " order by "
                + orderBy
                + ", s.id limit :limit offset :offset");
    where.bind(query);
    query.setParameter("limit", limit);
    query.setParameter("offset", offset);
    return query.getResultList().stream().map(ShipmentListQuery::uuid).toList();
  }

  public long count(Criteria criteria) {
    Where where = where(criteria, null);
    Query query =
        entityManager.createNativeQuery("select count(*) from shipment s where " + where.sql);
    where.bind(query);
    return ((Number) query.getSingleResult()).longValue();
  }

  /**
   * Bir alanın değerleri ve adetleri; {@code search} kimlikli alanlarda etikete uygulanır (plaka
   * için boşluksuz büyük harf, diğerlerinde küçük harf). En çok {@code limit} değer, adede göre.
   */
  public List<FacetRow> facet(FacetField field, Criteria criteria, String search, int limit) {
    Where where = where(criteria, field);
    return switch (field) {
      case STATUS_GROUP -> statusGroups(where);
      case OWNERSHIP ->
          counted(
              where,
              new LinkedHashMap<>(
                  Map.of(
                      Ownership.OWN.name(),
                      "not " + CARRIER_LEG,
                      Ownership.SUBCONTRACTED.name(),
                      CARRIER_LEG)),
              Map.of(Ownership.OWN.name(), "Özmal", Ownership.SUBCONTRACTED.name(), "Taşeron"));
      case SOURCE ->
          counted(
              where,
              new LinkedHashMap<>(
                  Map.of(
                      ShipmentSource.QUOTE.name(), "s.quote_id is not null",
                      ShipmentSource.MANUAL.name(), "s.quote_id is null")),
              Map.of(
                  ShipmentSource.QUOTE.name(), "Tekliften", ShipmentSource.MANUAL.name(), "Elle"));
      case ACCOUNT ->
          grouped(
              where,
              "a.id, a.name, count(*)",
              " join account a on a.id = s.account_id",
              "lower(a.name)",
              "a.id, a.name",
              "a.name",
              search,
              limit);
      case BRANCH ->
          grouped(
              where,
              "b.id, b.name, count(*)",
              " join branch b on b.id = s.branch_id",
              "lower(b.name)",
              "b.id, b.name",
              "b.name",
              search,
              limit);
      case PLATE ->
          grouped(
              where,
              "v.id, v.plate, count(distinct s.id)",
              " join shipment_leg l on l.shipment_id = s.id and l.deleted = false"
                  + " join vehicle v on v.id = l.vehicle_id or v.id = l.trailer_id",
              "v.plate",
              "v.id, v.plate",
              "v.plate",
              search,
              limit);
      case DRIVER ->
          grouped(
              where,
              "d.id, d.full_name, count(distinct s.id)",
              " join shipment_leg l on l.shipment_id = s.id and l.deleted = false"
                  + " join driver d on d.id = l.driver_id",
              "lower(d.full_name)",
              "d.id, d.full_name",
              "d.full_name",
              search,
              limit);
    };
  }

  private List<FacetRow> statusGroups(Where where) {
    Map<String, String> conditions = new LinkedHashMap<>();
    for (StatusGroup group : StatusGroup.values()) {
      String param = "g_" + group.name().toLowerCase(java.util.Locale.ROOT);
      conditions.put(group.name(), "s.status in (:" + param + ")");
      where.params.put(param, names(group.statuses()));
    }
    return counted(
        where,
        conditions,
        Map.of(
            StatusGroup.PLANNED.name(), "Planlandı",
            StatusGroup.IN_TRANSIT.name(), "Yolda",
            StatusGroup.NOT_DELIVERED.name(), "Teslim edilmedi",
            StatusGroup.DELIVERED.name(), "Teslim edildi",
            StatusGroup.CANCELLED.name(), "İptal"));
  }

  /** Sabit değerli alan: her değer için {@code count(*) filter (where ...)} tek sorguda. */
  private List<FacetRow> counted(
      Where where, Map<String, String> conditions, Map<String, String> labels) {
    StringBuilder select = new StringBuilder("select ");
    List<String> keys = new ArrayList<>(conditions.keySet());
    for (int i = 0; i < keys.size(); i++) {
      select.append(i == 0 ? "" : ", ").append("count(*) filter (where ");
      select.append(conditions.get(keys.get(i))).append(')');
    }
    Query query = entityManager.createNativeQuery(select + " from shipment s where " + where.sql);
    where.bind(query);
    Object result = query.getSingleResult();
    Object[] counts = result instanceof Object[] array ? array : new Object[] {result};
    List<FacetRow> rows = new ArrayList<>();
    for (int i = 0; i < keys.size(); i++) {
      rows.add(
          new FacetRow(keys.get(i), labels.get(keys.get(i)), ((Number) counts[i]).longValue()));
    }
    return rows;
  }

  @SuppressWarnings("java:S107")
  private List<FacetRow> grouped(
      Where where,
      String select,
      String joins,
      String searchColumn,
      String groupBy,
      String label,
      String search,
      int limit) {
    String sql = "select " + select + " from shipment s" + joins + " where " + where.sql;
    if (search != null && !search.isEmpty()) {
      // Harf dönüşümü veritabanında: sütun lower() ise aranan değer de aynı işlevden geçer.
      String pattern = searchColumn.startsWith("lower(") ? "lower(:facetSearch)" : ":facetSearch";
      sql += " and " + searchColumn + " like " + pattern + " escape '\\'";
      where.params.put("facetSearch", "%" + escapeLike(search) + "%");
    }
    sql += " group by " + groupBy + " order by 3 desc, " + label + " limit :facetLimit";
    Query query = entityManager.createNativeQuery(sql);
    where.bind(query);
    query.setParameter("facetLimit", limit);
    List<FacetRow> rows = new ArrayList<>();
    for (Object row : query.getResultList()) {
      Object[] columns = (Object[]) row;
      rows.add(
          new FacetRow(
              uuid(columns[0]).toString(), (String) columns[1], ((Number) columns[2]).longValue()));
    }
    return rows;
  }

  /** Ölçütlerin WHERE parçası; {@code except} alanının kendi süzgeci atlanır (kaskad adet). */
  private static Where where(Criteria c, FacetField except) {
    Where w = new Where();
    w.add("s.deleted = false");
    BranchFilter scope = c.scope();
    if (!scope.allBranches()) {
      w.add("s.branch_id in (:scopeBranches)", "scopeBranches", scope.branchIds());
    }
    if (except != FacetField.STATUS_GROUP) {
      if (c.status() != null) {
        w.add("s.status = :status", "status", c.status().name());
      }
      if (!isEmpty(c.statusGroups())) {
        Set<ShipmentStatus> statuses = EnumSet.noneOf(ShipmentStatus.class);
        c.statusGroups().forEach(group -> statuses.addAll(group.statuses()));
        w.add("s.status in (:groupStatuses)", "groupStatuses", names(statuses));
      }
    }
    if (c.search() != null && !c.search().isEmpty()) {
      w.add(
          "(lower(s.number) like :search escape '\\' or lower(s.origin) like :search escape '\\'"
              + " or lower(s.destination) like :search escape '\\')",
          "search",
          "%" + escapeLike(c.search()) + "%");
    }
    if (except != FacetField.ACCOUNT && !isEmpty(c.accountIds())) {
      w.add("s.account_id in (:accountIds)", "accountIds", List.copyOf(c.accountIds()));
    }
    if (except != FacetField.PLATE && !isEmpty(c.vehicleIds())) {
      w.add(
          LEG_EXISTS + "(l.vehicle_id in (:vehicleIds) or l.trailer_id in (:vehicleIds)))",
          "vehicleIds",
          List.copyOf(c.vehicleIds()));
    }
    if (except != FacetField.DRIVER && !isEmpty(c.driverIds())) {
      w.add(LEG_EXISTS + "l.driver_id in (:driverIds))", "driverIds", List.copyOf(c.driverIds()));
    }
    if (except != FacetField.BRANCH && !isEmpty(c.branchIds())) {
      w.add("s.branch_id in (:branchIds)", "branchIds", List.copyOf(c.branchIds()));
    }
    if (c.from() != null) {
      w.add("s.planned_pickup >= :fromAt", "fromAt", c.from());
    }
    if (c.to() != null) {
      w.add("s.planned_pickup < :toAt", "toAt", c.to());
    }
    if (except != FacetField.OWNERSHIP && single(c.ownership())) {
      w.add(c.ownership().contains(Ownership.OWN) ? "not " + CARRIER_LEG : CARRIER_LEG);
    }
    if (except != FacetField.SOURCE && single(c.sources())) {
      w.add(
          c.sources().contains(ShipmentSource.QUOTE)
              ? "s.quote_id is not null"
              : "s.quote_id is null");
    }
    return w;
  }

  private static boolean isEmpty(Collection<?> values) {
    return values == null || values.isEmpty();
  }

  /** İki değerli alanda her iki değer seçiliyse süzgeç yoktur. */
  private static boolean single(Collection<?> values) {
    return values != null && values.size() == 1;
  }

  private static List<String> names(Collection<ShipmentStatus> statuses) {
    return statuses.stream().map(Enum::name).toList();
  }

  static String escapeLike(String value) {
    return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }

  private static UUID uuid(Object value) {
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }

  private static final class Where {
    private final StringBuilder sql = new StringBuilder();
    private final Map<String, Object> params = new HashMap<>();

    void add(String clause) {
      if (!sql.isEmpty()) {
        sql.append(" and ");
      }
      sql.append(clause);
    }

    void add(String clause, String name, Object value) {
      add(clause);
      params.put(name, value);
    }

    void bind(Query query) {
      params.forEach(query::setParameter);
    }
  }
}
