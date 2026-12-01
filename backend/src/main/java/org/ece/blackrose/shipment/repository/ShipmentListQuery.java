package org.ece.blackrose.shipment.repository;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.TurkishText;
import org.ece.blackrose.common.completeness.CompletenessCriteria;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.shipment.domain.ShipmentTypes.DeliveryIssue;
import org.ece.blackrose.shipment.domain.ShipmentTypes.Ownership;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentSource;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StatusGroup;
import org.ece.blackrose.shipment.domain.ShipmentTypes.TransportMode;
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
    SOURCE("source"),
    CREATED_BY("createdBy"),
    CARRIER_PLATE("carrierPlate"),
    /** P5-B5: eksik var / tam. */
    COMPLETENESS("completeness"),
    /** P5-B5: eksik türü (kural kodu). */
    MISSING_CODE("missingCode"),
    /** P6-B4: etap taşıma şekli (karayolu, deniz, demiryolu, hava). */
    TRANSPORT_MODE("transportMode"),
    /** P3 K6: teslim sorunu (eksik, hasarlı, ikisi, yok). */
    DELIVERY_ISSUE("deliveryIssue");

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
      Set<ShipmentSource> sources,
      Collection<String> createdBy,
      Collection<String> carrierPlates,
      CompletenessCriteria completeness,
      Set<TransportMode> transportModes,
      Set<ShipmentStatus> invoiceStatuses,
      Set<DeliveryIssue> deliveryIssues) {

    public Criteria {
      completeness = completeness == null ? CompletenessCriteria.none() : completeness;
    }

    /** Teslim sorunu süzgeci (P3 K6) olmadan. */
    @SuppressWarnings("java:S107")
    public Criteria(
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
        Set<ShipmentSource> sources,
        Collection<String> createdBy,
        Collection<String> carrierPlates,
        CompletenessCriteria completeness,
        Set<TransportMode> transportModes,
        Set<ShipmentStatus> invoiceStatuses) {
      this(
          scope,
          status,
          statusGroups,
          search,
          accountIds,
          vehicleIds,
          driverIds,
          branchIds,
          from,
          to,
          ownership,
          sources,
          createdBy,
          carrierPlates,
          completeness,
          transportModes,
          invoiceStatuses,
          null);
    }

    /** Fatura durumu süzgeci (P13-B2) olmadan. */
    @SuppressWarnings("java:S107")
    public Criteria(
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
        Set<ShipmentSource> sources,
        Collection<String> createdBy,
        Collection<String> carrierPlates,
        CompletenessCriteria completeness,
        Set<TransportMode> transportModes) {
      this(
          scope,
          status,
          statusGroups,
          search,
          accountIds,
          vehicleIds,
          driverIds,
          branchIds,
          from,
          to,
          ownership,
          sources,
          createdBy,
          carrierPlates,
          completeness,
          transportModes,
          null,
          null);
    }
  }

  /**
   * Süzgecin tamamının mali alt toplamı (P4-B1b): {@code invoicedRevenueTl} fatura kesilmiş
   * seferlerin fatura net TL'si artı faturasız, iptal edilmemiş seferlerin müşteriye yansıtılacak
   * gider tahmini (1.40, sefer kâr hesabıyla aynı); iptal edilmiş faturasız seferler 0; navlun
   * tahmini için girdi ({@code estimates}); gider sefer kâr hesabıyla aynı kaynaklardan (canlı
   * sefer gideri + kayıtlı masraf net TL).
   */
  @Schema(name = "ShipmentListQueryTotals")
  public record Totals(BigDecimal invoicedRevenueTl, BigDecimal costTl, List<Estimate> estimates) {}

  /** Faturasız, iptal edilmemiş seferin tahmini gelir girdisi. */
  public record Estimate(String currency, BigDecimal net, Instant plannedPickup) {}

  /** Süzgeç değeri: kimlik ya da enum adı, okunur etiket ve sefer adedi. */
  public record FacetRow(String value, String label, long count) {}

  private static final String LEG_EXISTS =
      "exists (select 1 from shipment_leg l where l.shipment_id = s.id and l.deleted = false and ";
  private static final String CARRIER_LEG = LEG_EXISTS + "l.carrier_account_id is not null)";

  /**
   * Seferin teslim sorunu (P3 K6): teslim kanıtındaki eksik miktar ve hasar işaretinden türetilir;
   * kanıt yoksa {@code NONE}. Sabit metindir, değer içermez.
   */
  static final String DELIVERY_ISSUE_SQL =
      "coalesce((select case when p.missing_quantity > 0 and p.damaged then 'SHORT_AND_DAMAGED'"
          + " when p.missing_quantity > 0 then 'SHORT' when p.damaged then 'DAMAGED' end"
          + " from proof_of_delivery p where p.shipment_id = s.id and p.deleted = false), 'NONE')";

  private static final Map<String, String> DELIVERY_ISSUE_LABELS =
      Map.of(
          DeliveryIssue.NONE.name(), "Sorunsuz",
          DeliveryIssue.SHORT.name(), "Eksik",
          DeliveryIssue.DAMAGED.name(), "Hasarlı",
          DeliveryIssue.SHORT_AND_DAMAGED.name(), "Eksik ve hasarlı");

  private static final String USER_JOIN =
      " left join app_user u on lower(u.email) = lower(s.created_by)";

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

  /** Süzgecin tamamının mali alt toplamı (sayfalamadan bağımsız). */
  public Totals totals(Criteria criteria) {
    Where where = where(criteria, null);
    String matched = "select s.id from shipment s where " + where.sql;
    Query invoiced =
        entityManager.createNativeQuery(
            "select (select coalesce(sum(i.net_tl), 0) from freight_invoice i"
                + " where i.status = 'ISSUED' and i.shipment_id in ("
                + matched
                + "))"
                // P6-B1: toplu faturanın sefer ve yansıtma kalemleri (kalem TL neti).
                + " + (select coalesce(sum(il.net_tl), 0) from freight_invoice_line il"
                + " join freight_invoice bi on bi.id = il.invoice_id left join trip_cost ic"
                + " on ic.id = il.trip_cost_id where il.deleted = false and il.net_tl is not null"
                + " and bi.status = 'ISSUED' and coalesce(il.shipment_id, ic.shipment_id) in ("
                + matched
                + "))");
    where.bind(invoiced);
    Query cost =
        entityManager.createNativeQuery(
            "select coalesce(sum(c.tl_amount), 0) from trip_cost c where c.deleted = false"
                + " and (c.vehicle_expense_id is null or exists (select 1 from vehicle_expense ve"
                + " where ve.id = c.vehicle_expense_id and ve.deleted = false))"
                + " and c.shipment_id in ("
                + matched
                + ")");
    where.bind(cost);
    Query rebill =
        entityManager.createNativeQuery(
            "select coalesce(sum(c.tl_amount), 0) from trip_cost c join shipment rs"
                + " on rs.id = c.shipment_id where c.deleted = false and c.rebill = 'CUSTOMER'"
                + " and (c.vehicle_expense_id is null or exists (select 1 from vehicle_expense ve"
                + " where ve.id = c.vehicle_expense_id and ve.deleted = false))"
                + " and rs.status <> 'CANCELLED' and not exists (select 1 from freight_invoice i"
                + " where i.shipment_id = rs.id and i.status = 'ISSUED')"
                + " and not exists (select 1 from freight_invoice_line il"
                + " where il.shipment_id = rs.id and il.deleted = false)"
                + " and c.shipment_id in ("
                + matched
                + ")");
    where.bind(rebill);
    Query expense =
        entityManager.createNativeQuery(
            "select coalesce(sum(round(e.net_amount * e.exchange_rate, 2)), 0) from expense e"
                + " where e.status = 'POSTED' and e.deleted = false and e.shipment_id in ("
                + matched
                + ")");
    where.bind(expense);
    Query estimates =
        entityManager.createNativeQuery(
            "select s.currency, s.net_amount, floor(extract(epoch from s.planned_pickup) * 1000)"
                + " from shipment s where "
                + where.sql
                + " and s.status <> 'CANCELLED' and not exists (select 1 from freight_invoice i"
                + " where i.shipment_id = s.id and i.status = 'ISSUED')"
                + " and not exists (select 1 from freight_invoice_line il"
                + " where il.shipment_id = s.id and il.deleted = false)");
    where.bind(estimates);
    List<Estimate> rows = new ArrayList<>();
    for (Object row : estimates.getResultList()) {
      Object[] columns = (Object[]) row;
      rows.add(
          new Estimate(
              columns[0].toString().trim(),
              decimal(columns[1]),
              Instant.ofEpochMilli(((Number) columns[2]).longValue())));
    }
    return new Totals(
        decimal(invoiced.getSingleResult()).add(decimal(rebill.getSingleResult())),
        decimal(cost.getSingleResult()).add(decimal(expense.getSingleResult())),
        rows);
  }

  /**
   * Bir alanın değerleri ve adetleri; {@code search} kimlikli alanlarda etikete uygulanır (plaka
   * için boşluksuz büyük harf, diğerlerinde küçük harf). En çok {@code limit} değer, adede göre.
   */
  public List<FacetRow> facet(FacetField field, Criteria criteria, String search, int limit) {
    Where where = where(criteria, field);
    return switch (field) {
      case STATUS_GROUP -> statusGroups(where);
      case DELIVERY_ISSUE -> deliveryIssues(where);
      case COMPLETENESS ->
          completenessCounts(
              where,
              criteria.completeness().statusFacetConditions(),
              Map.of(
                  "MISSING", "Eksik var",
                  "COMPLETE", "Tam"),
              criteria.completeness());
      case MISSING_CODE ->
          completenessCounts(
                  where,
                  criteria.completeness().codeFacetConditions(),
                  criteria.completeness().labels(),
                  criteria.completeness())
              .stream()
              .filter(row -> row.count() > 0)
              .toList();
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
      case CREATED_BY ->
          grouped(
              where,
              "s.created_by, coalesce(max(u.full_name), s.created_by), count(distinct s.id)",
              USER_JOIN,
              "lower(coalesce(u.full_name, '') || ' ' || s.created_by)",
              "s.created_by",
              "2",
              search,
              limit);
      case TRANSPORT_MODE ->
          grouped(
              where,
              "l.transport_mode, l.transport_mode, count(distinct s.id)",
              " join shipment_leg l on l.shipment_id = s.id and l.deleted = false",
              "l.transport_mode",
              "l.transport_mode",
              "l.transport_mode",
              search,
              limit);
      case CARRIER_PLATE ->
          grouped(
              where,
              "l.carrier_plate, l.carrier_plate, count(distinct s.id)",
              " join shipment_leg l on l.shipment_id = s.id and l.deleted = false"
                  + " and l.carrier_plate is not null",
              "l.carrier_plate",
              "l.carrier_plate",
              "l.carrier_plate",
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
      String param = "g_" + group.name().toLowerCase(Locale.ROOT);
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

  /** Teslim sorunu adetleri, enum sırasıyla tek sorguda (koşullar sabit metin). */
  private List<FacetRow> deliveryIssues(Where where) {
    Map<String, String> conditions = new LinkedHashMap<>();
    for (DeliveryIssue issue : DeliveryIssue.values()) {
      conditions.put(issue.name(), DELIVERY_ISSUE_SQL + " = '" + issue.name() + "'");
    }
    return counted(where, conditions, DELIVERY_ISSUE_LABELS);
  }

  /** Eksik süzgeç adetleri: koşullar kural kaydından (sabit metin); kural yoksa boş. */
  private List<FacetRow> completenessCounts(
      Where where,
      Map<String, String> conditions,
      Map<String, String> labels,
      CompletenessCriteria completeness) {
    if (conditions.isEmpty()) {
      return List.of();
    }
    completeness.params(String.join(" ", conditions.values())).forEach(where.params::put);
    return counted(where, new LinkedHashMap<>(conditions), labels);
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
              columns[0].toString(), (String) columns[1], ((Number) columns[2]).longValue()));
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
    // Fatura durumu (P13-B2) durum kümesidir; durum grubu adetlerinde de uygulanır.
    if (!isEmpty(c.invoiceStatuses())) {
      w.add("s.status in (:invoiceStatuses)", "invoiceStatuses", names(c.invoiceStatuses()));
    }
    if (c.search() != null && !c.search().isEmpty()) {
      w.add(
          "("
              + TurkishText.sql("s.number")
              + " like :search escape '\\' or "
              + TurkishText.sql("s.origin")
              + " like :search escape '\\'"
              + " or "
              + TurkishText.sql("s.destination")
              + " like :search escape '\\'"
              // P4-B1b: fatura no, belge (irsaliye) no ve taşeron plakası da aranır.
              // P6-B1: toplu faturada sefer kalemdedir (D-28: başlık ve kalem ayrı alt sorgu).
              + " or "
              + ShipmentInvoiceSql.invoiceExists(
                  "fi", "s.id", TurkishText.sql("fi.number") + " like :search escape '\\'")
              + " or exists (select 1 from shipment_document sd where sd.shipment_id = s.id"
              + " and sd.deleted = false and "
              + TurkishText.sql("sd.number")
              + " like :search escape '\\')"
              + " or "
              + LEG_EXISTS
              + TurkishText.sql("l.carrier_plate")
              + " like :search escape '\\'))",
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
    if (except != FacetField.CREATED_BY && !isEmpty(c.createdBy())) {
      w.add(
          "lower(s.created_by) in (:createdBy)",
          "createdBy",
          c.createdBy().stream().map(v -> v.toLowerCase(Locale.ROOT)).toList());
    }
    if (except != FacetField.CARRIER_PLATE && !isEmpty(c.carrierPlates())) {
      w.add(
          LEG_EXISTS + "l.carrier_plate in (:carrierPlates))",
          "carrierPlates",
          List.copyOf(c.carrierPlates()));
    }
    if (except != FacetField.TRANSPORT_MODE && !isEmpty(c.transportModes())) {
      w.add(
          LEG_EXISTS + "l.transport_mode in (:transportModes))",
          "transportModes",
          c.transportModes().stream().map(Enum::name).toList());
    }
    if (except != FacetField.DELIVERY_ISSUE && !isEmpty(c.deliveryIssues())) {
      w.add(
          DELIVERY_ISSUE_SQL + " in (:deliveryIssues)",
          "deliveryIssues",
          c.deliveryIssues().stream().map(Enum::name).toList());
    }
    CompletenessCriteria completeness = c.completeness();
    if (except != FacetField.COMPLETENESS) {
      w.addWithParams(completeness.statusClause(), completeness);
    }
    if (except != FacetField.MISSING_CODE) {
      w.addWithParams(completeness.codesClause(), completeness);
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

  private static BigDecimal decimal(Object value) {
    return value instanceof BigDecimal d ? d : new BigDecimal(value.toString());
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

    /** Eksik süzgeci parçası (null = yok) ve gerektirdiği bağlı parametreler. */
    void addWithParams(String clause, CompletenessCriteria completeness) {
      if (clause != null) {
        add(clause);
        params.putAll(completeness.params(clause));
      }
    }

    void bind(Query query) {
      params.forEach(query::setParameter);
    }
  }
}
