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
 * "Müşteriden tahsil edilecekler" (DA-1 1.40, P4-B2b; P4b-B4'ten beri paylardan): faturalanmamış
 * müşteri payları. Sefere bağlanan araç masrafı yalnız sefer gideri olarak bir kez görünür. SQL
 * sabit parçalardan kurulur, her değer bağlı parametredir; sıralama çağıranın beyaz listesinden.
 * Adet kendi alanı hariç diğer süzgeçlerle sayılır (kaskad).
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
      String shipmentCurrency,
      UUID shareId) {}

  public record FacetRow(String value, String label, long count) {}

  public record Total(String currency, BigDecimal amount, BigDecimal tlAmount, long count) {}

  /**
   * Açık müşteri payları (P4b-B4). Pay sefere sefer gideri ya da sefere bağlı araç masrafı
   * üzerinden bağlanır; o zaman satır sefer gideri olarak (kimlik = sefer gideri) görünür. Kaynak
   * canlı olmalı (sefer gideri ters çevrilmemiş, araç masrafı silinmemiş, sürücü masrafı onaylı,
   * 12.8 masrafı yazılmış); iptal edilen sefer faturalanmaz, listeden düşer.
   */
  private static final String ITEMS =
      """
       from (
        select case when vtc.id is not null then vtc.id else cs.source_id end as id,
               case when vtc.id is not null then 'TRIP_COST' else cs.source_type end as source,
               coalesce(tc.shipment_id, vtc.shipment_id) as shipment_id,
               s.number as shipment_number, s.status as shipment_status,
               s.account_id as shipment_account_id, s.currency as shipment_currency,
               cs.account_id, cs.branch_id, s.branch_id as shipment_branch_id,
               coalesce(ve.vehicle_id, l.vehicle_id, de.vehicle_id, e.vehicle_id) as vehicle_id,
               coalesce(tc.kind, vtc.kind, ve.kind, de.kind, 'OTHER') as kind,
               coalesce(tc.description, vtc.description, ve.description, de.description,
                        e.description) as description,
               cs.amount, cs.currency, cs.tl_amount,
               coalesce(tc.cost_date, ve.expense_date, de.expense_date, e.invoice_date,
                        cs.share_date) as paid_on,
               cs.id as share_id
        from cost_share cs
        left join trip_cost tc on cs.source_type = 'TRIP_COST' and tc.id = cs.source_id
        left join vehicle_expense ve on cs.source_type = 'VEHICLE_EXPENSE' and ve.id = cs.source_id
        left join trip_cost vtc on vtc.vehicle_expense_id = ve.id and vtc.deleted = false
        left join driver_expense de on cs.source_type = 'DRIVER_EXPENSE' and de.id = cs.source_id
        left join expense e on cs.source_type = 'EXPENSE' and e.id = cs.source_id
        left join shipment_leg l on l.id = coalesce(tc.leg_id, vtc.leg_id)
        left join shipment s on s.id = coalesce(tc.shipment_id, vtc.shipment_id)
        where cs.deleted = false and cs.party = 'CUSTOMER' and cs.status = 'OPEN'
          and (cs.source_type <> 'TRIP_COST' or (tc.deleted = false and tc.status <> 'REVERSED'))
          and (cs.source_type <> 'VEHICLE_EXPENSE' or ve.deleted = false)
          and (cs.source_type <> 'DRIVER_EXPENSE'
               or (de.deleted = false and de.status = 'APPROVED'))
          and (cs.source_type <> 'EXPENSE' or (e.deleted = false and e.status = 'POSTED'))
          and (s.id is null or s.status <> 'CANCELLED')
      ) r
      left join account a on a.id = r.account_id
      left join branch b on b.id = r.branch_id
      left join vehicle v on v.id = r.vehicle_id
      where\s""";

  private static final String ROW_COLUMNS =
      "select r.id, r.source, r.shipment_id, r.shipment_number, r.shipment_status,"
          + " r.account_id, a.name, r.branch_id, b.name, r.vehicle_id, v.plate, r.kind,"
          + " r.description, r.amount, r.currency, r.tl_amount, r.paid_on,"
          + " r.shipment_account_id, r.shipment_currency, r.share_id";

  @PersistenceContext private EntityManager entityManager;

  public List<Row> rows(Criteria criteria, String orderBy, int limit, long offset) {
    Where where = where(criteria, null);
    Query query =
        entityManager.createNativeQuery(
            ROW_COLUMNS
                + ITEMS
                + where.sql
                + " order by "
                + orderBy
                + ", r.id limit :limit offset :offset");
    where.bind(query);
    query.setParameter("limit", limit);
    query.setParameter("offset", offset);
    return toRows(query);
  }

  /** Verilen açık payların satırları (P6-B1 toplu fatura); kapsam süzgeci yok. */
  public List<Row> rowsOfShares(Collection<UUID> shareIds) {
    if (shareIds.isEmpty()) {
      return List.of();
    }
    Query query = entityManager.createNativeQuery(ROW_COLUMNS + ITEMS + "r.share_id in (:shares)");
    query.setParameter("shares", shareIds);
    return toRows(query);
  }

  private static List<Row> toRows(Query query) {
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
              c[18] == null ? null : c[18].toString().trim(),
              uuid(c[19])));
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
      // Sefere bağlı pay seferin iş yerini görene de görünür (masraf başka iş yerinde girilmiş
      // olabilir; fatura diyaloğu seferin kapsamındadır).
      sql.append(" and (r.branch_id in (:scope) or r.shipment_branch_id in (:scope))");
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
