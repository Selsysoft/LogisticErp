package org.ece.blackrose.fleet.score;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.fleet.score.ScoreTypes.ScoreComponent;
import org.ece.blackrose.fleet.score.ScoreTypes.ScoreSubject;
import org.springframework.stereotype.Repository;

/**
 * Performans puanının ham verisi, ağırlık ayarı ve saklanan puanlar (P10-B6). Tüm değerler bağlı
 * parametredir; sorgu sayısı sürücü/araç sayısından bağımsızdır.
 */
@Repository
public class PerformanceScoreQuery {

  /**
   * Sürücünün dönemdeki tamamlanmış seferleri (planlanan teslimi dönem başından sonra). Teslim anı
   * teslim tutanağından, yoksa DELIVERED durum olayından; planlanan teslimden sonraki teslim geç
   * sayılır.
   */
  @Schema(name = "ScoreDriverTrips")
  public record DriverTrips(int trips, int longHaul, int measured, int onTime) {}

  /** Karara bağlanmış (onay/ret) sürücü masrafları. */
  @Schema(name = "ScoreExpenseDecisions")
  public record ExpenseDecisions(int decided, int rejected) {}

  private static final String COMPLETED = "('DELIVERED', 'INVOICED', 'CLOSED')";

  private static final String DRIVER_TRIPS =
      """
      select l.driver_id,
             count(distinct s.id),
             count(distinct s.id) filter (where coalesce(s.distance_km, 0) >= :longHaulKm
                 or (s.origin_country is not null and s.destination_country is not null
                     and s.origin_country <> s.destination_country)),
             count(distinct s.id) filter (where coalesce(p.delivered_at, ev.delivered_at)
                 is not null),
             count(distinct s.id) filter (where coalesce(p.delivered_at, ev.delivered_at)
                 <= s.planned_delivery)
      from shipment s
      join shipment_leg l on l.shipment_id = s.id and l.deleted = false
      left join proof_of_delivery p on p.shipment_id = s.id and p.deleted = false
      left join lateral (
        select min(e.created_at) as delivered_at from shipment_event e
        where e.shipment_id = s.id and e.to_status = 'DELIVERED' and e.deleted = false) ev on true
      where s.deleted = false and s.status in %s
        and l.driver_id in (:ids)
        and cast(s.planned_delivery as date) >= :from
      group by l.driver_id
      """
          .formatted(COMPLETED);

  private static final String EXPENSES =
      """
      select driver_id, count(*), count(*) filter (where status = 'REJECTED')
      from driver_expense
      where deleted = false and status in ('APPROVED', 'REJECTED')
        and driver_id in (:ids) and expense_date between :from and :to
      group by driver_id
      """;

  private static final String INCIDENTS =
      """
      select driver_id, count(*) from fleet_incident
      where deleted = false and status = 'ACTIVE' and driver_id in (:ids)
        and incident_date between :from and :to
      group by driver_id
      """;

  private static final String REPAIRS =
      """
      select vehicle_id, sum(tl_amount) from vehicle_expense
      where deleted = false and kind in ('REPAIR', 'MAINTENANCE', 'TIRE')
        and vehicle_id in (:ids) and expense_date between :from and :to
      group by vehicle_id
      """;

  private static final String VEHICLE_KM =
      """
      select l.vehicle_id,
             sum(coalesce(l.actual_km, l.end_odometer - l.start_odometer, 0))
      from shipment_leg l
      join shipment s on s.id = l.shipment_id
      where l.deleted = false and s.deleted = false and s.status in %s
        and l.vehicle_id in (:ids)
        and cast(l.planned_start as date) >= :from
      group by l.vehicle_id
      """
          .formatted(COMPLETED);

  private static final String UPSERT =
      """
      insert into performance_score (id, subject_type, subject_id, score, computed_at,
                                     created_by, created_at, updated_by, updated_at)
      values (:id, :subjectType, :subjectId, %s, now(), 'system', now(), 'system', now())
      on conflict (subject_type, subject_id) do update
         set score = excluded.score, computed_at = excluded.computed_at,
             updated_at = excluded.updated_at, deleted = false
      """;

  @PersistenceContext private EntityManager entityManager;

  /** Uzun yol eşiği firma ayarıdır ({@link ScoreThresholds#longHaulKm()}). */
  public Map<UUID, DriverTrips> driverTrips(Collection<UUID> ids, LocalDate from, int longHaulKm) {
    Map<UUID, DriverTrips> result = new HashMap<>();
    if (ids.isEmpty()) {
      return result;
    }
    for (Object[] row :
        rows(
            entityManager
                .createNativeQuery(DRIVER_TRIPS)
                .setParameter("ids", ids)
                .setParameter("from", from)
                .setParameter("longHaulKm", longHaulKm)
                .getResultList())) {
      result.put(
          uuid(row[0]),
          new DriverTrips(count(row[1]), count(row[2]), count(row[3]), count(row[4])));
    }
    return result;
  }

