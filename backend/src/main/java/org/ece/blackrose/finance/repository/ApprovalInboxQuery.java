package org.ece.blackrose.finance.repository;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Birleşik onay kutusu sorgusu (P6-B5). Avans talebi, sürücü masrafı ve elle girilen ödeme planı
 * (ödeme talebi) ve risk limiti onayı (P3 K7) tek {@code union all} ile toplanır; durum kaynağın
 * kendi durumundan ve ödeme izinden (talimat, ilk onay, ödeme) türetilir. Türetilmiş plan satırları
 * ({@code manual = false}) ve iptaller kutuda yoktur. SQL sabit parçalardan kurulur, her değer
 * bağlı parametredir; sıralama ifadesi çağıranın beyaz listesinden. Süzgeç adedi kendi alanı hariç
 * diğer süzgeçlerle sayılır.
 */
@Repository
public class ApprovalInboxQuery {

  /** Süzgeç alanları; {@code key} uçta ve yanıtta kullanılan ad. */
  public enum FacetField {
    SOURCE_TYPE("sourceType", "x.source_type", "x.source_type"),
    STATUS("status", "x.status", "x.status"),
    BRANCH("branch", "cast(x.branch_id as varchar)", "b.name"),
    COMPANY("company", "cast(x.company_id as varchar)", "coalesce(c.short_name, c.title)");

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
  @Schema(name = "ApprovalInboxCriteria")
  public record Criteria(
      Collection<UUID> scope,
      String search,
      Collection<String> sourceTypes,
      Collection<String> statuses,
      Collection<UUID> branchIds,
      Collection<UUID> companyIds,
      Instant from,
      Instant to) {}

  /** Kutunun tek satırı (ham). */
  @Schema(name = "ApprovalInboxRow")
  public record Row(
      String sourceType,
      UUID sourceId,
      String referenceNo,
      UUID companyId,
      String companyName,
      UUID branchId,
      String branchName,
      Instant requestedAt,
      BigDecimal amount,
      String currency,
      String requesterName,
      String subjectName,
      String description,
      String status,
      UUID approverId,
      UUID payerId,
      UUID evidenceId) {}

  @Schema(name = "ApprovalInboxFacetRow")
  public record FacetRow(String value, String label, long count) {}

  private static final String ADVANCE =
      "select 'ADVANCE_REQUEST' as source_type, r.id as source_id, r.request_no as ref_no,"
          + " r.company_id, r.branch_id, r.requested_at, r.amount, r.currency,"
          + " coalesce(ru.full_name, d.full_name) as requester_name, d.full_name as subject_name,"
          + " r.reason as description,"
          + " case when r.status = 'PAID' then 'COMPLETED'"
          + " when r.status = 'REJECTED' then 'REJECTED'"
          + " when r.status = 'APPROVED' then"
          + " case when pe.instructed_at is not null then 'INSTRUCTED' else 'APPROVED' end"
          + " when r.status = 'SENT_TO_FINANCE' or pe.first_approved_at is not null"
          + " then 'AWAITING_APPROVAL' else 'PENDING' end as status,"
          + " case when r.status in ('APPROVED', 'PAID') then"
          + " case when pe.id is not null then pe.approved_by else r.decided_by_user_id end"
          + " end as approver_id,"
          + " case when r.status = 'PAID' then coalesce(pe.paid_by, r.paid_by_user_id) end"
          + " as payer_id, pe.id as evidence_id"
          + " from driver_advance_request r join driver d on d.id = r.driver_id"
          + " left join app_user ru on ru.id = r.requested_by_user_id"
          + " left join payment_evidence pe on pe.source_type = 'ADVANCE_REQUEST'"
          + " and pe.source_id = r.id and pe.deleted = false"
          + " where r.deleted = false and r.status <> 'CANCELLED'";

