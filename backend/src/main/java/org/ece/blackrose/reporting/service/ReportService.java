package org.ece.blackrose.reporting.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.finance.repository.FinanceReportRepositories;
import org.ece.blackrose.fleet.policy.PolicyAllocationService;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.reporting.service.ForecastCalculator.Due;
import org.ece.blackrose.reporting.service.ForecastCalculator.OpenInvoice;
import org.ece.blackrose.reporting.web.ReportDtos.DriverRow;
import org.ece.blackrose.reporting.web.ReportDtos.ForecastRow;
import org.ece.blackrose.reporting.web.ReportDtos.KpiReport;
import org.ece.blackrose.reporting.web.ReportDtos.PositionRow;
import org.ece.blackrose.reporting.web.ReportDtos.ProfitGroup;
import org.ece.blackrose.reporting.web.ReportDtos.ProfitReport;
import org.ece.blackrose.reporting.web.ReportDtos.ProfitRow;
import org.ece.blackrose.reporting.web.ReportDtos.SettlementPerformanceRow;
import org.ece.blackrose.shipment.service.ProfitBasis;
import org.ece.blackrose.shipment.service.ProfitBasis.LegShare;
import org.ece.blackrose.shipment.service.ProfitBasis.ShipmentProfit;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Yönetim raporları. Kârlılığın her kırılımı (sefer, müşteri, güzergâh, araç, sürücü, mülkiyet)
 * rakamı sefer kartıyla aynı tabandan, {@link ProfitBasis}'ten alır (P8-B5): faturalı ve tahmini
 * gelir ayrı sütun, toplamda birlikte; gider KDV hariç tek taban; çok etaplı seferde gelir ve gider
 * etaplara km oranında dağılır. Teklif aşamasındaki (QUOTED) sefer girmez; iptal edilen sefer
 * yalnız gideri ya da iptal bedeli faturası varsa "iptal zararı" olarak girer (P4-B1a, D-15, O-33).
 * Araç kırılımında poliçe/MTV gideri ödeme tarihinde değil {@link PolicyAllocationService} aylık
 * dağıtımıyla ayrı sütunda sayılır ve kâra dahildir (P7-B6). Diğer raporlar veritabanında
 * hesaplanır.
 */
@Service
@Transactional(readOnly = true)
public class ReportService {

  private static final BigDecimal HUNDRED = new BigDecimal("100");
  private static final int MONEY_SCALE = 2;
  private static final int MAX_PERIOD_DAYS = 1830;
  private static final int FORECAST_WEEKS = 12;
  private static final String OWN_FLEET = "Öz filo";
  private static final String SUBCONTRACTOR = "Taşeron";
  private static final String CARRIER_PREFIX = "Taşeron: ";
  private static final String UNASSIGNED = "Atanmamış";
  private static final String NONE_KEY = "-";

  /** Dönemin kârlılığa aday seferleri (teklif aşaması hariç); rakamlar {@link ProfitBasis}'ten. */
  private static final String CANDIDATES =
      """
      select s.id from shipment s
      where s.deleted = false and s.status <> 'QUOTED'
        and s.planned_pickup >= :start and s.planned_pickup < :end %s
      """;

  /** Kırılım satırı birikimi. */
  private static final class Bucket {
    private final String key;
    private final String label;
    private final UUID vehicleId;
    private final Set<UUID> shipments = new HashSet<>();
    private final Set<UUID> cancelled = new HashSet<>();
    private final Set<String> trailers = new TreeSet<>();
    private BigDecimal billed = BigDecimal.ZERO;
    private BigDecimal estimated = BigDecimal.ZERO;
    private BigDecimal cost = BigDecimal.ZERO;
    private BigDecimal policy = BigDecimal.ZERO;

    private Bucket(String key, String label, UUID vehicleId) {
      this.key = key;
      this.label = label;
      this.vehicleId = vehicleId;
    }

    private void addWhole(ShipmentProfit shipment) {
      add(shipment, shipment.billedRevenueTl(), shipment.estimatedRevenueTl(), shipment.costTl());
    }

