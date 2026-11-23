package org.ece.blackrose.shipment.repository;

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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Toplu faturaya aday seferler (P6-B1): müşterinin, şirketin ve para biriminin faturası kesilmemiş
 * teslim edilmiş seferleri; plaka etaplardan (öz mal araç plakası ya da taşeron plakası). SQL sabit
 * parçalardan kurulur, her değer bağlı parametredir.
 */
@Repository
public class BulkInvoiceQuery {

  /** En çok bu kadar aday döner (bir faturaya en çok 100 sefer girer). */
  public static final int LIMIT = 500;

  /** Ölçütler; {@code scope} null = tüm iş yerleri, {@code from/to} null = sınırsız. */
  @Schema(name = "BulkInvoiceQueryCriteria")
  public record Criteria(
      UUID accountId,
      UUID companyId,
      String currency,
      Collection<UUID> scope,
      Instant from,
      Instant to) {}

  /** Aday sefer satırı (ham). */
  @Schema(name = "BulkInvoiceQueryRow")
  public record Row(
      UUID id,
      String number,
      String origin,
      String destination,
      Instant plannedPickup,
      Instant plannedDelivery,
      UUID branchId,
      String branchName,
      String currency,
      BigDecimal net,
      BigDecimal vat,
      BigDecimal withholding,
      BigDecimal total,
      String plates) {}

  private static final String PLATES =
      "(select string_agg(distinct coalesce(v.plate, l.carrier_plate), ', ')"
          + " from shipment_leg l left join vehicle v on v.id = l.vehicle_id"
          + " where l.shipment_id = s.id and l.deleted = false"
          + " and coalesce(v.plate, l.carrier_plate) is not null)";

  @PersistenceContext private EntityManager entityManager;

  public List<Row> candidates(Criteria criteria) {
    StringBuilder sql =
        new StringBuilder(
            "select s.id, s.number, s.origin, s.destination, s.planned_pickup,"
                + " s.planned_delivery, s.branch_id, b.name, s.currency, s.net_amount,"
                + " s.vat_amount, s.withholding_amount, s.total_amount, "
                + PLATES
                + " from shipment s join branch b on b.id = s.branch_id"
                + " where s.status = 'DELIVERED' and s.account_id = :account"
                + " and b.company_id = :company and s.currency = :currency");
    Map<String, Object> params = new HashMap<>();
    params.put("account", criteria.accountId());
    params.put("company", criteria.companyId());
    params.put("currency", criteria.currency());
    if (criteria.scope() != null) {
      sql.append(" and s.branch_id in (:scope)");
      params.put("scope", criteria.scope().isEmpty() ? List.of(new UUID(0, 0)) : criteria.scope());
    }
    if (criteria.from() != null) {
      sql.append(" and s.planned_delivery >= :from");
      params.put("from", criteria.from());
    }
    if (criteria.to() != null) {
      sql.append(" and s.planned_delivery < :to");
      params.put("to", criteria.to());
    }
    sql.append(" order by s.planned_delivery, s.number limit :limit");
    params.put("limit", LIMIT);
    Query query = entityManager.createNativeQuery(sql.toString());
    params.forEach(query::setParameter);
    List<Row> rows = new ArrayList<>();
    for (Object item : query.getResultList()) {
      Object[] c = (Object[]) item;
      rows.add(
          new Row(
              uuid(c[0]),
              (String) c[1],
              (String) c[2],
              (String) c[3],
              instant(c[4]),
              instant(c[5]),
              uuid(c[6]),
              (String) c[7],
              c[8].toString().trim(),
              (BigDecimal) c[9],
              (BigDecimal) c[10],
              (BigDecimal) c[11],
              (BigDecimal) c[12],
              (String) c[13]));
    }
    return rows;
  }

  /** Seferlerin plakaları (fatura kalemi açıklaması). */
  public Map<UUID, String> plates(Collection<UUID> shipmentIds) {
    Map<UUID, String> result = new HashMap<>();
    if (shipmentIds.isEmpty()) {
      return result;
    }
    Query query =
        entityManager.createNativeQuery(
            "select s.id, " + PLATES + " from shipment s where s.id in (:ids)");
    query.setParameter("ids", shipmentIds);
    for (Object item : query.getResultList()) {
      Object[] c = (Object[]) item;
      if (c[1] != null) {
        result.put(uuid(c[0]), (String) c[1]);
      }
    }
    return result;
  }

  private static UUID uuid(Object value) {
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }

  private static Instant instant(Object value) {
    if (value instanceof Instant instant) {
      return instant;
    }
    if (value instanceof OffsetDateTime offset) {
      return offset.toInstant();
    }
    return ((Timestamp) value).toInstant();
  }
}
