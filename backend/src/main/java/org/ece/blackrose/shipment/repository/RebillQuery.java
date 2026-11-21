package org.ece.blackrose.shipment.repository;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.sql.Date;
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
 * "Müşteriden tahsil edilecekler" (DA-1 1.40, P4-B2b): faturalanmamış, müşteriye yansıtılacak
 * giderler. Kaynaklar: sefer gideri (geçerli bir fatura kaleminde olmayan, seferi iptal edilmemiş;
 * araç masrafına bağlıysa masraf silinmemiş olmalı) ve sefere bağlanmamış araç masrafı — sefere
 * bağlanan araç masrafı yalnız sefer gideri olarak bir kez görünür. SQL sabit parçalardan kurulur,
 * her değer bağlı parametredir; sıralama çağıranın beyaz listesinden. Adet kendi alanı hariç diğer
 * süzgeçlerle sayılır (kaskad).
 */
@Repository
public class RebillQuery {

  /** Süzgeç alanları; {@code key} uçta ve yanıtta kullanılan ad. */
  public enum FacetField {
    ACCOUNT("account", "cast(r.account_id as varchar)", "a.name"),
    BRANCH("branch", "cast(r.branch_id as varchar)", "b.name"),
    VEHICLE("vehicle", "cast(r.vehicle_id as varchar)", "v.plate");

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
   * Ölçütler. {@code scope} null = tüm iş yerleri. {@code search} küçük harfli. Boş küme/null =
   * süzgeç yok.
   */
  @Schema(name = "RebillQueryCriteria")
  public record Criteria(
      Collection<UUID> scope,
      String search,
      Collection<UUID> accountIds,
      Collection<UUID> branchIds,
      Collection<UUID> vehicleIds,
      UUID shipmentId) {}

  /** Liste satırı (ham). */
  public record Row(
      UUID id,
      String source,
      UUID shipmentId,
      String shipmentNumber,
      String shipmentStatus,
      UUID accountId,
      String accountName,
      UUID branchId,
      String branchName,
      UUID vehicleId,
      String plate,
      String kind,
      String description,
      BigDecimal amount,
      String currency,
      BigDecimal tlAmount,
      LocalDate paidOn,
      UUID shipmentAccountId,
      String shipmentCurrency) {}

  public record FacetRow(String value, String label, long count) {}

  public record Total(String currency, BigDecimal amount, BigDecimal tlAmount, long count) {}

  private static final String ITEMS =
      """
       from (
        select tc.id, 'TRIP_COST' as source, tc.shipment_id, s.number as shipment_number,
               s.status as shipment_status, s.account_id as shipment_account_id,
               s.currency as shipment_currency, tc.rebill_account_id as account_id,
               s.branch_id, coalesce(ve.vehicle_id, l.vehicle_id) as vehicle_id,
               tc.kind, tc.description, tc.amount, tc.currency, tc.tl_amount,
               coalesce(tc.cost_date, ve.expense_date, cast(tc.created_at as date)) as paid_on
        from trip_cost tc
        join shipment s on s.id = tc.shipment_id
        left join shipment_leg l on l.id = tc.leg_id
        left join vehicle_expense ve on ve.id = tc.vehicle_expense_id
        where tc.deleted = false and tc.rebill = 'CUSTOMER' and tc.status <> 'REVERSED'
          and s.status <> 'CANCELLED'
          and (tc.vehicle_expense_id is null or ve.deleted = false)
          and not exists (select 1 from freight_invoice_line fl
                          where fl.trip_cost_id = tc.id and fl.deleted = false)
        union all
        select ve.id, 'VEHICLE_EXPENSE', null, null, null, null, null, ve.rebill_account_id,
               ve.branch_id, ve.vehicle_id, ve.kind, ve.description, ve.amount, ve.currency,
               ve.tl_amount, ve.expense_date
        from vehicle_expense ve
        where ve.deleted = false and ve.rebill = 'CUSTOMER'
          and not exists (select 1 from trip_cost t
                          where t.vehicle_expense_id = ve.id and t.deleted = false)
      ) r
      left join account a on a.id = r.account_id
      left join branch b on b.id = r.branch_id
      left join vehicle v on v.id = r.vehicle_id
      where\s""";

  @PersistenceContext private EntityManager entityManager;