    private void add(
        ShipmentProfit shipment,
        BigDecimal billedPart,
        BigDecimal estimatedPart,
        BigDecimal costPart) {
      shipments.add(shipment.shipmentId());
      if (shipment.cancelled()) {
        cancelled.add(shipment.shipmentId());
      }
      billed = billed.add(billedPart);
      // Kur bulunamayan tahmin raporda 0 sayılır (kartta gelir boş görünür).
      estimated = estimated.add(estimatedPart == null ? BigDecimal.ZERO : estimatedPart);
      cost = cost.add(costPart);
    }

    private BigDecimal revenue() {
      return billed.add(estimated);
    }

    private BigDecimal margin() {
      return revenue().subtract(cost).subtract(policy);
    }
  }

  /** Kırılım etiketleri için adlar. */
  private record Names(
      Map<UUID, String> accounts, Map<UUID, String> plates, Map<UUID, String> drivers) {}

  @PersistenceContext private EntityManager entityManager;
  private final TenantClock clock;
  private final BranchScopeService scope;
  private final FinanceReportRepositories financeReports;
  private final ProfitBasis profitBasis;
  private final PolicyAllocationService policies;

  public ReportService(
      TenantClock clock,
      BranchScopeService scope,
      FinanceReportRepositories financeReports,
      ProfitBasis profitBasis,
      PolicyAllocationService policies) {
    this.clock = clock;
    this.scope = scope;
    this.financeReports = financeReports;
    this.profitBasis = profitBasis;
    this.policies = policies;
  }

  /**
   * Seferlere dayanan raporların iş yeri koşulu. İstenen iş yeri kapsamda olmalı (403); istek boşsa
   * LIMITED kullanıcıda izinli iş yerlerine daralır, ALL kullanıcıda süzgeç yoktur.
   */
  private record BranchCondition(
      String sql, UUID branchId, Collection<UUID> branchIds, UUID companyId) {}

  /**
   * Şirket süzgeci: seferin iş yeri seçili şirkete bağlı olmalı (şirket yoksa 400, kapsam dışı
   * 403).
   */
  private static final String COMPANY_SQL =
      " and s.branch_id in (select cb.id from branch cb where cb.company_id = :company)";

  private BranchCondition branchCondition(UUID branchId, UUID companyId) {
    String company = "";
    if (companyId != null) {
      scope.requireCompanyVisible(companyId);
      company = COMPANY_SQL;
    }
    if (branchId != null) {
      scope.requireVisible(branchId);
      return new BranchCondition("and s.branch_id = :branch" + company, branchId, null, companyId);
    }
    Set<UUID> allowed = scope.allowedOrNull();
    if (allowed == null) {
      return new BranchCondition(company, null, null, companyId);
    }
    return new BranchCondition(
        "and s.branch_id in (:branches)" + company,
        null,
        allowed.isEmpty() ? List.of(BranchFilter.NONE) : List.copyOf(allowed),
        companyId);
  }

  /**
   * Kârlılık. P5-B1: {@code FINANCIAL_VIEW} yoksa satır ve toplamlarda tutar ve yüzde alanları boş;
   * gruplama, sefer adetleri ve dorse plakaları kalır.
   */
  public ProfitReport profitability(
      ProfitGroup group, LocalDate from, LocalDate to, UUID branchId, int page, int size) {
    return profitability(group, from, to, branchId, null, page, size);
  }

  /** Şirket süzgeçli kârlılık (D27-D); {@code companyId} boşsa tüm şirketler. */
  public ProfitReport profitability(
      ProfitGroup group,
      LocalDate from,
      LocalDate to,
      UUID branchId,
      UUID companyId,
      int page,
      int size) {
    ProfitReport report = profitabilityOf(group, from, to, branchId, companyId, page, size);
    if (FinancialMask.visible()) {
      return report;
    }
    return new ProfitReport(
        report.rows().stream()
            .map(
                row ->
                    new ProfitRow(
                        row.key(),
                        row.label(),
                        row.shipments(),
                        null,
                        null,
                        null,
                        null,
                        row.cancelledShipments(),
                        null,
                        null,
                        null,
                        row.trailerPlates()))
            .toList(),
        report.totalElements(),
        null,
        null,
        null,
        null,
        null,
        null,
        null);
  }

