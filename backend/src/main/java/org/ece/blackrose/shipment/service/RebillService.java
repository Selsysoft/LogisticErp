package org.ece.blackrose.shipment.service;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.costshare.domain.CostShareTypes.InvoiceMode;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.repository.RebillQuery;
import org.ece.blackrose.shipment.repository.RebillQuery.Criteria;
import org.ece.blackrose.shipment.repository.RebillQuery.FacetField;
import org.ece.blackrose.shipment.repository.RebillQuery.FacetRow;
import org.ece.blackrose.shipment.repository.RebillQuery.Row;
import org.ece.blackrose.shipment.repository.RebillQuery.Total;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.web.ShipmentDtos.RebillAmount;
import org.ece.blackrose.shipment.web.ShipmentDtos.RebillCostResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.RebillSummary;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Müşteriden tahsil edilecekler" (DA-1 1.40, P4-B2b): faturalanmamış müşteriye yansıtılacak
 * giderlerin süzgeçli listesi, süzgeç adetleri ve uyarı özeti. İş yeri kapsamı: sefer giderinde
 * seferin, araç masrafında masrafın iş yeri.
 */
@Service
public class RebillService {

  private static final int FACET_LIMIT = 50;

  /** Liste süzgeci (uç parametreleri). */
  @Schema(name = "RebillServiceFilter")
  public record Filter(
      String search,
      Collection<UUID> accountIds,
      Collection<UUID> branchIds,
      Collection<UUID> vehicleIds,
      UUID shipmentId) {}

  @Schema(name = "RebillServiceFacet")
  public record Facet(String field, List<FacetRow> values, boolean truncated) {}

  private final RebillQuery query;
  private final BranchScopeService scope;
  private final ShipmentRepository shipments;
  private final TenantClock clock;