  private static final String EXPENSE =
      "select 'DRIVER_EXPENSE', e.id, e.receipt_no, e.company_id, e.branch_id, e.created_at,"
          + " e.amount, e.currency, coalesce(eu.full_name, d.full_name), d.full_name,"
          + " e.description,"
          + " case when e.status = 'REJECTED' then 'REJECTED'"
          + " when e.status = 'APPROVED' then"
          // Bağlı plan ödeme planı ekranından ödendiyse de tamamlanmıştır (çift ödeme yok).
          + " case when pe.paid_at is not null or ep.status = 'PAID' then 'COMPLETED'"
          + " when pe.instructed_at is not null then 'INSTRUCTED' else 'APPROVED' end"
          + " else 'AWAITING_APPROVAL' end,"
          // Eski masraf onay ucundan onaylananın onaycısı masrafı son güncelleyen kullanıcıdır.
          + " case when e.status = 'APPROVED' then coalesce(pe.approved_by, (select au.id from"
          + " app_user au where lower(au.email) = lower(e.updated_by) limit 1)) end,"
          + " pe.paid_by, pe.id"
          + " from driver_expense e join driver d on d.id = e.driver_id"
          + " left join app_user eu on lower(eu.email) = lower(e.created_by)"
          + " left join payment_evidence pe on pe.source_type = 'DRIVER_EXPENSE'"
          + " and pe.source_id = e.id and pe.deleted = false"
          + " left join payment_plan ep on ep.id = e.payment_plan_id"
          // V67 öncesi onaylananlar plan/mahsupla kapanır; kutuda ödenebilir görünmez.
          + " where e.deleted = false and e.outside_inbox = false";

  private static final String REQUEST =
      "select 'PAYMENT_REQUEST', p.id, cast(null as varchar), p.company_id, p.branch_id,"
          + " p.created_at, p.amount, p.currency, pu.full_name, a.name, p.description,"
          + " case when p.status = 'PAID' then 'COMPLETED'"
          + " when p.status = 'REJECTED' then 'REJECTED'"
          + " when p.status = 'APPROVED' then"
          + " case when pe.instructed_at is not null then 'INSTRUCTED' else 'APPROVED' end"
          + " when p.status = 'PENDING' or pe.first_approved_at is not null"
          + " then 'AWAITING_APPROVAL' else 'PENDING' end,"
          + " case when p.status in ('APPROVED', 'PAID') then"
          + " case when pe.id is not null then pe.approved_by else (select pu2.id from"
          + " payment_plan_event ev join app_user pu2 on lower(pu2.email) = lower(ev.created_by)"
          + " where ev.plan_id = p.id and ev.event_type = 'APPROVED'"
          + " order by ev.created_at desc limit 1) end end,"
          + " pe.paid_by, pe.id"
          + " from payment_plan p join account a on a.id = p.account_id"
          + " left join app_user pu on lower(pu.email) = lower(p.created_by)"
          + " left join payment_evidence pe on pe.source_type = 'PAYMENT_REQUEST'"
          + " and pe.source_id = p.id and pe.deleted = false"
          + " where p.deleted = false and p.manual = true and p.status <> 'CANCELLED'";

  // P3 K7: risk limiti onayı. Ödeme adımı yoktur: onay "Tamamlandı", ret "Reddedildi" görünür.
  private static final String RISK =
      "select 'RISK_LIMIT', k.id, k.reference_no, k.company_id, k.branch_id, k.requested_at,"
          + " k.operation_amount, k.operation_currency, ku.full_name, a.name, k.description,"
          + " case when k.status = 'APPROVED' then 'COMPLETED'"
          + " when k.status = 'REJECTED' then 'REJECTED' else 'AWAITING_APPROVAL' end,"
          + " case when k.status = 'APPROVED' then k.decided_by end, cast(null as uuid),"
          + " cast(null as uuid)"
          + " from risk_limit_approval k join account a on a.id = k.account_id"
          + " left join app_user ku on ku.id = k.requested_by"
          + " where k.deleted = false";

  private static final String FROM =
      " from ("
          + ADVANCE
          + " union all "
          + EXPENSE
          + " union all "
          + REQUEST
          + " union all "
          + RISK
          + ") x join branch b on b.id = x.branch_id join company c on c.id = x.company_id where ";

  private static final String COLUMNS =
      "select x.source_type, x.source_id, x.ref_no, x.company_id,"
          + " coalesce(c.short_name, c.title), x.branch_id, b.name, x.requested_at, x.amount,"
          + " x.currency, x.requester_name, x.subject_name, x.description, x.status,"
          + " x.approver_id, x.payer_id, x.evidence_id";

  @PersistenceContext private EntityManager entityManager;

  public List<Row> page(Criteria criteria, String orderBy, int limit, long offset) {
    Where where = where(criteria, null);
    Query query =
        entityManager.createNativeQuery(
            COLUMNS
                + FROM
                + where.sql
                + " order by "
                + orderBy
                + ", x.source_id limit :limit offset :offset");
    where.bind(query);
    query.setParameter("limit", limit);
    query.setParameter("offset", offset);
    return rows(query);
  }

  public long count(Criteria criteria) {
    Where where = where(criteria, null);
    Query query = entityManager.createNativeQuery("select count(*)" + FROM + where.sql);
    where.bind(query);
    return ((Number) query.getSingleResult()).longValue();
  }

