package org.ece.blackrose.reporting.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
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
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.fleet.domain.FleetTypes.OperationStatus;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.service.FleetRegistryService;
import org.ece.blackrose.fleet.service.FuelAllocationService;
import org.ece.blackrose.fleet.service.FuelAllocationService.LegFuel;
import org.ece.blackrose.fleet.service.VehicleOperationStatusService;
import org.ece.blackrose.fleet.web.FleetDtos.VehicleOperationResponse;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyIdentityService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.CustomerProfitReport;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.CustomerProfitRow;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.CustomerStatement;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.CustomerStatementRow;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.ExceptionKind;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.OrgProfitGroup;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.OrgProfitReport;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.OrgProfitRow;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.ProfitTonnageReport;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.ProfitTonnageRow;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.PunctualityReport;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.PunctualityRow;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.QuoteConversionReport;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.QuoteConversionRow;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.QuoteOutcome;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.ShipmentExceptionReport;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.ShipmentExceptionRow;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.TonnageGroup;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.TransitQuotaReport;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.TransitQuotaRow;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.TripDumpReport;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.TripDumpRow;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.TripReportKind;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.VehicleDailyReport;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.VehicleDailyRow;
import org.ece.blackrose.reporting.web.ShipmentReportDtos.VehicleDailyStatusCount;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.service.ProfitBasis;
import org.ece.blackrose.shipment.service.ProfitBasis.LegShare;
import org.ece.blackrose.shipment.service.ProfitBasis.ShipmentProfit;
import org.ece.blackrose.shipment.service.TripCharges;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sefer ve müşteri raporları (P8-B6; R.10, R.12, R.14, R.21, R.75, R.76, R.77, R.78, R.81).
 * Kârlılık rakamı her yerde {@link ProfitBasis}'ten (P8-B5) gelir; gider KDV hariç tek taban, gelir
 * = faturalı + tahmini. Ortak süzgeç: tarih (planlanan yükleme), şirket, iş yeri, müşteri,
 * araç/dorse, sefer durumu. Kapsam sunucuda {@link BranchScopeService} ile uygulanır; kiracı geneli
 * raporlar (teklif, geçiş kotası) LIMITED kullanıcıya kapalıdır. Mali sütunlar {@code
 * FINANCIAL_VIEW} yoksa null'dır ve dışa aktarıma hiç girmez.
 */
@Service
@Transactional(readOnly = true)
public class ShipmentReportService {

  private static final int MAX_PERIOD_DAYS = 1830;
  private static final int MONEY_SCALE = 2;
  private static final int DAYS_SCALE = 1;
  private static final BigDecimal HUNDRED = new BigDecimal("100");
  private static final String UNASSIGNED = "Atanmamış";
  private static final String CARRIER_PREFIX = "Taşeron: ";
  private static final int VEHICLE_LIMIT = 5000;

  /** Ortak süzgeç; boş alan süzmez. */
  public record ReportFilter(
      LocalDate from,
      LocalDate to,
      UUID companyId,
      UUID branchId,
      UUID accountId,
      UUID vehicleId,
      ShipmentStatus status) {}

  private static final String PROFIT_MODE = "and s.status <> 'QUOTED'";
  private static final String LIFECYCLE_MODE = "and s.status not in ('QUOTED', 'CANCELLED')";
  private static final String EXCEPTION_MODE =
      """
      and (s.status = 'CANCELLED'
        or (s.status = 'PLANNED' and not exists (
          select 1 from shipment_leg l
          where l.shipment_id = s.id and l.deleted = false
            and (l.vehicle_id is not null or l.carrier_account_id is not null))))
      """;

  private static final String FACTS =
      """
      select s.id, s.number, s.status, s.account_id, a.name, s.branch_id, b.name, b.company_id,
        co.title, bg.id, bg.name, s.origin, s.destination, s.planned_pickup, s.planned_delivery,
        (select string_agg(distinct v.plate, ', ') from shipment_leg l
           join vehicle v on v.id = l.vehicle_id
           where l.shipment_id = s.id and l.deleted = false) as vehicles,
        (select string_agg(distinct v.plate, ', ') from shipment_leg l
           join vehicle v on v.id = l.trailer_id
           where l.shipment_id = s.id and l.deleted = false) as trailers,
        (select string_agg(distinct d.full_name, ', ') from shipment_leg l
           join driver d on d.id = l.driver_id
           where l.shipment_id = s.id and l.deleted = false) as drivers,
        (select string_agg(distinct ca.name, ', ') from shipment_leg l
           join account ca on ca.id = l.carrier_account_id
           where l.shipment_id = s.id and l.deleted = false) as carriers,
        (select string_agg(c.description, ', ') from shipment_cargo c
           where c.shipment_id = s.id and c.deleted = false) as cargo,
        (select sum(c.weight_kg) / 1000 from shipment_cargo c
           where c.shipment_id = s.id and c.deleted = false) as tonnage,
        (select min(e.created_at) from shipment_event e
           where e.shipment_id = s.id and e.deleted = false and e.type = 'STATUS'
             and e.to_status = 'LOADED') as actual_pickup,
        p.delivered_at,
        (select e.message from shipment_event e
           where e.shipment_id = s.id and e.deleted = false and e.type = 'STATUS'
             and e.to_status = 'CANCELLED'
           order by e.created_at desc limit 1) as cancel_note
      from shipment s
      join account a on a.id = s.account_id
      join branch b on b.id = s.branch_id
      left join company co on co.id = b.company_id
      left join branch_group bg on bg.id = b.branch_group_id
      left join proof_of_delivery p on p.shipment_id = s.id and p.deleted = false
      where s.deleted = false and s.planned_pickup >= :start and s.planned_pickup < :end
      """;

  /** Sefer satırı (tek sorgu). */
  private record Fact(
      UUID id,
      String number,
      ShipmentStatus status,
      UUID accountId,
      String accountName,
      UUID branchId,
      String branchName,
      UUID companyId,
      String companyTitle,
      UUID groupId,
      String groupName,
      String origin,
      String destination,
      Instant plannedPickup,
      Instant plannedDelivery,
      String vehicles,
      String trailers,
      String drivers,
      String carriers,
      String cargo,
      BigDecimal tonnage,
      Instant actualPickup,
      Instant deliveredAt,
      String cancelNote) {

    String route() {
      return origin + " → " + destination;
    }
  }

  /** Kırılım birikimi. */
  private static final class Bucket {
    private final String key;
    private final String label;
    private final Set<UUID> shipments = new HashSet<>();
    private BigDecimal tonnage = BigDecimal.ZERO;
    private BigDecimal revenue = BigDecimal.ZERO;
    private BigDecimal cost = BigDecimal.ZERO;
    private BigDecimal fuelLiters = BigDecimal.ZERO;
    private BigDecimal fuelKm = BigDecimal.ZERO;

    private Bucket(String key, String label) {
      this.key = key;
      this.label = label;
    }

    private void add(UUID id, BigDecimal tonnagePart, BigDecimal revenuePart, BigDecimal costPart) {
      shipments.add(id);
      tonnage = tonnage.add(tonnagePart);
      revenue = revenue.add(revenuePart);
      cost = cost.add(costPart);
    }

    private void addFuel(LegFuel legFuel) {
      if (legFuel != null) {
        fuelLiters = fuelLiters.add(legFuel.liters());
        fuelKm = fuelKm.add(legFuel.km());
      }
    }
  }

  @PersistenceContext private EntityManager entityManager;
  private final TenantClock clock;
  private final BranchScopeService scope;
  private final ProfitBasis profitBasis;
  private final FleetRegistryService registry;
  private final VehicleOperationStatusService operations;
  private final ShipmentRepository shipments;
  private final TripCharges tripCharges;
  private final FuelAllocationService fuel;
  private final CompanyResolver companies;
  private final CompanyIdentityService identities;

