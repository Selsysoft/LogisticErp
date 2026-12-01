package org.ece.blackrose.shipment.service;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.TurkishText;
import org.ece.blackrose.common.completeness.CompletenessService;
import org.ece.blackrose.common.completeness.CompletenessTypes.Status;
import org.ece.blackrose.common.completeness.CompletenessTypes.Subject;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.fleet.service.FleetRegistryService;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentTypes.DeliveryIssue;
import org.ece.blackrose.shipment.domain.ShipmentTypes.Ownership;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentSource;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StatusGroup;
import org.ece.blackrose.shipment.domain.ShipmentTypes.TransportMode;
import org.ece.blackrose.shipment.repository.ShipmentListQuery;
import org.ece.blackrose.shipment.repository.ShipmentListQuery.Criteria;
import org.ece.blackrose.shipment.repository.ShipmentListQuery.Estimate;
import org.ece.blackrose.shipment.repository.ShipmentListQuery.FacetField;
import org.ece.blackrose.shipment.repository.ShipmentListQuery.FacetRow;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sefer listesi (DA-1 1.14): çoklu değerli süzgeç, sunucu sıralaması ve kaskad süzgeç adetleri.
 * Kullanıcının iş yeri kapsamı her sorguya uygulanır; kapsam dışı iş yeri istenirse 403.
 */
@Service
public class ShipmentListService {

  /** Değer listesinde en çok bu kadar değer döner; fazlası için değer araması kullanılır. */
  public static final int MAX_FACET_VALUES = 50;

  private static final int MAX_FACET_SEARCH = 50;

  /** İstemci sıralama alanı → SQL sütunu (beyaz liste). */
  private static final Map<String, String> SORT_COLUMNS =
      Map.of(
          "number", "s.number",
          "plannedPickup", "s.planned_pickup",
          "plannedDelivery", "s.planned_delivery",
          "status", "s.status",
          "origin", "s.origin",
          "destination", "s.destination",
          "createdAt", "s.created_at",
          "total", "s.total_amount",
          "net", "s.net_amount");

  /** Mali sıralama alanları: {@code FINANCIAL_VIEW} yoksa yok sayılır (P5-B1). */
  private static final Set<String> FINANCIAL_SORTS = Set.of("total", "net");

  /** Uçtan gelen ham süzgeçler; boş liste/null = süzgeç yok. */
  @Schema(name = "ShipmentListServiceFilter")
  public record Filter(
      ShipmentStatus status,
      Set<StatusGroup> statusGroups,
      String search,
      Collection<UUID> accountIds,
      Collection<UUID> vehicleIds,
      Collection<UUID> driverIds,
      Collection<UUID> branchIds,
      LocalDate from,
      LocalDate to,
      Set<Ownership> ownership,
      Set<ShipmentSource> sources,
      Collection<String> createdBy,
      Collection<String> carrierPlates,
      Status completeness,
      Collection<String> missingCodes,
      Set<TransportMode> transportModes,
      ShipmentExportService.InvoiceState invoiceState,
      Set<DeliveryIssue> deliveryIssues) {

    /** P13 süzgeçleri; teslim sorunu (P3 K6) yok. */
    @SuppressWarnings("java:S107")
    public Filter(
        ShipmentStatus status,
        Set<StatusGroup> statusGroups,
        String search,
        Collection<UUID> accountIds,
        Collection<UUID> vehicleIds,
        Collection<UUID> driverIds,
        Collection<UUID> branchIds,
        LocalDate from,
        LocalDate to,
        Set<Ownership> ownership,
        Set<ShipmentSource> sources,
        Collection<String> createdBy,
        Collection<String> carrierPlates,
        Status completeness,
        Collection<String> missingCodes,
        Set<TransportMode> transportModes,
        ShipmentExportService.InvoiceState invoiceState) {
      this(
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
          missingCodes,
          transportModes,
          invoiceState,
          null);
    }

    /** P6 süzgeçleri; fatura durumu (P13-B2) yok. */
    @SuppressWarnings("java:S107")
    public Filter(
        ShipmentStatus status,
        Set<StatusGroup> statusGroups,
        String search,
        Collection<UUID> accountIds,
        Collection<UUID> vehicleIds,
        Collection<UUID> driverIds,
        Collection<UUID> branchIds,
        LocalDate from,
        LocalDate to,
        Set<Ownership> ownership,
        Set<ShipmentSource> sources,
        Collection<String> createdBy,
        Collection<String> carrierPlates,
        Status completeness,
        Collection<String> missingCodes,
        Set<TransportMode> transportModes) {
      this(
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
          missingCodes,
          transportModes,
          null,
          null);
    }

    /** P5 süzgeçleri; taşıma şekli (P6-B4) yok. */
    @SuppressWarnings("java:S107")
    public Filter(
        ShipmentStatus status,
        Set<StatusGroup> statusGroups,
        String search,
        Collection<UUID> accountIds,
        Collection<UUID> vehicleIds,
        Collection<UUID> driverIds,
        Collection<UUID> branchIds,
        LocalDate from,
        LocalDate to,
        Set<Ownership> ownership,
        Set<ShipmentSource> sources,
        Collection<String> createdBy,
        Collection<String> carrierPlates,
        Status completeness,
        Collection<String> missingCodes) {
      this(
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
          missingCodes,
          null);
    }

    /** P4 süzgeçleri; eksik süzgeci (P5-B5) yok. */
    @SuppressWarnings("java:S107")
    public Filter(
        ShipmentStatus status,
        Set<StatusGroup> statusGroups,
        String search,
        Collection<UUID> accountIds,
        Collection<UUID> vehicleIds,
        Collection<UUID> driverIds,
        Collection<UUID> branchIds,
        LocalDate from,
        LocalDate to,
        Set<Ownership> ownership,
        Set<ShipmentSource> sources,
        Collection<String> createdBy,
        Collection<String> carrierPlates) {
      this(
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
          null,
          null);
    }

    /** DA-1 süzgeçleri; açan kullanıcı ve taşeron plakası yok. */
    @SuppressWarnings("java:S107")
    public Filter(
        ShipmentStatus status,
        Set<StatusGroup> statusGroups,
        String search,
        Collection<UUID> accountIds,
        Collection<UUID> vehicleIds,
        Collection<UUID> driverIds,
        Collection<UUID> branchIds,
        LocalDate from,
        LocalDate to,
        Set<Ownership> ownership,
        Set<ShipmentSource> sources) {
      this(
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
          null,
          null);
    }
  }