  public Map<UUID, ExpenseDecisions> expenseDecisions(
      Collection<UUID> ids, LocalDate from, LocalDate to) {
    Map<UUID, ExpenseDecisions> result = new HashMap<>();
    for (Object[] row : grouped(EXPENSES, ids, from, to)) {
      result.put(uuid(row[0]), new ExpenseDecisions(count(row[1]), count(row[2])));
    }
    return result;
  }

  public Map<UUID, Integer> incidents(Collection<UUID> ids, LocalDate from, LocalDate to) {
    Map<UUID, Integer> result = new HashMap<>();
    for (Object[] row : grouped(INCIDENTS, ids, from, to)) {
      result.put(uuid(row[0]), count(row[1]));
    }
    return result;
  }

  public Map<UUID, BigDecimal> repairTl(Collection<UUID> ids, LocalDate from, LocalDate to) {
    return sums(REPAIRS, ids, from, to);
  }

  /** Dönem başından sonra başlayan tamamlanmış seferlerdeki etap km'si. */
  public Map<UUID, BigDecimal> tripKm(Collection<UUID> ids, LocalDate from) {
    Map<UUID, BigDecimal> result = new HashMap<>();
    if (ids.isEmpty()) {
      return result;
    }
    for (Object[] row :
        rows(
            entityManager
                .createNativeQuery(VEHICLE_KM)
                .setParameter("ids", ids)
                .setParameter("from", from)
                .getResultList())) {
      result.put(uuid(row[0]), decimal(row[1]));
    }
    return result;
  }

  /** Etap → araç eşlemesi (yakıt payını araca toplamak için). */
  public Map<UUID, UUID> legVehicles(Collection<UUID> legIds) {
    Map<UUID, UUID> result = new HashMap<>();
    if (legIds.isEmpty()) {
      return result;
    }
    for (Object[] row :
        rows(
            entityManager
                .createNativeQuery("select id, vehicle_id from shipment_leg where id in (:ids)")
                .setParameter("ids", legIds)
                .getResultList())) {
      if (row[1] != null) {
        result.put(uuid(row[0]), uuid(row[1]));
      }
    }
    return result;
  }

  public Map<ScoreComponent, Integer> weights() {
    Map<ScoreComponent, Integer> result = new EnumMap<>(ScoreComponent.class);
    for (Object[] row :
        rows(
            entityManager
                .createNativeQuery(
                    "select component, weight from performance_score_weight where deleted = false")
                .getResultList())) {
      result.put(ScoreComponent.valueOf(row[0].toString()), count(row[1]));
    }
    return result;
  }

  public void saveWeight(ScoreComponent component, int weight, String actor) {
    entityManager
        .createNativeQuery(
            """
            update performance_score_weight
               set weight = :weight, updated_by = :actor, updated_at = now()
             where component = :component
            """)
        .setParameter("weight", weight)
        .setParameter("actor", actor)
        .setParameter("component", component.name())
        .executeUpdate();
  }

  /** Firma eşikleri (V88 tek satır); satır yoksa göçteki varsayılanlar. */
  public ScoreThresholds thresholds() {
    List<Object[]> found =
        rows(
            entityManager
                .createNativeQuery(
                    """
                    select trip_target, long_haul_km, document_penalty, incident_penalty,
                           age_zero_years, fuel_zero_percent, repair_zero_tl_per_km
                    from performance_score_threshold where deleted = false
                    """)
                .getResultList());
    if (found.isEmpty()) {
      return ScoreThresholds.DEFAULTS;
    }
    Object[] row = found.get(0);
    return new ScoreThresholds(
        count(row[0]),
        count(row[1]),
        count(row[2]),
        count(row[3]),
        count(row[4]),
        count(row[5]),
        decimal(row[6]));
  }