  public ShipmentReportService(
      TenantClock clock,
      BranchScopeService scope,
      ProfitBasis profitBasis,
      FleetRegistryService registry,
      VehicleOperationStatusService operations,
      ShipmentRepository shipments,
      TripCharges tripCharges,
      FuelAllocationService fuel,
      CompanyResolver companies,
      CompanyIdentityService identities) {
    this.identities = identities;
    this.fuel = fuel;
    this.companies = companies;
    this.shipments = shipments;
    this.tripCharges = tripCharges;
    this.clock = clock;
    this.scope = scope;
    this.profitBasis = profitBasis;
    this.registry = registry;
    this.operations = operations;
  }

  // ---------------------------------------------------------------- R.10 sefer dökümü

  public TripDumpReport trips(ReportFilter filter) {
    List<Fact> facts = facts(filter, PROFIT_MODE);
    Map<UUID, ShipmentProfit> profit = profitOf(facts);
    boolean money = FinancialMask.visible();
    // R.15 (P9-B2): bekleme saati, saat ücreti ve müşteri masrafları (seferin para biriminde).
    Map<UUID, Shipment> trips = new HashMap<>();
    shipments
        .findAllById(facts.stream().map(Fact::id).toList())
        .forEach(trip -> trips.put(trip.getId(), trip));
    Map<UUID, List<TripCharges.Charge>> extras = tripCharges.of(trips.values());
    BigDecimal tonnage = BigDecimal.ZERO;
    BigDecimal revenue = BigDecimal.ZERO;
    BigDecimal cost = BigDecimal.ZERO;
    List<TripDumpRow> rows = new ArrayList<>();
    for (Fact fact : facts) {
      ShipmentProfit p = profit.get(fact.id());
      BigDecimal rowRevenue = p == null ? null : p.revenueTl();
      BigDecimal rowCost = p == null ? null : p.costTl();
      BigDecimal rowMargin = p == null ? null : p.marginTl();
      tonnage = tonnage.add(nz(fact.tonnage()));
      revenue = revenue.add(nz(rowRevenue));
      cost = cost.add(nz(rowCost));
      Shipment trip = trips.get(fact.id());
      List<TripCharges.Charge> charges = extras.getOrDefault(fact.id(), List.of());
      rows.add(
          new TripDumpRow(
              fact.id(),
              fact.number(),
              fact.status(),
              fact.plannedPickup(),
              fact.accountName(),
              vehicleText(fact),
              fact.trailers(),
              fact.drivers(),
              fact.route(),
              fact.cargo(),
              fact.tonnage(),
              money ? rowRevenue : null,
              money ? rowCost : null,
              money ? rowMargin : null,
              trip == null ? null : trip.getWaitingHours(),
              money && trip != null ? trip.getWaitingHourlyRate() : null,
              money && trip != null ? TripCharges.waitingAmount(trip) : null,
              money ? TripCharges.stopTotal(charges) : null,
              trip == null ? null : trip.getCurrency()));
    }
    return new TripDumpReport(
        rows,
        tonnage,
        money ? revenue : null,
        money ? cost : null,
        money ? revenue.subtract(cost) : null);
  }

  // ------------------------------------------------ R.12 kırılımlı kârlılık ve tonaj

  public ProfitTonnageReport profitTonnage(ReportFilter filter, TonnageGroup group) {
    List<Fact> facts = facts(filter, PROFIT_MODE);
    Map<UUID, ShipmentProfit> profit = profitOf(facts);
    Map<String, Bucket> buckets = new LinkedHashMap<>();
    Names names =
        group == TonnageGroup.VEHICLE || group == TonnageGroup.DRIVER ? names(profit) : null;
    // P9-B9: km başına yakıt, FuelAllocationService'in etap paylarından (hiçbir sonuç saklanmaz).
    Map<UUID, LegFuel> legFuel = legFuel(profit.values(), filter);
    for (Fact fact : facts) {
      ShipmentProfit p = profit.get(fact.id());
      if (p == null || ignorable(p)) {
        continue;
      }
      switch (group) {
        case CUSTOMER ->
            whole(buckets, fact.accountId().toString(), fact.accountName(), fact, p, legFuel);
        case ROUTE -> whole(buckets, fact.route(), fact.route(), fact, p, legFuel);
        case MONTH -> {
          String month = YearMonth.from(clock.dateOf(fact.plannedPickup())).toString();
          whole(buckets, month, month, fact, p, legFuel);
        }
        case TONNAGE_CLASS -> {
          String tonnageClass = tonnageClass(fact.tonnage());
          whole(buckets, tonnageClass, tonnageClass, fact, p, legFuel);
        }
        case PICKUP_POINT -> whole(buckets, fact.origin(), fact.origin(), fact, p, legFuel);
        case DELIVERY_POINT ->
            whole(buckets, fact.destination(), fact.destination(), fact, p, legFuel);
        case VEHICLE, DRIVER ->
            addLegs(buckets, fact, p, names, group == TonnageGroup.DRIVER, legFuel);
      }
    }
    List<ProfitTonnageRow> rows = new ArrayList<>();
    BigDecimal tonnage = BigDecimal.ZERO;
    BigDecimal revenue = BigDecimal.ZERO;
    BigDecimal cost = BigDecimal.ZERO;
    BigDecimal fuelLiters = BigDecimal.ZERO;
    BigDecimal fuelKm = BigDecimal.ZERO;
    boolean money = FinancialMask.visible();
    List<Bucket> sorted =
        buckets.values().stream()
            .sorted(
                money
                    ? Comparator.comparing((Bucket b) -> b.revenue)
                        .reversed()
                        .thenComparing(b -> b.label)
                    : Comparator.comparing((Bucket b) -> b.label))
            .toList();
    for (Bucket bucket : sorted) {
      tonnage = tonnage.add(bucket.tonnage);
      revenue = revenue.add(bucket.revenue);
      cost = cost.add(bucket.cost);
      fuelLiters = fuelLiters.add(bucket.fuelLiters);
      fuelKm = fuelKm.add(bucket.fuelKm);
      BigDecimal margin = bucket.revenue.subtract(bucket.cost);
      rows.add(
          new ProfitTonnageRow(
              bucket.key,
              bucket.label,
              bucket.shipments.size(),
              bucket.tonnage,
              money ? money(bucket.revenue) : null,
              money ? money(bucket.cost) : null,
              money ? money(margin) : null,
              money ? percent(margin, bucket.revenue) : null,
              money ? perTon(bucket.revenue, bucket.tonnage) : null,
              fuelValue(bucket.fuelLiters, bucket.fuelKm),
              fuelValue(bucket.fuelKm, bucket.fuelKm),
              perKm(bucket.fuelLiters, bucket.fuelKm)));
    }
    BigDecimal margin = revenue.subtract(cost);
    return new ProfitTonnageReport(
        rows,
        tonnage,
        money ? money(revenue) : null,
        money ? money(cost) : null,
        money ? money(margin) : null,
        money ? percent(margin, revenue) : null,
        fuelValue(fuelLiters, fuelKm),
        fuelValue(fuelKm, fuelKm),
        perKm(fuelLiters, fuelKm));
  }

  /** Bütün seferi tek kırılıma yazar; yakıt seferin etaplarının paylarının toplamıdır. */
  private static void whole(
      Map<String, Bucket> buckets,
      String key,
      String label,
      Fact fact,
      ShipmentProfit p,
      Map<UUID, LegFuel> legFuel) {
    Bucket bucket = bucket(buckets, key, label);
    bucket.add(fact.id(), nz(fact.tonnage()), nz(p.revenueTl()), p.costTl());
    for (LegShare leg : p.legs()) {
      bucket.addFuel(leg.legId() == null ? null : legFuel.get(leg.legId()));
    }
  }