  private ProfitReport profitabilityOf(
      ProfitGroup group,
      LocalDate from,
      LocalDate to,
      UUID branchId,
      UUID companyId,
      int page,
      int size) {
    ensurePeriod(from, to);
    BranchCondition branch = branchCondition(branchId, companyId);
    List<UUID> ids = new ArrayList<>();
    for (Object id : period(CANDIDATES.formatted(branch.sql()), from, to, branch).getResultList()) {
      ids.add(toUuid(id));
    }
    List<ShipmentProfit> basis =
        profitBasis.ofIds(ids).stream()
            // İptal edilen sefer yalnız gideri ya da iptal bedeli varsa "iptal zararı" satırıdır.
            .filter(
                p ->
                    !p.cancelled() || p.billedRevenueTl().signum() != 0 || p.costTl().signum() != 0)
            .toList();
    Collection<Bucket> buckets = buckets(group, basis, names(basis)).values();
    if (group == ProfitGroup.VEHICLE) {
      YearMonth first = YearMonth.from(from);
      YearMonth last = YearMonth.from(to);
      for (Bucket bucket : buckets) {
        if (bucket.vehicleId != null) {
          bucket.policy =
              policies.monthly(bucket.vehicleId, first, last).values().stream()
                  .reduce(BigDecimal.ZERO, BigDecimal::add);
        }
      }
    }
    // P5-B1: maskeli oturumda gelir sırası da sızmasın; ada göre sıralanır.
    Comparator<Bucket> byLabel =
        Comparator.comparing((Bucket bucket) -> bucket.label).thenComparing(bucket -> bucket.key);
    List<Bucket> sorted =
        buckets.stream()
            .sorted(
                FinancialMask.visible()
                    ? Comparator.comparing(Bucket::revenue).reversed().thenComparing(byLabel)
                    : byLabel)
            .toList();
    BigDecimal billed = BigDecimal.ZERO;
    BigDecimal estimated = BigDecimal.ZERO;
    BigDecimal cost = BigDecimal.ZERO;
    BigDecimal policy = BigDecimal.ZERO;
    for (Bucket bucket : sorted) {
      billed = billed.add(bucket.billed);
      estimated = estimated.add(bucket.estimated);
      cost = cost.add(bucket.cost);
      policy = policy.add(bucket.policy);
    }
    List<ProfitRow> rows =
        sorted.stream()
            .skip((long) page * size)
            .limit(size)
            .map(
                bucket ->
                    new ProfitRow(
                        bucket.key,
                        bucket.label,
                        bucket.shipments.size(),
                        money(bucket.revenue()),
                        money(bucket.cost),
                        money(bucket.margin()),
                        percent(bucket.margin(), bucket.revenue()),
                        bucket.cancelled.size(),
                        money(bucket.billed),
                        money(bucket.estimated),
                        money(bucket.policy),
                        bucket.trailers.isEmpty() ? null : String.join(", ", bucket.trailers)))
            .toList();
    BigDecimal revenue = billed.add(estimated);
    BigDecimal margin = revenue.subtract(cost).subtract(policy);
    return new ProfitReport(
        rows,
        sorted.size(),
        money(revenue),
        money(cost),
        money(margin),
        percent(margin, revenue),
        money(billed),
        money(estimated),
        money(policy));
  }