  public RebillService(
      RebillQuery query,
      BranchScopeService scope,
      ShipmentRepository shipments,
      TenantClock clock) {
    this.query = query;
    this.scope = scope;
    this.shipments = shipments;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public Page<RebillCostResponse> list(Filter filter, Pageable pageable) {
    Criteria criteria = criteria(filter);
    long total = query.count(criteria);
    LocalDate today = clock.today();
    List<RebillCostResponse> content =
        query
            .rows(
                criteria, orderBy(pageable.getSort()), pageable.getPageSize(), pageable.getOffset())
            .stream()
            .map(row -> toResponse(row, today))
            .toList();
    return new PageImpl<>(content, pageable, total);
  }

  /** Süzgeç alanları (account, branch, vehicle); {@code facet} verilirse yalnız o alan. */
  @Transactional(readOnly = true)
  public List<Facet> facets(Filter filter, String facet, String q) {
    Criteria criteria = criteria(filter);
    List<FacetField> fields;
    if (facet == null || facet.isBlank()) {
      fields = List.of(FacetField.values());
    } else {
      FacetField field = FacetField.ofKey(facet);
      if (field == null) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "FACET_INVALID", "Bilinmeyen süzgeç alanı: " + facet);
      }
      fields = List.of(field);
    }
    List<Facet> result = new ArrayList<>();
    for (FacetField field : fields) {
      List<FacetRow> rows = query.facet(field, criteria, q, FACET_LIMIT + 1);
      boolean truncated = rows.size() > FACET_LIMIT;
      result.add(
          new Facet(field.key(), truncated ? rows.subList(0, FACET_LIMIT) : rows, truncated));
    }
    return result;
  }

  /**
   * Faturalanmamış yansıtılacak giderlerin sayısı ve tutarı (sefer kapanışı ve araç özeti uyarısı).
   * Sefer verilirse kapsamı denetlenir (başka iş yeri 403).
   */
  @Transactional(readOnly = true)
  public RebillSummary summary(UUID shipmentId, UUID vehicleId) {
    if (shipmentId != null) {
      shipments
          .findById(shipmentId)
          .ifPresent(shipment -> scope.requireVisible(shipment.getBranchId()));
    }
    return summary(
        new Criteria(
            scope.allowedOrNull(),
            null,
            null,
            null,
            vehicleId == null ? null : List.of(vehicleId),
            shipmentId));
  }

  /** Seferin özeti, kapsam denetimi olmadan (sefer yanıtı zaten denetlenmiş seferden kurulur). */
  @Transactional(readOnly = true)
  public RebillSummary ofShipment(UUID shipmentId) {
    return summary(new Criteria(null, null, null, null, null, shipmentId));
  }

  private RebillSummary summary(Criteria criteria) {
    long count = 0;
    BigDecimal totalTl = BigDecimal.ZERO;
    List<RebillAmount> amounts = new ArrayList<>();
    for (Total total : query.totals(criteria)) {
      count += total.count();
      totalTl = totalTl.add(total.tlAmount());
      amounts.add(new RebillAmount(total.currency(), total.amount()));
    }
    return new RebillSummary(count, amounts, totalTl);
  }

  private Criteria criteria(Filter filter) {
    String search =
        filter.search() == null || filter.search().isBlank()
            ? null
            : filter.search().trim().toLowerCase(Locale.ROOT);
    return new Criteria(
        scope.allowedOrNull(),
        search,
        filter.accountIds(),
        filter.branchIds(),
        filter.vehicleIds(),
        filter.shipmentId());
  }

  /** Beyaz liste: paidOn (varsayılan, en eski önce), amount, account, shipment. */
  private static String orderBy(Sort sort) {
    for (Sort.Order order : sort) {
      String direction = order.isAscending() ? " asc" : " desc";
      String column =
          switch (order.getProperty()) {
            case "paidOn", "pendingDays" -> "r.paid_on";
            case "amount" -> "r.tl_amount";
            case "account" -> "a.name";
            case "shipment" -> "r.shipment_number";
            default -> null;
          };
      if (column != null) {
        if ("pendingDays".equals(order.getProperty())) {
          direction = order.isAscending() ? " desc" : " asc";
        }
        return column + direction + " nulls last";
      }
    }
    return "r.paid_on asc";
  }

  /**
   * Faturalanabilir: sefersiz ya da faturası kesilmiş/kapanmış seferin payı her zaman (yansıtma
   * faturası); açık/teslim edilmiş sefere bağlı pay sefer teslim edilmiş, seferin müşterisine ait
   * ve seferin para biriminde ise (navlun faturası kuralı; aksi halde fatura 422 verir).
   */
  static RebillCostResponse toResponse(Row row, LocalDate today) {
    boolean onTrip = row.shipmentId() != null;
    ShipmentStatus status =
        row.shipmentStatus() == null ? null : ShipmentStatus.valueOf(row.shipmentStatus());
    boolean attachesToFreight =
        onTrip && status != ShipmentStatus.INVOICED && status != ShipmentStatus.CLOSED;
    boolean invoiceable =
        !attachesToFreight
            || (status == ShipmentStatus.DELIVERED
                && row.accountId() != null
                && row.accountId().equals(row.shipmentAccountId())
                && row.currency() != null
                && row.currency().equals(row.shipmentCurrency()));
    return new RebillCostResponse(
        row.id(),
        row.source(),
        row.shipmentId(),
        row.shipmentNumber(),
        status,
        row.accountId(),
        row.accountName(),
        row.branchId(),
        row.branchName(),
        row.vehicleId(),
        row.plate(),
        row.kind(),
        row.description(),
        new Money(row.amount(), row.currency()),
        row.tlAmount(),
        row.paidOn(),
        row.paidOn() == null ? 0 : Math.max(0, ChronoUnit.DAYS.between(row.paidOn(), today)),
        invoiceable,
        row.shareId(),
        attachesToFreight ? InvoiceMode.FREIGHT_INVOICE : InvoiceMode.REFLECTION_INVOICE);
  }
}