  /** Dönemde etabı olan araçların etap başına yakıt payı. */
  private Map<UUID, LegFuel> legFuel(Collection<ShipmentProfit> profit, ReportFilter filter) {
    Set<UUID> vehicles = new HashSet<>();
    for (ShipmentProfit p : profit) {
      for (LegShare leg : p.legs()) {
        addIfPresent(vehicles, leg.vehicleId());
      }
    }
    return fuel.legFuel(vehicles, filter.from(), filter.to());
  }

  /** Tonaj sınıfı (P9-B9): 0-5, 5-10, 10-20, 20+ ton; tonajı olmayan ayrı sınıf. */
  static String tonnageClass(BigDecimal tonnage) {
    if (tonnage == null || tonnage.signum() <= 0) {
      return "Tonaj yok";
    }
    if (tonnage.compareTo(new BigDecimal("5")) <= 0) {
      return "0-5 ton";
    }
    if (tonnage.compareTo(BigDecimal.TEN) <= 0) {
      return "5-10 ton";
    }
    return tonnage.compareTo(new BigDecimal("20")) <= 0 ? "10-20 ton" : "20+ ton";
  }

  /** Yakıt payı yoksa (km sıfır) null; değer olduğu gibi. */
  private static BigDecimal fuelValue(BigDecimal value, BigDecimal km) {
    return km.signum() > 0 ? value : null;
  }

  private static BigDecimal perKm(BigDecimal liters, BigDecimal km) {
    return km.signum() > 0 ? liters.divide(km, 3, RoundingMode.HALF_UP) : null;
  }

  private void addLegs(
      Map<String, Bucket> buckets,
      Fact fact,
      ShipmentProfit p,
      Names names,
      boolean driver,
      Map<UUID, LegFuel> legFuel) {
    List<LegShare> legs = p.legs();
    List<BigDecimal> tonnageParts = splitEven(nz(fact.tonnage()), legs.size(), 3);
    for (int i = 0; i < legs.size(); i++) {
      LegShare leg = legs.get(i);
      String key;
      String label;
      UUID owner = driver ? leg.driverId() : leg.vehicleId();
      if (owner != null) {
        key = owner.toString();
        label = (driver ? names.drivers() : names.plates()).getOrDefault(owner, key);
      } else if (leg.carrierAccountId() != null) {
        key = "carrier:" + leg.carrierAccountId();
        label = CARRIER_PREFIX + names.accounts().getOrDefault(leg.carrierAccountId(), "?");
      } else {
        key = "-";
        label = UNASSIGNED;
      }
      BigDecimal revenue = leg.billedRevenueTl().add(nz(leg.estimatedRevenueTl()));
      Bucket bucket = bucket(buckets, key, label);
      bucket.add(fact.id(), tonnageParts.get(i), revenue, leg.costTl());
      bucket.addFuel(leg.legId() == null ? null : legFuel.get(leg.legId()));
    }
  }

  // ------------------------------------------------ P9-B9 müşteri sefer icmali