  /** Seferleri kırılıma toplar; araç, sürücü ve mülkiyette etap payıyla. */
  private static Map<String, Bucket> buckets(
      ProfitGroup group, List<ShipmentProfit> basis, Names names) {
    Map<String, Bucket> buckets = new LinkedHashMap<>();
    for (ShipmentProfit shipment : basis) {
      switch (group) {
        case SHIPMENT ->
            bucket(
                    buckets,
                    shipment.shipmentId().toString(),
                    shipment.number() + " · " + names.accounts().get(shipment.accountId()),
                    null)
                .addWhole(shipment);
        case CUSTOMER ->
            bucket(
                    buckets,
                    String.valueOf(shipment.accountId()),
                    names.accounts().get(shipment.accountId()),
                    null)
                .addWhole(shipment);
        case ROUTE -> {
          String route = shipment.origin() + " - " + shipment.destination();
          bucket(buckets, route, route, null).addWhole(shipment);
        }
        default -> {
          for (LegShare leg : shipment.legs()) {
            Bucket bucket = legBucket(buckets, group, leg, names);
            // Araç kırılımı poliçeleri aylık dağıtır: sefere düşen sabit pay çift sayılmaz.
            BigDecimal legCost =
                group == ProfitGroup.VEHICLE ? shipment.legCostWithoutFixed(leg) : leg.costTl();
            bucket.add(shipment, leg.billedRevenueTl(), leg.estimatedRevenueTl(), legCost);
            if (group == ProfitGroup.VEHICLE && leg.trailerId() != null) {
              String trailer = names.plates().get(leg.trailerId());
              if (trailer != null) {
                bucket.trailers.add(trailer);
              }
            }
          }
        }
      }
    }
    return buckets;
  }

  private static Bucket legBucket(
      Map<String, Bucket> buckets, ProfitGroup group, LegShare leg, Names names) {
    String carrierKey =
        leg.carrierAccountId() != null ? leg.carrierAccountId().toString() : NONE_KEY;
    String carrierLabel =
        leg.carrierAccountId() != null
            ? CARRIER_PREFIX + names.accounts().get(leg.carrierAccountId())
            : UNASSIGNED;
    return switch (group) {
      case VEHICLE ->
          leg.vehicleId() != null
              ? bucket(
                  buckets,
                  leg.vehicleId().toString(),
                  names.plates().getOrDefault(leg.vehicleId(), UNASSIGNED),
                  leg.vehicleId())
              : bucket(buckets, carrierKey, carrierLabel, null);
      case DRIVER ->
          leg.driverId() != null
              ? bucket(
                  buckets,
                  leg.driverId().toString(),
                  names.drivers().getOrDefault(leg.driverId(), UNASSIGNED),
                  null)
              : bucket(buckets, carrierKey, carrierLabel, null);
      default ->
          leg.carrierAccountId() == null
              ? bucket(buckets, "OWN", OWN_FLEET, null)
              : bucket(buckets, "CARRIER", SUBCONTRACTOR, null);
    };
  }

  private static Bucket bucket(
      Map<String, Bucket> buckets, String key, String label, UUID vehicleId) {
    return buckets.computeIfAbsent(key, k -> new Bucket(k, label, vehicleId));
  }

  /** Kırılım etiketleri: cari adları, araç/dorse plakaları ve sürücü adları tek geçişte. */
  private Names names(List<ShipmentProfit> basis) {
    Set<UUID> accounts = new HashSet<>();
    Set<UUID> vehicles = new HashSet<>();
    Set<UUID> drivers = new HashSet<>();
    for (ShipmentProfit shipment : basis) {
      addIfPresent(accounts, shipment.accountId());
      for (LegShare leg : shipment.legs()) {
        addIfPresent(accounts, leg.carrierAccountId());
        addIfPresent(vehicles, leg.vehicleId());
        addIfPresent(vehicles, leg.trailerId());
        addIfPresent(drivers, leg.driverId());
      }
    }
    return new Names(
        lookup("select id, name from account where id in (:ids)", accounts),
        lookup("select id, plate from vehicle where id in (:ids)", vehicles),
        lookup("select id, full_name from driver where id in (:ids)", drivers));
  }

  private Map<UUID, String> lookup(String sql, Set<UUID> ids) {
    Map<UUID, String> result = new HashMap<>();
    if (ids.isEmpty()) {
      return result;
    }
    for (Object row :
        entityManager.createNativeQuery(sql).setParameter("ids", ids).getResultList()) {
      Object[] cells = (Object[]) row;
      result.put(toUuid(cells[0]), (String) cells[1]);
    }
    return result;
  }

  private static void addIfPresent(Set<UUID> set, UUID id) {
    if (id != null) {
      set.add(id);
    }
  }

