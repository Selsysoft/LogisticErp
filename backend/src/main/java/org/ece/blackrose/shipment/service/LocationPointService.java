package org.ece.blackrose.shipment.service;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.Branch;
import org.ece.blackrose.organization.BranchRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.shipment.domain.LocationPoint;
import org.ece.blackrose.shipment.repository.LocationPointQuery;
import org.ece.blackrose.shipment.repository.LocationPointQuery.Criteria;
import org.ece.blackrose.shipment.repository.LocationPointQuery.FacetField;
import org.ece.blackrose.shipment.repository.LocationPointQuery.FacetRow;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.LocationPointRepository;
import org.ece.blackrose.shipment.web.LocationPointDtos.LocationPointResponse;
import org.ece.blackrose.shipment.web.LocationPointDtos.SaveLocationPointRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Yükleme/teslim noktası kartı (DA-1 1.18, P4-B2a). İş yeri boş nokta tüm iş yerlerinde geçerlidir:
 * LIMITED kullanıcı onu görür ve durakta seçer, ama açamaz/değiştiremez/silemez; kendi iş yerinin
 * noktasını yönetir, başka iş yerininkini göremez (403).
 */
@Service
public class LocationPointService {

  static final int FACET_LIMIT = 50;

  private static final Map<String, String> SORTS =
      Map.of(
          "name", "lower(p.name)",
          "city", "lower(p.city)",
          "updatedAt", "p.updated_at");

  /** Liste süzgeci; boş küme/null = süzgeç yok. */
  @Schema(name = "LocationPointServiceFilter")
  public record Filter(
      String search,
      Collection<String> cities,
      Collection<UUID> accountIds,
      Collection<UUID> branchIds,
      Boolean active) {}

  @Schema(name = "LocationPointServiceFacet")
  public record Facet(String field, List<FacetRow> values, boolean truncated) {}

  private final LocationPointRepository points;
  private final LocationPointQuery query;
  private final AccountRepository accounts;
  private final BranchRepository branches;
  private final BranchScopeService scope;
  private final AuditService audit;

  public LocationPointService(
      LocationPointRepository points,
      LocationPointQuery query,
      AccountRepository accounts,
      BranchRepository branches,
      BranchScopeService scope,
      AuditService audit) {
    this.points = points;
    this.query = query;
    this.accounts = accounts;
    this.branches = branches;
    this.scope = scope;
    this.audit = audit;
  }

  @Transactional(readOnly = true)
  public Page<LocationPointResponse> list(Filter filter, Pageable pageable) {
    Criteria criteria = criteria(filter);
    String orderBy = orderBy(pageable.getSort());
    List<UUID> ids = query.ids(criteria, orderBy, pageable.getPageSize(), pageable.getOffset());
    Map<UUID, LocationPoint> byId =
        points.findAllById(ids).stream()
            .collect(Collectors.toMap(LocationPoint::getId, Function.identity()));
    List<LocationPoint> ordered = ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    return new PageImpl<>(responses(ordered), pageable, query.count(criteria));
  }

  /** Süzgeç alanları (city, account, branch); {@code facet} verilirse yalnız o alan. */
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

  @Transactional(readOnly = true)
  public LocationPointResponse get(UUID id) {
    return response(visible(id));
  }

  @Transactional
  public LocationPointResponse create(SaveLocationPointRequest request) {
    requireWritable(request.branchId(), true);
    validate(request);
    return response(points.save(new LocationPoint(request)));
  }

  @Transactional
  public LocationPointResponse update(UUID id, SaveLocationPointRequest request) {
    LocationPoint point = visible(id);
    requireWritable(point.getBranchId(), false);
    if (!Objects.equals(point.getBranchId(), request.branchId())) {
      requireWritable(request.branchId(), true);
    }
    validate(request);
    point.apply(request);
    return response(point);
  }

  /** Yumuşak silme; bu noktadan kopyalanmış duraklar etkilenmez. */
  @Transactional
  public void delete(UUID id) {
    LocationPoint point = visible(id);
    requireWritable(point.getBranchId(), false);
    point.markDeleted();
    audit.record(AuditEvent.LOCATION_POINT_DELETED, point.getName(), point.getCity());
  }