  /**
   * Süzgecin tamamının gelir/gider/marj alt toplamı (TL). Gelir sefer kâr hesabıyla aynıdır:
   * faturalı seferde fatura net TL'si, iptal edilmiş faturasız seferde 0, diğerlerinde sefer
   * fiyatının yükleme günü kuruyla TL karşılığı; kuru bulunamayan sefer gelire katılmaz ve {@code
   * unpricedShipments}'ta sayılır.
   */
  @Schema(name = "ShipmentListServiceTotals")
  public record Totals(
      BigDecimal revenueTl, BigDecimal costTl, BigDecimal marginTl, long unpricedShipments) {}

  /** Bir süzgeç alanının değerleri; {@code truncated} = sınırdan fazla değer var. */
  @Schema(name = "ShipmentListServiceFacet")
  public record Facet(String field, List<FacetRow> values, boolean truncated) {}

  private final ShipmentListQuery query;
  private final ShipmentRepository shipments;
  private final BranchScopeService scope;
  private final TenantClock clock;
  private final ExchangeRateService rates;
  private final CompletenessService completeness;

  public ShipmentListService(
      ShipmentListQuery query,
      ShipmentRepository shipments,
      BranchScopeService scope,
      TenantClock clock,
      ExchangeRateService rates,
      CompletenessService completeness) {
    this.completeness = completeness;
    this.query = query;
    this.shipments = shipments;
    this.scope = scope;
    this.clock = clock;
    this.rates = rates;
  }

  /** Süzgecin tamamının mali alt toplamı (P4-B1b); iş yeri kapsamı uygulanır. */
  @Transactional(readOnly = true)
  public Totals totals(Filter filter) {
    ShipmentListQuery.Totals raw = query.totals(criteria(filter));
    BigDecimal revenue = raw.invoicedRevenueTl();
    long unpriced = 0;
    // TL seferde kur ve gün gerekmez. Döviz kurları para birimi başına toplu okunur (D-28: sorgu
    // sayısı sefer günü sayısıyla artmasın).
    List<Estimate> estimates = raw.estimates();
    List<LocalDate> days = new ArrayList<>(estimates.size());
    Map<String, Set<LocalDate>> daysByCurrency = new HashMap<>();
    for (Estimate estimate : estimates) {
      LocalDate day =
          ExchangeRateService.LOCAL_CURRENCY.equals(estimate.currency())
              ? null
              : clock.dateOf(estimate.plannedPickup());
      days.add(day);
      if (day != null) {
        daysByCurrency.computeIfAbsent(estimate.currency(), key -> new HashSet<>()).add(day);
      }
    }
    Map<String, Map<LocalDate, Optional<BigDecimal>>> rateTable = new HashMap<>();
    daysByCurrency.forEach(
        (currency, set) -> rateTable.put(currency, rates.findRates(currency, set)));
    for (int i = 0; i < estimates.size(); i++) {
      Estimate estimate = estimates.get(i);
      LocalDate day = days.get(i);
      Optional<BigDecimal> rate =
          day == null ? Optional.of(BigDecimal.ONE) : rateTable.get(estimate.currency()).get(day);
      if (rate.isEmpty()) {
        unpriced++;
      } else {
        revenue =
            revenue.add(
                rates
                    .convert(new Money(estimate.net(), estimate.currency()), day, rate.get())
                    .tlAmount());
      }
    }
    BigDecimal cost = raw.costTl();
    return new Totals(revenue, cost, revenue.subtract(cost), unpriced);
  }