  private static UUID toUuid(Object value) {
    return value instanceof UUID uuid ? uuid : UUID.fromString(value.toString());
  }

  public KpiReport kpi(LocalDate from, LocalDate to, UUID branchId) {
    return kpi(from, to, branchId, null);
  }

  public KpiReport kpi(LocalDate from, LocalDate to, UUID branchId, UUID companyId) {
    ensurePeriod(from, to);
    BranchCondition branch = branchCondition(branchId, companyId);
    String sql =
        """
        select
          count(*) filter (where s.status <> 'CANCELLED') as shipments,
          count(*) filter (where s.status = 'CANCELLED') as cancelled,
          count(*) filter (where s.status in ('DELIVERED', 'INVOICED', 'CLOSED')) as delivered,
          count(*) filter (where s.status in ('DELIVERED', 'INVOICED', 'CLOSED')
                             and p.delivered_at <= s.planned_delivery) as on_time,
          avg(coalesce(fi.net_tl, bulk.net_tl)) as average_freight,
          avg(fill.percent) as average_fill
        from shipment s
        left join proof_of_delivery p on p.shipment_id = s.id
        left join freight_invoice fi
          on fi.shipment_id = s.id and fi.status = 'ISSUED' and fi.deleted = false
            and fi.kind = 'FREIGHT'
        -- P6-B1: toplu faturadaki navlun kalemi.
        left join lateral (
          select sum(il.net_tl) as net_tl from freight_invoice_line il
          join freight_invoice bi on bi.id = il.invoice_id
          where il.shipment_id = s.id and il.deleted = false and bi.status = 'ISSUED'
            and bi.deleted = false
        ) bulk on true
        left join lateral (
          select 100 * sum(c.weight_kg) / nullif(max(v.capacity_ton) * 1000, 0) as percent
          from shipment_cargo c, shipment_leg l
          join vehicle v on v.id = l.vehicle_id
          where c.shipment_id = s.id and c.deleted = false
            and l.shipment_id = s.id and l.deleted = false and l.sequence_no = 1
        ) fill on true
        where s.deleted = false and s.planned_pickup >= :start and s.planned_pickup < :end %s
        """
            .formatted(branch.sql());
    Object[] cells = (Object[]) period(sql, from, to, branch).getSingleResult();
    long delivered = ((Number) cells[2]).longValue();
    long onTime = ((Number) cells[3]).longValue();
    return new KpiReport(
        ((Number) cells[0]).longValue(),
        ((Number) cells[1]).longValue(),
        delivered,
        onTime,
        percent(BigDecimal.valueOf(onTime), BigDecimal.valueOf(delivered)),
        FinancialMask.value(nullableMoney(cells[4])),
        nullableMoney(cells[5]));
  }

  public List<DriverRow> drivers(LocalDate from, LocalDate to, UUID branchId) {
    return drivers(from, to, branchId, null);
  }

  public List<DriverRow> drivers(LocalDate from, LocalDate to, UUID branchId, UUID companyId) {
    ensurePeriod(from, to);
    BranchCondition branch = branchCondition(branchId, companyId);
    String sql =
        """
        select cast(d.id as varchar), d.full_name,
          count(distinct s.id) as shipments,
          count(distinct s.id) filter (where s.status in ('DELIVERED', 'INVOICED', 'CLOSED'))
            as delivered,
          count(distinct s.id) filter (where s.status in ('DELIVERED', 'INVOICED', 'CLOSED')
                                         and p.delivered_at <= s.planned_delivery) as on_time
        from shipment_leg l
        join driver d on d.id = l.driver_id
        join shipment s on s.id = l.shipment_id
        left join proof_of_delivery p on p.shipment_id = s.id
        where l.deleted = false and s.deleted = false and s.status <> 'CANCELLED'
          and s.planned_pickup >= :start and s.planned_pickup < :end %s
        group by d.id, d.full_name
        order by shipments desc, d.full_name
        """
            .formatted(branch.sql());
    List<DriverRow> rows = new ArrayList<>();
    for (Object row : period(sql, from, to, branch).getResultList()) {
      Object[] cells = (Object[]) row;
      long delivered = ((Number) cells[3]).longValue();
      long onTime = ((Number) cells[4]).longValue();
      rows.add(
          new DriverRow(
              (String) cells[0],
              (String) cells[1],
              ((Number) cells[2]).longValue(),
              delivered,
              onTime,
              percent(BigDecimal.valueOf(onTime), BigDecimal.valueOf(delivered))));
    }
    return rows;
  }