  /**
   * Etkin eşik satırını günceller; satır yoksa (kiracı kopyası, elle silme) yenisini ekler. Tek
   * etkin satır benzersiz dizinle korunur.
   */
  public void saveThresholds(ScoreThresholds t, String actor) {
    int updated =
        bindThresholds(
                entityManager.createNativeQuery(
                    """
                    update performance_score_threshold
                       set trip_target = :tripTarget, long_haul_km = :longHaulKm,
                           document_penalty = :documentPenalty,
                           incident_penalty = :incidentPenalty, age_zero_years = :ageZeroYears,
                           fuel_zero_percent = :fuelZeroPercent, repair_zero_tl_per_km = :repair,
                           updated_by = :actor, updated_at = now()
                     where deleted = false
                    """),
                t,
                actor)
            .executeUpdate();
    if (updated == 0) {
      bindThresholds(
              entityManager.createNativeQuery(
                  """
                  insert into performance_score_threshold (id, trip_target, long_haul_km,
                      document_penalty, incident_penalty, age_zero_years, fuel_zero_percent,
                      repair_zero_tl_per_km, created_by, created_at, updated_by, updated_at)
                  values (:id, :tripTarget, :longHaulKm, :documentPenalty, :incidentPenalty,
                      :ageZeroYears, :fuelZeroPercent, :repair, :actor, now(), :actor, now())
                  """),
              t,
              actor)
          .setParameter("id", UUID.randomUUID())
          .executeUpdate();
    }
  }

  private static Query bindThresholds(Query query, ScoreThresholds t, String actor) {
    return query
        .setParameter("tripTarget", t.tripTarget())
        .setParameter("longHaulKm", t.longHaulKm())
        .setParameter("documentPenalty", t.documentPenalty())
        .setParameter("incidentPenalty", t.incidentPenalty())
        .setParameter("ageZeroYears", t.ageZeroYears())
        .setParameter("fuelZeroPercent", t.fuelZeroPercent())
        .setParameter("repair", t.repairZeroTlPerKm())
        .setParameter("actor", actor);
  }

  /** Puanı yazar ya da günceller; boş puan "veri yok" demektir. */
  public void saveScore(ScoreSubject subject, UUID subjectId, BigDecimal score) {
    var query =
        entityManager
            .createNativeQuery(UPSERT.formatted(score == null ? "null" : ":score"))
            .setParameter("id", UUID.randomUUID())
            .setParameter("subjectType", subject.name())
            .setParameter("subjectId", subjectId);
    if (score != null) {
      query.setParameter("score", score);
    }
    query.executeUpdate();
  }

  /** Artık puanlanmayan (ayrılmış sürücü, taşerona geçmiş araç) kayıtların puanı geçersizdir. */
  public void retireOthers(ScoreSubject subject, Collection<UUID> keep) {
    String sql =
        keep.isEmpty()
            ? "update performance_score set deleted = true where subject_type = :subjectType"
            : "update performance_score set deleted = true"
                + " where subject_type = :subjectType and subject_id not in (:ids)";
    var query = entityManager.createNativeQuery(sql).setParameter("subjectType", subject.name());
    if (!keep.isEmpty()) {
      query.setParameter("ids", keep);
    }
    query.executeUpdate();
  }

  public Map<UUID, BigDecimal> scores(ScoreSubject subject, Collection<UUID> ids) {
    Map<UUID, BigDecimal> result = new HashMap<>();
    if (ids.isEmpty()) {
      return result;
    }
    for (Object[] row :
        rows(
            entityManager
                .createNativeQuery(
                    """
                    select subject_id, score from performance_score
                    where deleted = false and score is not null
                      and subject_type = :subjectType and subject_id in (:ids)
                    """)
                .setParameter("subjectType", subject.name())
                .setParameter("ids", ids)
                .getResultList())) {
      result.put(uuid(row[0]), decimal(row[1]));
    }
    return result;
  }

  private List<Object[]> grouped(String sql, Collection<UUID> ids, LocalDate from, LocalDate to) {
    if (ids.isEmpty()) {
      return List.of();
    }
    return rows(
        entityManager
            .createNativeQuery(sql)
            .setParameter("ids", ids)
            .setParameter("from", from)
            .setParameter("to", to)
            .getResultList());
  }

  private Map<UUID, BigDecimal> sums(
      String sql, Collection<UUID> ids, LocalDate from, LocalDate to) {
    Map<UUID, BigDecimal> result = new HashMap<>();
    for (Object[] row : grouped(sql, ids, from, to)) {
      result.put(uuid(row[0]), decimal(row[1]));
    }
    return result;
  }

  @SuppressWarnings("unchecked")
  private static List<Object[]> rows(List<?> result) {
    return (List<Object[]>) result;
  }

  private static UUID uuid(Object value) {
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }

  private static int count(Object value) {
    return ((Number) value).intValue();
  }

  private static BigDecimal decimal(Object value) {
    if (value == null) {
      return BigDecimal.ZERO;
    }
    return value instanceof BigDecimal d ? d : new BigDecimal(value.toString());
  }
}