  /** Durakta seçilecek nokta: görünür ve etkin olmalı (422 {@code LOCATION_POINT_INACTIVE}). */
  @Transactional(readOnly = true)
  public LocationPoint forStop(UUID id) {
    LocationPoint point = visible(id);
    if (!point.isActive()) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "LOCATION_POINT_INACTIVE",
          "Pasif nokta durakta seçilemez: " + point.getName());
    }
    return point;
  }

  private LocationPoint visible(UUID id) {
    LocationPoint point =
        points
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "LOCATION_POINT_NOT_FOUND", "Nokta bulunamadı."));
    scope.requireVisible(point.getBranchId());
    return point;
  }

  /**
   * Boş iş yeri (tüm iş yerleri) yalnız ALL kullanıcıya açıktır; dolu iş yeri kapsamda olmalı, yeni
   * atamada aktif de olmalı.
   */
  private void requireWritable(UUID branchId, boolean assigning) {
    if (branchId == null) {
      if (scope.limited()) {
        throw BranchScopeService.outOfScope();
      }
    } else if (assigning) {
      scope.requireNew(branchId);
    } else {
      scope.requireVisible(branchId);
    }
  }

  private void validate(SaveLocationPointRequest request) {
    if ((request.latitude() == null) != (request.longitude() == null)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "COORDINATES_INCOMPLETE",
          "Enlem ve boylam birlikte girilmelidir.");
    }
    if (request.accountId() != null && !accounts.existsById(request.accountId())) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Cari bulunamadı.");
    }
  }

  private Criteria criteria(Filter filter) {
    Set<UUID> allowed = scope.allowedOrNull();
    if (filter.branchIds() != null) {
      filter.branchIds().forEach(scope::requireVisible);
    }
    String search =
        filter.search() == null || filter.search().isBlank()
            ? null
            : filter.search().trim().toLowerCase(Locale.ROOT);
    return new Criteria(
        allowed, search, filter.cities(), filter.accountIds(), filter.branchIds(), filter.active());
  }

  private static String orderBy(Sort sort) {
    if (sort.isUnsorted()) {
      return SORTS.get("name");
    }
    List<String> parts = new ArrayList<>();
    for (Sort.Order order : sort) {
      String column = SORTS.get(order.getProperty());
      if (column == null) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "SORT_INVALID", "Sıralanamayan alan: " + order.getProperty());
      }
      parts.add(column + (order.isAscending() ? " asc" : " desc") + " nulls last");
    }
    return String.join(", ", parts);
  }

  private LocationPointResponse response(LocationPoint point) {
    return responses(List.of(point)).get(0);
  }

  private List<LocationPointResponse> responses(List<LocationPoint> list) {
    Set<UUID> accountIds = new HashSet<>();
    Set<UUID> branchIds = new HashSet<>();
    for (LocationPoint point : list) {
      if (point.getAccountId() != null) {
        accountIds.add(point.getAccountId());
      }
      if (point.getBranchId() != null) {
        branchIds.add(point.getBranchId());
      }
    }
    Map<UUID, String> accountNames =
        accounts.findAllById(accountIds).stream()
            .collect(Collectors.toMap(Account::getId, Account::getName));
    Map<UUID, String> branchNames =
        branches.findAllById(branchIds).stream()
            .collect(Collectors.toMap(Branch::getId, Branch::getName));
    return list.stream()
        .map(
            point ->
                new LocationPointResponse(
                    point.getId(),
                    point.getName(),
                    point.getAddress(),
                    point.getCity(),
                    point.getDistrict(),
                    point.getLatitude(),
                    point.getLongitude(),
                    point.getAccountId(),
                    accountNames.get(point.getAccountId()),
                    point.getContactName(),
                    point.getContactPhone(),
                    point.getBranchId(),
                    branchNames.get(point.getBranchId()),
                    point.isActive(),
                    point.getUpdatedAt()))
        .toList();
  }
}