  /** Cari ve banka/kasa bakiyelerinin para birimi kırılımı (kiracı geneli; LIMITED'e kapalı). */
  public List<PositionRow> position() {
    return position(null, false);
  }

  /**
   * Döviz pozisyonu (12.8 §3.4.10; finans {@code currency-position} ile tek SQL, R-15). Netleşme
   * cari × şirket × para birimi (Rev 1 F3): A şirketindeki alacak B şirketindeki avansla netleşmez;
   * konsolidede grup şirketi carileri dışlanır. {@code byCompany} satırı şirket başına kırar.
   */
  public List<PositionRow> position(UUID companyId, boolean byCompany) {
    scope.requireAll("POSITION");
    if (companyId != null) {
      scope.requireCompanyVisible(companyId);
    }
    List<PositionRow> rows = new ArrayList<>();
    for (FinanceReportRepositories.PositionItem item :
        financeReports.currencyPosition(
            BranchFilter.all(companyId), companyId == null, byCompany)) {
      BigDecimal cash = money(item.cash());
      BigDecimal receivable = money(item.receivable());
      BigDecimal payable = money(item.payable());
      rows.add(
          new PositionRow(
              item.currency(),
              byCompany ? item.companyId() : companyId,
              cash,
              receivable,
              payable,
              cash.add(receivable).subtract(payable)));
    }
    return rows;
  }

  /** Nakit öngörüsü (kiracı geneli; LIMITED'e kapalı). */
  public List<ForecastRow> forecast() {
    return forecast(null);
  }

  /** Nakit öngörüsü; 12.8: {@code companyId} doluysa yalnız o şirketin kayıtları. */
  public List<ForecastRow> forecast(UUID companyId) {
    scope.requireAll("FORECAST");
    if (companyId != null) {
      scope.requireCompanyVisible(companyId);
    }
    Map<String, BigDecimal> balances = new HashMap<>();
    for (Object row :
        companyQuery(
                """
                select cast(account_id as varchar), currency,
                       sum(case when direction = 'DEBIT' then amount else -amount end)
                from account_transaction
                where deleted = false and (:allCompanies = true or company_id = :companyId)
                group by account_id, currency
                """,
                companyId)
            .getResultList()) {
      Object[] cells = (Object[]) row;
      balances.put(cells[0] + "|" + String.valueOf(cells[1]).trim(), money(cells[2]));
    }
    List<OpenInvoice> invoices = new ArrayList<>();
    for (Object row :
        companyQuery(
                """
                select cast(account_id as varchar), currency, total_amount, due_date
                from freight_invoice where status = 'ISSUED' and deleted = false
                  and (:allCompanies = true or company_id = :companyId)
                union all
                select cast(account_id as varchar), currency, total_amount, due_date
                from warehouse_invoice where status = 'ISSUED' and deleted = false
                  and (:allCompanies = true or company_id = :companyId)
                union all
                select cast(account_id as varchar), currency, total_amount, due_date
                from opening_invoice
                where kind = 'RECEIVABLE' and status = 'OPEN' and deleted = false
                  and (:allCompanies = true or company_id = :companyId)
                """,
                companyId)
            .getResultList()) {
      Object[] cells = (Object[]) row;
      invoices.add(
          new OpenInvoice(
              (String) cells[0], String.valueOf(cells[1]).trim(), money(cells[2]), date(cells[3])));
    }
    List<Due> outflows = new ArrayList<>();
    for (Object row :
        companyQuery(
                """
                select currency, amount, due_date from payment_plan
                where deleted = false and status in ('DRAFT', 'PENDING', 'APPROVED')
                  and (:allCompanies = true or company_id = :companyId)
                """,
                companyId)
            .getResultList()) {
      Object[] cells = (Object[]) row;
      outflows.add(new Due(String.valueOf(cells[0]).trim(), money(cells[1]), date(cells[2])));
    }
    return ForecastCalculator.weekly(
        ForecastCalculator.openReceivables(invoices, balances),
        outflows,
        clock.today(),
        FORECAST_WEEKS);
  }