  /**
   * Müşterinin dönemdeki seferleri (teklif ve iptal hariç), faturalı/faturasız işaretiyle. Tutar
   * sefer tabanından ({@link ProfitBasis}): faturalıda faturalı gelir, faturasızda tahmini gelir.
   * Mali izin yoksa tutar ve toplamlar null.
   */
  public CustomerStatement customerStatement(ReportFilter filter) {
    if (filter.accountId() == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "STATEMENT_ACCOUNT_REQUIRED", "İcmal için müşteri seçilmelidir.");
    }
    List<Fact> facts = facts(filter, LIFECYCLE_MODE);
    Map<UUID, ShipmentProfit> profit = profitOf(facts);
    boolean money = FinancialMask.visible();
    List<CustomerStatementRow> rows = new ArrayList<>();
    BigDecimal invoiced = BigDecimal.ZERO;
    BigDecimal uninvoiced = BigDecimal.ZERO;
    long invoicedCount = 0;
    long uninvoicedCount = 0;
    for (Fact fact : facts) {
      ShipmentProfit p = profit.get(fact.id());
      boolean isInvoiced = p != null && p.invoiced();
      BigDecimal amount =
          p == null ? BigDecimal.ZERO : money(p.billedRevenueTl().add(nz(p.estimatedRevenueTl())));
      if (isInvoiced) {
        invoicedCount++;
        invoiced = invoiced.add(amount);
      } else {
        uninvoicedCount++;
        uninvoiced = uninvoiced.add(amount);
      }
      rows.add(
          new CustomerStatementRow(
              fact.id(),
              fact.number(),
              clock.dateOf(fact.plannedPickup()),
              fact.route(),
              vehicleText(fact),
              money ? amount : null,
              isInvoiced));
    }
    UUID company =
        filter.companyId() != null
            ? filter.companyId()
            : facts.isEmpty() ? companies.defaultCompanyId() : facts.get(0).companyId();
    String customer =
        facts.isEmpty()
            ? lookup("select id, name from account where id in (:ids)", Set.of(filter.accountId()))
                .getOrDefault(filter.accountId(), "-")
            : facts.get(0).accountName();
    return new CustomerStatement(
        company,
        filter.accountId(),
        customer,
        filter.from(),
        filter.to(),
        rows,
        invoicedCount,
        uninvoicedCount,
        money ? money(invoiced) : null,
        money ? money(uninvoiced) : null,
        money ? money(invoiced.add(uninvoiced)) : null);
  }

  /** İcmalın logolu PDF'i; başlık, icmalın şirketinin kimliğinden. */
  public byte[] customerStatementPdf(ReportFilter filter) {
    CustomerStatement statement = customerStatement(filter);
    return CustomerStatementPdf.render(statement, identities.of(statement.companyId()));
  }

  // ------------------------------------------------ R.14 zamanında yükleme / teslim

  public PunctualityReport punctuality(ReportFilter filter) {
    List<Fact> facts = facts(filter, LIFECYCLE_MODE);
    List<PunctualityRow> rows = new ArrayList<>();
    long pickupMeasured = 0;
    long pickupOnTime = 0;
    long deliveryMeasured = 0;
    long deliveryOnTime = 0;
    long lateMinutes = 0;
    long lateCount = 0;
    for (Fact fact : facts) {
      Long pickupDelay = delay(fact.plannedPickup(), fact.actualPickup());
      Long deliveryDelay = delay(fact.plannedDelivery(), fact.deliveredAt());
      if (pickupDelay != null) {
        pickupMeasured++;
        pickupOnTime += pickupDelay <= 0 ? 1 : 0;
      }
      if (deliveryDelay != null) {
        deliveryMeasured++;
        deliveryOnTime += deliveryDelay <= 0 ? 1 : 0;
        if (deliveryDelay > 0) {
          lateMinutes += deliveryDelay;
          lateCount++;
        }
      }
      rows.add(
          new PunctualityRow(
              fact.id(),
              fact.number(),
              fact.status(),
              fact.accountName(),
              fact.route(),
              fact.plannedPickup(),
              fact.actualPickup(),
              pickupDelay,
              fact.plannedDelivery(),
              fact.deliveredAt(),
              deliveryDelay));
    }
    return new PunctualityReport(
        rows,
        pickupMeasured,
        pickupOnTime,
        percent(BigDecimal.valueOf(pickupOnTime), BigDecimal.valueOf(pickupMeasured)),
        deliveryMeasured,
        deliveryOnTime,
        percent(BigDecimal.valueOf(deliveryOnTime), BigDecimal.valueOf(deliveryMeasured)),
        lateCount == 0
            ? null
            : BigDecimal.valueOf(lateMinutes)
                .divide(BigDecimal.valueOf(lateCount), DAYS_SCALE, RoundingMode.HALF_UP));
  }

  private static Long delay(Instant planned, Instant actual) {
    return planned == null || actual == null ? null : Duration.between(planned, actual).toMinutes();
  }

  // ------------------------------------------------------------- R.21 teklif dönüşüm

  public QuoteConversionReport quoteConversion(ReportFilter filter) {
    ensurePeriod(filter.from(), filter.to());
    scope.requireAll("QUOTE_CONVERSION");
    if (filter.companyId() != null) {
      scope.requireCompanyVisible(filter.companyId());
    }
    StringBuilder sql =
        new StringBuilder(
            """
            select q.id, q.number, q.version, a.name, q.status, q.valid_until, q.created_at,
              q.currency, q.net_amount,
              (select s.number from shipment s
                 where s.quote_id = q.id and s.deleted = false and s.status <> 'CANCELLED'
                 order by s.created_at limit 1) as shipment_number
            from quote q join account a on a.id = q.account_id
            where q.deleted = false and q.status in ('SENT', 'ACCEPTED', 'REJECTED')
              and q.created_at >= :start and q.created_at < :end
            """);
    if (filter.companyId() != null) {
      sql.append(" and q.company_id = :company");
    }
    if (filter.accountId() != null) {
      sql.append(" and q.account_id = :account");
    }
    sql.append(" order by q.created_at, q.number, q.version");
    Query query = entityManager.createNativeQuery(sql.toString());
    period(query, filter);
    if (filter.companyId() != null) {
      query.setParameter("company", filter.companyId());
    }
    if (filter.accountId() != null) {
      query.setParameter("account", filter.accountId());
    }
    query.setMaxResults(TableDownload.MAX_ROWS + 1);
    List<?> result = query.getResultList();
    TableDownload.requireWithinLimit(result.size());
    LocalDate today = clock.today();
    boolean money = FinancialMask.visible();
    List<QuoteConversionRow> rows = new ArrayList<>();
    long converted = 0;
    long accepted = 0;
    long rejected = 0;
    long expired = 0;
    long open = 0;
    for (Object row : result) {
      Object[] c = (Object[]) row;
      String status = (String) c[4];
      LocalDate validUntil = date(c[5]);
      String shipmentNumber = (String) c[9];
      QuoteOutcome outcome;
      if (shipmentNumber != null) {
        outcome = QuoteOutcome.CONVERTED;
        converted++;
      } else if ("ACCEPTED".equals(status)) {
        outcome = QuoteOutcome.ACCEPTED;
        accepted++;
      } else if ("REJECTED".equals(status)) {
        outcome = QuoteOutcome.REJECTED;
        rejected++;
      } else if (validUntil.isBefore(today)) {
        outcome = QuoteOutcome.EXPIRED;
        expired++;
      } else {
        outcome = QuoteOutcome.OPEN;
        open++;
      }
      rows.add(
          new QuoteConversionRow(
              uuid(c[0]),
              (String) c[1],
              ((Number) c[2]).intValue(),
              (String) c[3],
              outcome,
              validUntil,
              instant(c[6]),
              ((String) c[7]).trim(),
              money ? decimal(c[8]) : null,
              shipmentNumber));
    }
    long total = rows.size();
    return new QuoteConversionReport(
        rows,
        total,
        converted,
        accepted,
        rejected,
        expired,
        open,
        percent(BigDecimal.valueOf(converted), BigDecimal.valueOf(total)));
  }

  // ------------------------------------------ R.75 müşteri kârlılığı ve tahsil davranışı

  /** Fatura başına tahsilat özeti (müşteri toplamı için). */
  private static final class Collected {
    private String name;
    private long invoices;
    private BigDecimal invoiced = BigDecimal.ZERO;
    private BigDecimal collected = BigDecimal.ZERO;
    private BigDecimal paid = BigDecimal.ZERO;
    private BigDecimal dayAmount = BigDecimal.ZERO;
    private BigDecimal delayAmount = BigDecimal.ZERO;
    private long overdueInvoices;
    private BigDecimal overdue = BigDecimal.ZERO;
  }

  public CustomerProfitReport customerProfitability(ReportFilter filter) {
    List<Fact> facts = facts(filter, PROFIT_MODE);
    Map<UUID, ShipmentProfit> profit = profitOf(facts);
    Map<UUID, Bucket> byAccount = new LinkedHashMap<>();
    Map<UUID, String> accountNames = new HashMap<>();
    for (Fact fact : facts) {
      ShipmentProfit p = profit.get(fact.id());
      if (p == null || ignorable(p)) {
        continue;
      }
      accountNames.put(fact.accountId(), fact.accountName());
      byAccount
          .computeIfAbsent(fact.accountId(), k -> new Bucket(k.toString(), fact.accountName()))
          .add(fact.id(), nz(fact.tonnage()), nz(p.revenueTl()), p.costTl());
    }
    Map<UUID, Collected> collections = collections(filter);
    Set<UUID> accounts = new HashSet<>(byAccount.keySet());
    accounts.addAll(collections.keySet());
    boolean money = FinancialMask.visible();
    List<CustomerProfitRow> rows = new ArrayList<>();
    BigDecimal revenue = BigDecimal.ZERO;
    BigDecimal cost = BigDecimal.ZERO;
    BigDecimal invoicedTotal = BigDecimal.ZERO;
    BigDecimal overdueTotal = BigDecimal.ZERO;
    for (UUID account : accounts) {
      Bucket bucket = byAccount.get(account);
      Collected col = collections.get(account);
      String name = bucket != null ? bucket.label : col.name;
      BigDecimal rowRevenue = bucket == null ? BigDecimal.ZERO : bucket.revenue;
      BigDecimal rowCost = bucket == null ? BigDecimal.ZERO : bucket.cost;
      BigDecimal margin = rowRevenue.subtract(rowCost);
      revenue = revenue.add(rowRevenue);
      cost = cost.add(rowCost);
      if (col != null) {
        invoicedTotal = invoicedTotal.add(col.invoiced);
        overdueTotal = overdueTotal.add(col.overdue);
      }
      rows.add(
          new CustomerProfitRow(
              account,
              name,
              bucket == null ? 0 : bucket.shipments.size(),
              money ? money(rowRevenue) : null,
              money ? money(rowCost) : null,
              money ? money(margin) : null,
              money ? percent(margin, rowRevenue) : null,
              col == null ? 0 : col.invoices,
              money && col != null ? money(col.invoiced) : money ? BigDecimal.ZERO : null,
              money && col != null ? money(col.collected) : money ? BigDecimal.ZERO : null,
              col == null ? null : days(col.dayAmount, col.paid),
              col == null ? null : days(col.delayAmount, col.paid),
              col == null ? 0 : col.overdueInvoices,
              money && col != null ? money(col.overdue) : money ? BigDecimal.ZERO : null));
    }
    rows.sort(
        money
            ? Comparator.comparing(
                    (CustomerProfitRow r) -> nz(r.revenueTl()), Comparator.reverseOrder())
                .thenComparing(CustomerProfitRow::customer)
            : Comparator.comparing(CustomerProfitRow::customer));
    BigDecimal margin = revenue.subtract(cost);
    return new CustomerProfitReport(
        rows,
        money ? money(revenue) : null,
        money ? money(cost) : null,
        money ? money(margin) : null,
        money ? money(invoicedTotal) : null,
        money ? money(overdueTotal) : null);
  }

  private Map<UUID, Collected> collections(ReportFilter filter) {
    Map<String, Object> params = new HashMap<>();
    String where = scopeClause(filter, "fi.branch_id", "fi.company_id", params);
    String sql =
        """
        select fi.account_id, a.name, fi.id, fi.due_date, fi.total_amount, fi.net_tl,
          coalesce(sum(sa.amount), 0) as paid,
          coalesce(sum(sa.amount * (st.settlement_date - fi.invoice_date)), 0) as day_amount,
          coalesce(sum(sa.amount * greatest(st.settlement_date - fi.due_date, 0)), 0)
            as delay_amount
        from freight_invoice fi
        join account a on a.id = fi.account_id
        left join (settlement_allocation sa
            join settlement st on st.id = sa.settlement_id and st.status = 'POSTED'
              and st.deleted = false and st.type = 'COLLECTION')
          on sa.freight_invoice_id = fi.id and sa.deleted = false
        where fi.deleted = false and fi.status = 'ISSUED'
          and fi.invoice_date >= :fromDate and fi.invoice_date <= :toDate
        """
            + where
            + (filter.accountId() == null ? "" : " and fi.account_id = :account")
            + " group by fi.account_id, a.name, fi.id, fi.due_date, fi.total_amount, fi.net_tl";
    Query query = entityManager.createNativeQuery(sql);
    query.setParameter("fromDate", filter.from());
    query.setParameter("toDate", filter.to());
    params.forEach(query::setParameter);
    if (filter.accountId() != null) {
      query.setParameter("account", filter.accountId());
    }
    LocalDate today = clock.today();
    Map<UUID, Collected> result = new LinkedHashMap<>();
    for (Object row : query.getResultList()) {
      Object[] c = (Object[]) row;
      Collected col = result.computeIfAbsent(uuid(c[0]), k -> new Collected());
      col.name = (String) c[1];
      LocalDate due = date(c[3]);
      BigDecimal total = decimal(c[4]);
      BigDecimal netTl = decimal(c[5]);
      BigDecimal paid = decimal(c[6]);
      BigDecimal share =
          total.signum() == 0
              ? BigDecimal.ZERO
              : paid.min(total).divide(total, 8, RoundingMode.HALF_UP);
      BigDecimal collected = netTl.multiply(share);
      col.invoices++;
      col.invoiced = col.invoiced.add(netTl);
      col.collected = col.collected.add(collected);
      col.paid = col.paid.add(paid);
      col.dayAmount = col.dayAmount.add(decimal(c[7]));
      col.delayAmount = col.delayAmount.add(decimal(c[8]));
      if (due.isBefore(today) && paid.compareTo(total) < 0) {
        col.overdueInvoices++;
        col.overdue = col.overdue.add(netTl.subtract(collected));
      }
    }
    return result;
  }

  // ------------------------------------------------------ R.76 geçiş belgesi kotası

  public TransitQuotaReport transitQuota(ReportFilter filter) {
    ensurePeriod(filter.from(), filter.to());
    scope.requireAll("TRANSIT_QUOTA");
    Query query =
        entityManager.createNativeQuery(
            """
            select rp.id, rp.number, rp.kind, rp.country, rp.valid_from, rp.valid_to, rp.quota,
              (select count(*) from permit_usage u where u.permit_id = rp.id and u.deleted = false)
                as used
            from road_permit rp
            where rp.deleted = false and rp.valid_to >= :fromDate and rp.valid_from <= :toDate
            order by rp.valid_to, rp.number
            """);
    query.setParameter("fromDate", filter.from());
    query.setParameter("toDate", filter.to());
    List<TransitQuotaRow> rows = new ArrayList<>();
    for (Object row : query.getResultList()) {
      Object[] c = (Object[]) row;
      int quota = ((Number) c[6]).intValue();
      long used = ((Number) c[7]).longValue();
      rows.add(
          new TransitQuotaRow(
              uuid(c[0]),
              (String) c[1],
              (String) c[2],
              (String) c[3],
              date(c[4]),
              date(c[5]),
              quota,
              used,
              quota - used));
    }
    String note =
        rows.isEmpty()
            ? "Bu dönemde geçerli geçiş belgesi kotası tanımlı değil. Gümrük bölümünde yol izni"
                + " (kota) kaydı açıldığında kullanım ve kalan burada görünür."
            : null;
    return new TransitQuotaReport(rows, note);
  }

  // ------------------------------------------------------- R.77 günlük araç durumu

  public VehicleDailyReport vehicleDaily(ReportFilter filter, OperationStatus wanted) {
    List<Vehicle> vehicles =
        registry.listVehicles(null, null, null, PageRequest.of(0, VEHICLE_LIMIT)).getContent();
    Map<UUID, VehicleOperationResponse> state = operations.resolve(vehicles);
    List<VehicleDailyRow> rows = new ArrayList<>();
    Map<OperationStatus, Long> counts = new LinkedHashMap<>();
    for (OperationStatus status : OperationStatus.values()) {
      counts.put(status, 0L);
    }
    for (Vehicle vehicle : vehicles) {
      VehicleOperationResponse op = state.get(vehicle.getId());
      if (op == null
          || (filter.vehicleId() != null && !filter.vehicleId().equals(vehicle.getId()))
          || (wanted != null && op.status() != wanted)) {
        continue;
      }
      counts.merge(op.status(), 1L, Long::sum);
      rows.add(
          new VehicleDailyRow(
              vehicle.getId(),
              vehicle.getPlate(),
              op.status(),
              op.location(),
              op.note(),
              op.since(),
              op.expectedAt(),
              op.expectedPlace()));
    }
    rows.sort(Comparator.comparing(VehicleDailyRow::status).thenComparing(VehicleDailyRow::plate));
    List<VehicleDailyStatusCount> list =
        counts.entrySet().stream()
            .filter(e -> e.getValue() > 0)
            .map(e -> new VehicleDailyStatusCount(e.getKey(), e.getValue()))
            .toList();
    return new VehicleDailyReport(rows, list, clock.today());
  }

  // ------------------------------------------------- R.78 planlanmamış yük ve iptaller

  public ShipmentExceptionReport exceptions(ReportFilter filter) {
    List<Fact> facts = facts(filter, EXCEPTION_MODE);
    Map<UUID, ShipmentProfit> profit =
        profitOf(facts.stream().filter(f -> f.status() == ShipmentStatus.CANCELLED).toList());
    boolean money = FinancialMask.visible();
    List<ShipmentExceptionRow> rows = new ArrayList<>();
    long unplanned = 0;
    long cancelled = 0;
    BigDecimal fee = BigDecimal.ZERO;
    BigDecimal cost = BigDecimal.ZERO;
    for (Fact fact : facts) {
      ShipmentProfit p = profit.get(fact.id());
      boolean isCancelled = fact.status() == ShipmentStatus.CANCELLED;
      if (isCancelled) {
        cancelled++;
      } else {
        unplanned++;
      }
      BigDecimal rowFee = p == null ? null : p.billedRevenueTl();
      BigDecimal rowCost = p == null ? null : p.costTl();
      fee = fee.add(nz(rowFee));
      cost = cost.add(nz(rowCost));
      rows.add(
          new ShipmentExceptionRow(
              fact.id(),
              fact.number(),
              isCancelled ? ExceptionKind.CANCELLED : ExceptionKind.UNPLANNED,
              fact.status(),
              fact.accountName(),
              fact.route(),
              fact.plannedPickup(),
              fact.cancelNote(),
              money ? rowFee : null,
              money ? rowCost : null));
    }
    return new ShipmentExceptionReport(
        rows, unplanned, cancelled, money ? money(fee) : null, money ? money(cost) : null);
  }

  // ------------------------------------------ R.81 şirket / şube / iş yeri kârlılığı

  public OrgProfitReport orgProfitability(ReportFilter filter, OrgProfitGroup group) {
    List<Fact> facts = facts(filter, PROFIT_MODE);
    Map<UUID, ShipmentProfit> profit = profitOf(facts);
    Map<String, Bucket> buckets = new LinkedHashMap<>();
    for (Fact fact : facts) {
      ShipmentProfit p = profit.get(fact.id());
      if (p == null || ignorable(p)) {
        continue;
      }
      Bucket bucket =
          switch (group) {
            case COMPANY ->
                bucket(
                    buckets,
                    String.valueOf(fact.companyId()),
                    fact.companyTitle() == null ? UNASSIGNED : fact.companyTitle());
            case BRANCH_GROUP ->
                bucket(
                    buckets,
                    fact.groupId() == null ? "-" : fact.groupId().toString(),
                    fact.groupName() == null ? "Şubesiz" : fact.groupName());
            case BRANCH -> bucket(buckets, fact.branchId().toString(), fact.branchName());
          };
      bucket.add(fact.id(), nz(fact.tonnage()), nz(p.revenueTl()), p.costTl());
    }
    boolean money = FinancialMask.visible();
    BigDecimal revenue = BigDecimal.ZERO;
    BigDecimal cost = BigDecimal.ZERO;
    List<OrgProfitRow> rows = new ArrayList<>();
    for (Bucket bucket :
        buckets.values().stream()
            .sorted(Comparator.comparing((Bucket b) -> b.label).thenComparing(b -> b.key))
            .toList()) {
      revenue = revenue.add(bucket.revenue);
      cost = cost.add(bucket.cost);
      BigDecimal margin = bucket.revenue.subtract(bucket.cost);
      rows.add(
          new OrgProfitRow(
              bucket.key,
              bucket.label,
              bucket.shipments.size(),
              bucket.tonnage,
              money ? money(bucket.revenue) : null,
              money ? money(bucket.cost) : null,
              money ? money(margin) : null,
              money ? percent(margin, bucket.revenue) : null));
    }
    BigDecimal margin = revenue.subtract(cost);
    return new OrgProfitReport(
        rows,
        money ? money(revenue) : null,
        money ? money(cost) : null,
        money ? money(margin) : null,
        money ? percent(margin, revenue) : null);
  }

  // ------------------------------------------------------------------ dışa aktarım

  /** Rapor tablosu (P6-B7 sözleşmesi: tüm satırlar, tutar sütunları maskeli oturumda yok). */
  public Table exportTable(
      TripReportKind kind, ReportFilter filter, TonnageGroup tonnage, OrgProfitGroup org) {
    String subtitle = filter.from() + " - " + filter.to();
    boolean money = FinancialMask.visible();
    return switch (kind) {
      case TRIPS -> tripsTable(trips(filter), subtitle, money);
      case PROFIT_TONNAGE ->
          profitTonnageTable(
              profitTonnage(filter, tonnage == null ? TonnageGroup.CUSTOMER : tonnage),
              subtitle,
              money);
      case PUNCTUALITY -> punctualityTable(punctuality(filter), subtitle);
      case QUOTE_CONVERSION -> quoteTable(quoteConversion(filter), subtitle, money);
      case CUSTOMER_PROFITABILITY -> customerTable(customerProfitability(filter), subtitle, money);
      case TRANSIT_QUOTA -> quotaTable(transitQuota(filter), subtitle);
      case VEHICLE_DAILY -> vehicleTable(vehicleDaily(filter, null));
      case EXCEPTIONS -> exceptionTable(exceptions(filter), subtitle, money);
      case ORG_PROFITABILITY ->
          orgTable(
              orgProfitability(filter, org == null ? OrgProfitGroup.COMPANY : org),
              subtitle,
              money);
    };
  }

  private static Table tripsTable(TripDumpReport report, String subtitle, boolean money) {
    List<String> headers =
        new ArrayList<>(
            List.of(
                "Sefer no",
                "Durum",
                "Tarih",
                "Müşteri",
                "Araç",
                "Dorse",
                "Sürücü",
                "Güzergâh",
                "Yük",
                "Tonaj"));
    if (money) {
      headers.addAll(List.of("Gelir (TL)", "Gider (TL)", "Kâr (TL)"));
    }
    // R.15 (P9-B2): bekleme ve müşteri masrafları sona eklenir (önceki sütun sırası korunur).
    headers.add("Bekleme (saat)");
    if (money) {
      headers.addAll(List.of("Saat ücreti", "Bekleme tutarı", "Durak masrafı", "Para birimi"));
    }
    List<List<Object>> rows = new ArrayList<>();
    for (TripDumpRow r : report.rows()) {
      List<Object> cells =
          cells(
              r.number(),
              statusText(r.status()),
              r.plannedPickup() == null ? null : r.plannedPickup().toString(),
              r.customer(),
              r.vehicle(),
              r.trailer(),
              r.driver(),
              r.route(),
              r.cargo(),
              r.tonnage());
      if (money) {
        cells.addAll(cells(r.revenueTl(), r.costTl(), r.marginTl()));
      }
      cells.add(r.waitingHours());
      if (money) {
        cells.addAll(
            cells(r.waitingHourlyRate(), r.waitingAmount(), r.stopCharges(), r.currency()));
      }
      rows.add(cells);
    }
    if (money) {
      rows.add(
          cells(
              "Toplam",
              null,
              null,
              null,
              null,
              null,
              null,
              null,
              null,
              report.tonnage(),
              report.revenueTl(),
              report.costTl(),
              report.marginTl()));
    }
    return new Table("Sefer dökümü", subtitle, headers, rows);
  }

  private static Table profitTonnageTable(
      ProfitTonnageReport report, String subtitle, boolean money) {
    List<String> headers = new ArrayList<>(List.of("Kırılım", "Sefer", "Tonaj"));
    if (money) {
      headers.addAll(
          List.of("Gelir (TL)", "Gider (TL)", "Kâr (TL)", "Kâr %", "Ton başı gelir (TL)"));
    }
    headers.addAll(List.of("Yakıt (L)", "Yakıt km", "L/km"));
    List<List<Object>> rows = new ArrayList<>();
    for (ProfitTonnageRow r : report.rows()) {
      List<Object> cells = cells(r.label(), r.shipments(), r.tonnage());
      if (money) {
        cells.addAll(
            cells(r.revenueTl(), r.costTl(), r.marginTl(), r.marginPercent(), r.revenuePerTonTl()));
      }
      cells.addAll(cells(r.fuelLiters(), r.fuelKm(), r.fuelLitersPerKm()));
      rows.add(cells);
    }
    if (money) {
      rows.add(
          cells(
              "Toplam",
              null,
              report.tonnage(),
              report.revenueTl(),
              report.costTl(),
              report.marginTl(),
              report.marginPercent(),
              null,
              report.fuelLiters(),
              report.fuelKm(),
              report.fuelLitersPerKm()));
    }
    return new Table("Kırılımlı kârlılık ve tonaj", subtitle, headers, rows);
  }

  private static Table punctualityTable(PunctualityReport report, String subtitle) {
    List<List<Object>> rows = new ArrayList<>();
    for (PunctualityRow r : report.rows()) {
      rows.add(
          cells(
              r.number(),
              r.customer(),
              r.route(),
              text(r.plannedPickup()),
              text(r.actualPickup()),
              r.pickupDelayMinutes(),
              text(r.plannedDelivery()),
              text(r.actualDelivery()),
              r.deliveryDelayMinutes()));
    }
    return new Table(
        "Zamanında yükleme ve teslim",
        subtitle,
        List.of(
            "Sefer no",
            "Müşteri",
            "Güzergâh",
            "Planlanan yükleme",
            "Gerçek yükleme",
            "Yükleme gecikmesi (dk)",
            "Planlanan teslim",
            "Gerçek teslim",
            "Teslim gecikmesi (dk)"),
        rows);
  }

  private static Table quoteTable(QuoteConversionReport report, String subtitle, boolean money) {
    List<String> headers =
        new ArrayList<>(List.of("Teklif no", "Sürüm", "Müşteri", "Sonuç", "Geçerlilik", "Sefer"));
    if (money) {
      headers.addAll(List.of("Para birimi", "Net tutar"));
    }
    List<List<Object>> rows = new ArrayList<>();
    for (QuoteConversionRow r : report.rows()) {
      List<Object> cells =
          cells(
              r.number(),
              (long) r.version(),
              r.customer(),
              outcomeText(r.outcome()),
              text(r.validUntil()),
              r.shipmentNumber());
      if (money) {
        cells.addAll(cells(r.currency(), r.netAmount()));
      }
      rows.add(cells);
    }
    return new Table("Teklif dönüşümü", subtitle, headers, rows);
  }

  private static Table customerTable(CustomerProfitReport report, String subtitle, boolean money) {
    List<String> headers = new ArrayList<>(List.of("Müşteri", "Sefer"));
    if (money) {
      headers.addAll(List.of("Gelir (TL)", "Gider (TL)", "Kâr (TL)", "Kâr %"));
    }
    headers.add("Fatura");
    if (money) {
      headers.addAll(List.of("Faturalanan (TL)", "Tahsil edilen (TL)"));
    }
    headers.addAll(List.of("Ort. tahsil günü", "Ort. gecikme günü", "Vadesi geçen fatura"));
    if (money) {
      headers.add("Vadesi geçen (TL)");
    }
    List<List<Object>> rows = new ArrayList<>();
    for (CustomerProfitRow r : report.rows()) {
      List<Object> cells = cells(r.customer(), r.shipments());
      if (money) {
        cells.addAll(cells(r.revenueTl(), r.costTl(), r.marginTl(), r.marginPercent()));
      }
      cells.add(r.invoices());
      if (money) {
        cells.addAll(cells(r.invoicedTl(), r.collectedTl()));
      }
      cells.addAll(cells(r.averageCollectionDays(), r.averageDelayDays(), r.overdueInvoices()));
      if (money) {
        cells.add(r.overdueTl());
      }
      rows.add(cells);
    }
    return new Table("Müşteri kârlılığı ve tahsil davranışı", subtitle, headers, rows);
  }

  private static Table quotaTable(TransitQuotaReport report, String subtitle) {
    List<List<Object>> rows = new ArrayList<>();
    for (TransitQuotaRow r : report.rows()) {
      rows.add(
          cells(
              r.number(),
              r.kind(),
              r.country(),
              text(r.validFrom()),
              text(r.validTo()),
              (long) r.quota(),
              r.used(),
              r.remaining()));
    }
    String title = report.note() == null ? "Geçiş belgesi kotası" : "Geçiş belgesi kotası (boş)";
    return new Table(
        title,
        report.note() == null ? subtitle : report.note(),
        List.of("Belge no", "Tür", "Ülke", "Başlangıç", "Bitiş", "Kota", "Kullanılan", "Kalan"),
        rows);
  }

  private static Table vehicleTable(VehicleDailyReport report) {
    List<List<Object>> rows = new ArrayList<>();
    for (VehicleDailyRow r : report.rows()) {
      rows.add(
          cells(
              r.plate(),
              operationText(r.status()),
              r.location(),
              r.note(),
              text(r.since()),
              text(r.expectedAt()),
              r.expectedPlace()));
    }
    return new Table(
        "Günlük araç durumu",
        String.valueOf(report.date()),
        List.of("Plaka", "Durum", "Konum", "Not", "Tarihten beri", "Beklenen varış", "Varış yeri"),
        rows);
  }

  private static Table exceptionTable(
      ShipmentExceptionReport report, String subtitle, boolean money) {
    List<String> headers =
        new ArrayList<>(
            List.of("Sefer no", "Tür", "Müşteri", "Güzergâh", "Planlanan yükleme", "Not"));
    if (money) {
      headers.addAll(List.of("İptal bedeli (TL)", "Gider (TL)"));
    }
    List<List<Object>> rows = new ArrayList<>();
    for (ShipmentExceptionRow r : report.rows()) {
      List<Object> cells =
          cells(
              r.number(),
              r.kind() == ExceptionKind.CANCELLED ? "İptal" : "Planlanmamış",
              r.customer(),
              r.route(),
              text(r.plannedPickup()),
              r.note());
      if (money) {
        cells.addAll(cells(r.cancellationFeeTl(), r.costTl()));
      }
      rows.add(cells);
    }
    return new Table("Planlanmamış yük ve iptaller", subtitle, headers, rows);
  }

  private static Table orgTable(OrgProfitReport report, String subtitle, boolean money) {
    List<String> headers = new ArrayList<>(List.of("Kırılım", "Sefer", "Tonaj"));
    if (money) {
      headers.addAll(List.of("Gelir (TL)", "Gider (TL)", "Kâr (TL)", "Kâr %"));
    }
    List<List<Object>> rows = new ArrayList<>();
    for (OrgProfitRow r : report.rows()) {
      List<Object> cells = cells(r.label(), r.shipments(), r.tonnage());
      if (money) {
        cells.addAll(cells(r.revenueTl(), r.costTl(), r.marginTl(), r.marginPercent()));
      }
      rows.add(cells);
    }
    if (money) {
      rows.add(
          cells(
              "Toplam",
              null,
              null,
              report.revenueTl(),
              report.costTl(),
              report.marginTl(),
              report.marginPercent()));
    }
    return new Table("Şirket, şube ve iş yeri kârlılığı", subtitle, headers, rows);
  }

  // ------------------------------------------------------------------- sorgu altyapısı

  private List<Fact> facts(ReportFilter filter, String mode) {
    ensurePeriod(filter.from(), filter.to());
    Map<String, Object> params = new HashMap<>();
    StringBuilder sql = new StringBuilder(FACTS).append(' ').append(mode).append(' ');
    sql.append(scopeClause(filter, "s.branch_id", "b.company_id", params));
    if (filter.accountId() != null) {
      sql.append(" and s.account_id = :account");
      params.put("account", filter.accountId());
    }
    if (filter.vehicleId() != null) {
      sql.append(
          " and exists (select 1 from shipment_leg lv where lv.shipment_id = s.id"
              + " and lv.deleted = false and (lv.vehicle_id = :vehicle or lv.trailer_id = :vehicle))");
      params.put("vehicle", filter.vehicleId());
    }
    if (filter.status() != null) {
      sql.append(" and s.status = :status");
      params.put("status", filter.status().name());
    }
    sql.append(" order by s.planned_pickup, s.number");
    Query query = entityManager.createNativeQuery(sql.toString());
    period(query, filter);
    params.forEach(query::setParameter);
    query.setMaxResults(TableDownload.MAX_ROWS + 1);
    List<?> result = query.getResultList();
    TableDownload.requireWithinLimit(result.size());
    List<Fact> facts = new ArrayList<>();
    for (Object row : result) {
      Object[] c = (Object[]) row;
      facts.add(
          new Fact(
              uuid(c[0]),
              (String) c[1],
              ShipmentStatus.valueOf((String) c[2]),
              uuid(c[3]),
              (String) c[4],
              uuid(c[5]),
              (String) c[6],
              uuid(c[7]),
              (String) c[8],
              uuid(c[9]),
              (String) c[10],
              (String) c[11],
              (String) c[12],
              instant(c[13]),
              instant(c[14]),
              (String) c[15],
              (String) c[16],
              (String) c[17],
              (String) c[18],
              (String) c[19],
              c[20] == null ? null : decimal(c[20]).setScale(3, RoundingMode.HALF_UP),
              instant(c[21]),
              instant(c[22]),
              (String) c[23]));
    }
    return facts;
  }

  /** Şirket, iş yeri kapsamı ve süzgeci; yalnız sabit kolon adları birleştirilir. */
  private String scopeClause(
      ReportFilter filter, String branchColumn, String companyColumn, Map<String, Object> params) {
    BranchFilter branch =
        scope.filter(
            filter.companyId(), filter.branchId() == null ? null : List.of(filter.branchId()));
    StringBuilder clause = new StringBuilder();
    if (branch.companyId() != null) {
      clause.append(" and ").append(companyColumn).append(" = :company");
      params.put("company", branch.companyId());
    }
    if (!branch.allBranches()) {
      clause.append(" and ").append(branchColumn).append(" in (:branches)");
      params.put("branches", branch.branchIds());
    }
    return clause.toString();
  }

  private void period(Query query, ReportFilter filter) {
    query.setParameter("start", clock.startOf(filter.from()));
    query.setParameter("end", clock.startOf(filter.to().plusDays(1)));
  }

  private Map<UUID, ShipmentProfit> profitOf(List<Fact> facts) {
    Map<UUID, ShipmentProfit> result = new HashMap<>();
    profitBasis
        .ofIds(facts.stream().map(Fact::id).toList())
        .forEach(p -> result.put(p.shipmentId(), p));
    return result;
  }

  /**
   * İptal edilen ve ne gideri ne faturası olan sefer kârlılık satırı sayılmaz (ReportService ile
   * aynı).
   */
  private static boolean ignorable(ShipmentProfit p) {
    return p.cancelled() && p.billedRevenueTl().signum() == 0 && p.costTl().signum() == 0;
  }

  private record Names(
      Map<UUID, String> plates, Map<UUID, String> drivers, Map<UUID, String> accounts) {}

  private Names names(Map<UUID, ShipmentProfit> profit) {
    Set<UUID> vehicles = new HashSet<>();
    Set<UUID> drivers = new HashSet<>();
    Set<UUID> carriers = new HashSet<>();
    for (ShipmentProfit p : profit.values()) {
      for (LegShare leg : p.legs()) {
        addIfPresent(vehicles, leg.vehicleId());
        addIfPresent(drivers, leg.driverId());
        addIfPresent(carriers, leg.carrierAccountId());
      }
    }
    return new Names(
        lookup("select id, plate from vehicle where id in (:ids)", vehicles),
        lookup("select id, full_name from driver where id in (:ids)", drivers),
        lookup("select id, name from account where id in (:ids)", carriers));
  }

  private Map<UUID, String> lookup(String sql, Collection<UUID> ids) {
    Map<UUID, String> result = new HashMap<>();
    if (ids.isEmpty()) {
      return result;
    }
    Query query = entityManager.createNativeQuery(sql);
    query.setParameter("ids", ids);
    for (Object row : query.getResultList()) {
      Object[] c = (Object[]) row;
      result.put(uuid(c[0]), (String) c[1]);
    }
    return result;
  }

  private static void addIfPresent(Set<UUID> set, UUID id) {
    if (id != null) {
      set.add(id);
    }
  }

  private static Bucket bucket(Map<String, Bucket> buckets, String key, String label) {
    return buckets.computeIfAbsent(key, k -> new Bucket(k, label));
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

  // ---------------------------------------------------------------------- yardımcılar

  private static String vehicleText(Fact fact) {
    if (fact.vehicles() != null && fact.carriers() != null) {
      return fact.vehicles() + " / " + CARRIER_PREFIX + fact.carriers();
    }
    if (fact.vehicles() != null) {
      return fact.vehicles();
    }
    return fact.carriers() == null ? null : CARRIER_PREFIX + fact.carriers();
  }

  private static List<BigDecimal> splitEven(BigDecimal amount, int parts, int scale) {
    List<BigDecimal> result = new ArrayList<>();
    BigDecimal allocated = BigDecimal.ZERO;
    for (int i = 0; i < parts; i++) {
      BigDecimal share =
          i == parts - 1
              ? amount.subtract(allocated)
              : amount.divide(BigDecimal.valueOf(parts), scale, RoundingMode.HALF_UP);
      result.add(share);
      allocated = allocated.add(share);
    }
    return result;
  }

  private static BigDecimal nz(BigDecimal value) {
    return value == null ? BigDecimal.ZERO : value;
  }

  private static BigDecimal money(BigDecimal value) {
    return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
  }

  private static BigDecimal percent(BigDecimal part, BigDecimal whole) {
    if (whole == null || whole.signum() == 0) {
      return null;
    }
    return part.multiply(HUNDRED).divide(whole, MONEY_SCALE, RoundingMode.HALF_UP);
  }

  private static BigDecimal perTon(BigDecimal revenue, BigDecimal tonnage) {
    return tonnage.signum() == 0 ? null : money(revenue.divide(tonnage, 6, RoundingMode.HALF_UP));
  }

  private static BigDecimal days(BigDecimal weighted, BigDecimal paid) {
    return paid.signum() == 0 ? null : weighted.divide(paid, DAYS_SCALE, RoundingMode.HALF_UP);
  }

  private static List<Object> cells(Object... values) {
    return new ArrayList<>(java.util.Arrays.asList(values));
  }

  private static String text(Object value) {
    return value == null ? null : value.toString();
  }

  private static String statusText(ShipmentStatus status) {
    return switch (status) {
      case QUOTED -> "Teklif";
      case PLANNED -> "Planlandı";
      case LOADED -> "Yüklendi";
      case IN_TRANSIT -> "Yolda";
      case DELIVERED -> "Teslim edildi";
      case INVOICED -> "Faturalandı";
      case CLOSED -> "Kapandı";
      case CANCELLED -> "İptal";
    };
  }

  private static String outcomeText(QuoteOutcome outcome) {
    return switch (outcome) {
      case CONVERTED -> "Sefere dönüştü";
      case ACCEPTED -> "Kabul edildi";
      case REJECTED -> "Kaybedildi";
      case EXPIRED -> "Süresi doldu";
      case OPEN -> "Açık";
    };
  }

  private static String operationText(OperationStatus status) {
    return switch (status) {
      case LOADED_EN_ROUTE -> "Yüklü yolda";
      case UNLOADED_AVAILABLE -> "Boşaltıldı - müsait";
      case EMPTY_RETURN -> "Boş dönüşte";
      case AT_GARAGE -> "Garajda";
      case IN_MAINTENANCE -> "Bakımda";
      case OUT_OF_SERVICE -> "Hizmet dışı";
    };
  }

  private static UUID uuid(Object value) {
    if (value == null) {
      return null;
    }
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }

  private static BigDecimal decimal(Object value) {
    return value instanceof BigDecimal d ? d : new BigDecimal(value.toString());
  }

  private static LocalDate date(Object value) {
    return value instanceof java.sql.Date sql ? sql.toLocalDate() : (LocalDate) value;
  }

  private static Instant instant(Object value) {
    if (value == null) {
      return null;
    }
    if (value instanceof Instant instant) {
      return instant;
    }
    if (value instanceof OffsetDateTime offset) {
      return offset.toInstant();
    }
    return ((java.sql.Timestamp) value).toInstant();
  }
}