  @Transactional(readOnly = true)
  public Page<Shipment> list(Filter filter, Pageable pageable) {
    Criteria criteria = criteria(filter);
    String orderBy = orderBy(pageable.getSort());
    long total = query.count(criteria);
    if (total == 0) {
      return new PageImpl<>(List.of(), pageable, 0);
    }
    List<UUID> ids = query.ids(criteria, orderBy, pageable.getPageSize(), pageable.getOffset());
    Map<UUID, Shipment> byId =
        shipments.findAllById(ids).stream()
            .collect(Collectors.toMap(Shipment::getId, Function.identity()));
    List<Shipment> content = ids.stream().map(byId::get).filter(s -> s != null).toList();
    return new PageImpl<>(content, pageable, total);
  }

  /**
   * Süzgeç alanlarının değer ve adetleri. {@code field} verilirse yalnız o alan döner ve {@code
   * search} değerin etiketine uygulanır (plaka boşluksuz); verilmezse tüm alanlar.
   */
  @Transactional(readOnly = true)
  public List<Facet> facets(Filter filter, String field, String search) {
    Criteria criteria = criteria(filter);
    List<FacetField> fields;
    if (field == null || field.isBlank()) {
      fields = List.of(FacetField.values());
    } else {
      FacetField one = FacetField.ofKey(field.trim());
      if (one == null) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "FACET_INVALID", "Bilinmeyen süzgeç alanı: " + field);
      }
      fields = List.of(one);
    }
    List<Facet> result = new ArrayList<>();
    for (FacetField f : fields) {
      String term = fields.size() == 1 ? searchTerm(f, search) : null;
      List<FacetRow> rows = query.facet(f, criteria, term, MAX_FACET_VALUES + 1);
      boolean truncated = rows.size() > MAX_FACET_VALUES;
      result.add(
          new Facet(f.key(), truncated ? rows.subList(0, MAX_FACET_VALUES) : rows, truncated));
    }
    return result;
  }

  private Criteria criteria(Filter f) {
    BranchFilter visible = scope.filter(null, null);
    if (f.branchIds() != null && !f.branchIds().isEmpty()) {
      // Kapsam dışı iş yeri 403 (BranchScopeService kuralı).
      scope.filter(null, f.branchIds());
    }
    if (f.from() != null && f.to() != null && f.to().isBefore(f.from())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "DATE_RANGE_INVALID", "Bitiş tarihi başlangıçtan önce olamaz.");
    }
    Instant from = f.from() == null ? null : clock.startOf(f.from());
    Instant to = f.to() == null ? null : clock.startOf(f.to().plusDays(1));
    String search = TurkishText.fold(f.search());
    return new Criteria(
        visible,
        f.status(),
        f.statusGroups(),
        search,
        f.accountIds(),
        f.vehicleIds(),
        f.driverIds(),
        f.branchIds(),
        from,
        to,
        f.ownership(),
        f.sources(),
        f.createdBy(),
        f.carrierPlates() == null
            ? null
            : f.carrierPlates().stream()
                .filter(plate -> plate != null && !plate.isBlank())
                .map(FleetRegistryService::normalizePlate)
                .toList(),
        completeness.criteria(Subject.SHIPMENT, f.completeness(), f.missingCodes()),
        f.transportModes(),
        f.invoiceState() == null ? null : f.invoiceState().statuses(),
        f.deliveryIssues());
  }

  private static String searchTerm(FacetField field, String search) {
    if (search == null || search.isBlank()) {
      return null;
    }
    String trimmed = search.trim();
    if (trimmed.length() > MAX_FACET_SEARCH) {
      trimmed = trimmed.substring(0, MAX_FACET_SEARCH);
    }
    return switch (field) {
      case PLATE, CARRIER_PLATE -> FleetRegistryService.normalizePlate(trimmed);
      case ACCOUNT, BRANCH, DRIVER, CREATED_BY -> trimmed;
      default -> null;
    };
  }

  /**
   * Beyaz listedeki alanlardan ORDER BY; boşsa yükleme tarihine göre yeniden eskiye. Mali alan
   * {@code FINANCIAL_VIEW} izni yoksa yok sayılır (tutar sırası sızmasın).
   */
  static String orderBy(Sort sort) {
    String fallback = "s.planned_pickup desc";
    if (sort == null || sort.isUnsorted()) {
      return fallback;
    }
    boolean financial = FinancialMask.visible();
    List<String> parts = new ArrayList<>();
    for (Sort.Order order : sort) {
      if (!financial && FINANCIAL_SORTS.contains(order.getProperty())) {
        continue;
      }
      String column = SORT_COLUMNS.get(order.getProperty());
      if (column == null) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST,
            "SORT_INVALID",
            "Bu alana göre sıralanamaz: " + order.getProperty());
      }
      parts.add(column + (order.isAscending() ? " asc" : " desc"));
    }
    return parts.isEmpty() ? fallback : String.join(", ", parts);
  }
}