  /** Tahsilat/ödeme performansı (kiracı geneli; LIMITED'e kapalı). */
  public List<SettlementPerformanceRow> settlementPerformance(LocalDate from, LocalDate to) {
    return settlementPerformance(from, to, null);
  }

  /** Tahsilat/ödeme performansı; 12.8: {@code companyId} doluysa yalnız o şirket. */
  public List<SettlementPerformanceRow> settlementPerformance(
      LocalDate from, LocalDate to, UUID companyId) {
    scope.requireAll("SETTLEMENT_PERFORMANCE");
    if (companyId != null) {
      scope.requireCompanyVisible(companyId);
    }
    ensurePeriod(from, to);
    Query query =
        companyQuery(
            """
            select currency,
              coalesce(sum(amount) filter (where type = 'COLLECTION'), 0),
              coalesce(sum(amount) filter (where type = 'PAYMENT'), 0),
              count(*) filter (where type = 'COLLECTION'),
              count(*) filter (where type = 'PAYMENT')
            from settlement
            where deleted = false and status = 'POSTED'
              and settlement_date between :from and :to
              and (:allCompanies = true or company_id = :companyId)
            group by currency order by currency
            """,
            companyId);
    query.setParameter("from", from);
    query.setParameter("to", to);
    List<SettlementPerformanceRow> rows = new ArrayList<>();
    for (Object row : query.getResultList()) {
      Object[] cells = (Object[]) row;
      rows.add(
          new SettlementPerformanceRow(
              String.valueOf(cells[0]).trim(),
              money(cells[1]),
              money(cells[2]),
              ((Number) cells[3]).longValue(),
              ((Number) cells[4]).longValue()));
    }
    return rows;
  }

  /** Şirket süzgeçli sorgu (konsolidede nöbetçi; NULL UUID bağlanmaz). */
  private Query companyQuery(String sql, UUID companyId) {
    Query query = entityManager.createNativeQuery(sql);
    query.setParameter("allCompanies", companyId == null);
    query.setParameter("companyId", companyId == null ? BranchFilter.NONE : companyId);
    return query;
  }

  private Query period(String sql, LocalDate from, LocalDate to, BranchCondition branch) {
    Query query = entityManager.createNativeQuery(sql);
    query.setParameter("start", clock.startOf(from));
    query.setParameter("end", clock.startOf(to.plusDays(1)));
    if (branch.branchId() != null) {
      query.setParameter("branch", branch.branchId());
    }
    if (branch.branchIds() != null) {
      query.setParameter("branches", branch.branchIds());
    }
    if (branch.companyId() != null) {
      query.setParameter("company", branch.companyId());
    }
    return query;
  }

  private static void ensurePeriod(LocalDate from, LocalDate to) {
    if (to.isBefore(from)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_INVALID", "Bitiş tarihi başlangıçtan önce olamaz.");
    }
    if (from.plusDays(MAX_PERIOD_DAYS).isBefore(to)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_TOO_LONG", "Rapor dönemi en çok 5 yıl olabilir.");
    }
  }

  private static LocalDate date(Object value) {
    return value instanceof java.sql.Date sql ? sql.toLocalDate() : (LocalDate) value;
  }

  private static BigDecimal money(Object value) {
    return value == null
        ? BigDecimal.ZERO.setScale(MONEY_SCALE)
        : new BigDecimal(value.toString()).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
  }

  private static BigDecimal nullableMoney(Object value) {
    return value == null ? null : money(value);
  }

  private static BigDecimal percent(BigDecimal part, BigDecimal whole) {
    return whole.signum() == 0
        ? null
        : part.multiply(HUNDRED).divide(whole, MONEY_SCALE, RoundingMode.HALF_UP);
  }
}