  /** Tek kaynak (kapsam çağıranda); işlem içindeki değişiklikler önce yazılır. */
  public Optional<Row> one(String sourceType, UUID sourceId) {
    entityManager.flush();
    Query query =
        entityManager.createNativeQuery(
            COLUMNS + FROM + "x.source_type = :type and x.source_id = :id");
    query.setParameter("type", sourceType);
    query.setParameter("id", sourceId);
    return rows(query).stream().findFirst();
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

  /** Dekontu (silinmemiş dosyası) olan ödeme izleri. */
  public Set<UUID> withReceipt(Collection<UUID> evidenceIds) {
    Set<UUID> result = new HashSet<>();
    if (evidenceIds.isEmpty()) {
      return result;
    }
    for (Object id :
        entityManager
            .createNativeQuery(
                "select distinct owner_id from stored_file where owner_type = 'PAYMENT_EVIDENCE'"
                    + " and deleted = false and owner_id in (:ids)")
            .setParameter("ids", evidenceIds)
            .getResultList()) {
      result.add(uuid(id));
    }
    return result;
  }

  /** Planın son onay olayını yazan kullanıcı (eski uçtan onaylanmış talebin onaylayanı). */
  public UUID planApprover(UUID planId) {
    List<?> rows =
        entityManager
            .createNativeQuery(
                "select u.id from payment_plan_event ev join app_user u on lower(u.email) ="
                    + " lower(ev.created_by) where ev.plan_id = :id and ev.event_type ="
                    + " 'APPROVED' order by ev.created_at desc limit 1")
            .setParameter("id", planId)
            .getResultList();
    return rows.isEmpty() ? null : uuid(rows.get(0));
  }

  private static List<Row> rows(Query query) {
    List<Row> rows = new ArrayList<>();
    for (Object row : query.getResultList()) {
      Object[] c = (Object[]) row;
      rows.add(
          new Row(
              (String) c[0],
              uuid(c[1]),
              (String) c[2],
              uuid(c[3]),
              (String) c[4],
              uuid(c[5]),
              (String) c[6],
              instant(c[7]),
              (BigDecimal) c[8],
              c[9] == null ? null : c[9].toString().trim(),
              (String) c[10],
              (String) c[11],
              (String) c[12],
              (String) c[13],
              uuid(c[14]),
              uuid(c[15]),
              uuid(c[16])));
    }
    return rows;
  }

  private static Where where(Criteria criteria, FacetField skip) {
    StringBuilder sql = new StringBuilder("1 = 1");
    Map<String, Object> params = new HashMap<>();
    if (criteria.scope() != null) {
      sql.append(" and x.branch_id in (:scope)");
      params.put("scope", nonEmpty(criteria.scope()));
    }
    if (criteria.search() != null && !criteria.search().isBlank()) {
      sql.append(
          " and (lower(coalesce(x.ref_no, '')) like :search"
              + " or lower(coalesce(x.requester_name, '')) like :search"
              + " or lower(coalesce(x.subject_name, '')) like :search"
              + " or lower(coalesce(x.description, '')) like :search)");
      params.put("search", "%" + criteria.search() + "%");
    }
    if (skip != FacetField.SOURCE_TYPE && present(criteria.sourceTypes())) {
      sql.append(" and x.source_type in (:types)");
      params.put("types", criteria.sourceTypes());
    }
    if (skip != FacetField.STATUS && present(criteria.statuses())) {
      sql.append(" and x.status in (:statuses)");
      params.put("statuses", criteria.statuses());
    }
    if (skip != FacetField.BRANCH && present(criteria.branchIds())) {
      sql.append(" and x.branch_id in (:branches)");
      params.put("branches", criteria.branchIds());
    }
    if (skip != FacetField.COMPANY && present(criteria.companyIds())) {
      sql.append(" and x.company_id in (:companies)");
      params.put("companies", criteria.companyIds());
    }
    if (criteria.from() != null) {
      sql.append(" and x.requested_at >= :from");
      params.put("from", criteria.from());
    }
    if (criteria.to() != null) {
      sql.append(" and x.requested_at < :to");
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
    if (value == null) {
      return null;
    }
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }

  private static Instant instant(Object value) {
    if (value instanceof Instant i) {
      return i;
    }
    if (value instanceof OffsetDateTime o) {
      return o.toInstant();
    }
    if (value instanceof Timestamp t) {
      return t.toInstant();
    }
    return value == null ? null : Instant.parse(value.toString());
  }

  private record Where(String sql, Map<String, Object> params) {
    void bind(Query query) {
      params.forEach(query::setParameter);
    }
  }
}