  public List<Row> rows(Criteria criteria, String orderBy, int limit, long offset) {
    Where where = where(criteria, null);
    Query query =
        entityManager.createNativeQuery(
            "select r.id, r.source, r.shipment_id, r.shipment_number, r.shipment_status,"
                + " r.account_id, a.name, r.branch_id, b.name, r.vehicle_id, v.plate, r.kind,"
                + " r.description, r.amount, r.currency, r.tl_amount, r.paid_on,"
                + " r.shipment_account_id, r.shipment_currency"
                + ITEMS
                + where.sql
                + " order by "
                + orderBy
                + ", r.id limit :limit offset :offset");
    where.bind(query);
    query.setParameter("limit", limit);
    query.setParameter("offset", offset);
    List<Row> rows = new ArrayList<>();
    for (Object item : query.getResultList()) {
      Object[] c = (Object[]) item;
      rows.add(
          new Row(
              uuid(c[0]),
              (String) c[1],
              uuid(c[2]),
              (String) c[3],
              (String) c[4],
              uuid(c[5]),
              (String) c[6],
              uuid(c[7]),
              (String) c[8],
              uuid(c[9]),
              (String) c[10],
              (String) c[11],
              (String) c[12],
              (BigDecimal) c[13],
              c[14] == null ? null : c[14].toString().trim(),
              (BigDecimal) c[15],
              date(c[16]),
              uuid(c[17]),
              c[18] == null ? null : c[18].toString().trim()));
    }
    return rows;
  }

  public long count(Criteria criteria) {
    Where where = where(criteria, null);
    Query query = entityManager.createNativeQuery("select count(*)" + ITEMS + where.sql);
    where.bind(query);
    return ((Number) query.getSingleResult()).longValue();
  }

  /** Para birimi başına toplam ve adet. */
  public List<Total> totals(Criteria criteria) {
    Where where = where(criteria, null);
    Query query =
        entityManager.createNativeQuery(
            "select r.currency, sum(r.amount), sum(r.tl_amount), count(*)"
                + ITEMS
                + where.sql
                + " group by r.currency order by r.currency");
    where.bind(query);
    List<Total> totals = new ArrayList<>();
    for (Object item : query.getResultList()) {
      Object[] c = (Object[]) item;
      totals.add(
          new Total(
              c[0].toString().trim(),
              (BigDecimal) c[1],
              (BigDecimal) c[2],
              ((Number) c[3]).longValue()));
    }
    return totals;
  }

  /** Alanın değerleri ve adetleri, adede göre; {@code search} etikette (küçük harf) aranır. */
  public List<FacetRow> facet(FacetField field, Criteria criteria, String search, int limit) {
    Where where = where(criteria, field);
    String sql = where.sql + " and " + field.value + " is not null";
    if (search != null && !search.isBlank()) {
      sql += " and lower(" + field.label + ") like :facetSearch escape '\\'";
      where.params.put(
          "facetSearch", "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%");
    }
    Query query =
        entityManager.createNativeQuery(
            "select "
                + field.value
                + ", min("
                + field.label
                + "), count(*)"
                + ITEMS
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
    StringBuilder sql = new StringBuilder("1 = 1");
    Map<String, Object> params = new HashMap<>();
    if (criteria.scope() != null) {
      sql.append(" and r.branch_id in (:scope)");
      params.put("scope", nonEmpty(criteria.scope()));
    }
    if (criteria.search() != null && !criteria.search().isBlank()) {
      sql.append(
          " and (lower(coalesce(a.name, '')) like :search escape '\\'"
              + " or lower(coalesce(r.shipment_number, '')) like :search escape '\\'"
              + " or lower(coalesce(r.description, '')) like :search escape '\\'"
              + " or lower(coalesce(v.plate, '')) like :search escape '\\')");
      params.put("search", "%" + escapeLike(criteria.search()) + "%");
    }
    if (skip != FacetField.ACCOUNT && present(criteria.accountIds())) {
      sql.append(" and r.account_id in (:accounts)");
      params.put("accounts", criteria.accountIds());
    }
    if (skip != FacetField.BRANCH && present(criteria.branchIds())) {
      sql.append(" and r.branch_id in (:branches)");
      params.put("branches", criteria.branchIds());
    }
    if (skip != FacetField.VEHICLE && present(criteria.vehicleIds())) {
      sql.append(" and r.vehicle_id in (:vehicles)");
      params.put("vehicles", criteria.vehicleIds());
    }
    if (criteria.shipmentId() != null) {
      sql.append(" and r.shipment_id = :shipment");
      params.put("shipment", criteria.shipmentId());
    }
    return new Where(sql.toString(), params);
  }

  /** LIKE joker karakterleri (%, _) ve kaçış karakteri düz metin olarak aranır. */
  static String escapeLike(String value) {
    return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }

  private static boolean present(Collection<?> values) {
    return values != null && !values.isEmpty();
  }

  private static Collection<UUID> nonEmpty(Collection<UUID> values) {
    return values.isEmpty() ? List.of(new UUID(0, 0)) : values;
  }

  private static UUID uuid(Object value) {
    if (value == null) {
      return null;
    }
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }

  private static LocalDate date(Object value) {
    if (value == null) {
      return null;
    }
    if (value instanceof LocalDate local) {
      return local;
    }
    return value instanceof Date sql ? sql.toLocalDate() : LocalDate.parse(value.toString());
  }

  private record Where(String sql, Map<String, Object> params) {
    void bind(Query query) {
      params.forEach(query::setParameter);
    }
  }
}
