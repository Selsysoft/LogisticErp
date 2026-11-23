package org.ece.blackrose.fleet.maintenance;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.ece.blackrose.common.ListFilters;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.BreakdownResponse;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.SaveBreakdownRequest;
import org.ece.blackrose.fleet.maintenance.MaintenanceRepositories.BreakdownRepository;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.BreakdownType;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.service.ResourceBusyProvider;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Arıza/duruş kaydı (P7-B5, 7.20). Duruş olay zamanından servisten çıkışa kadar sürer; bu süre araç
 * müsaitliğine ({@link ResourceBusyProvider}: dönemle kesişen duruş aracı meşgul yapar) ve araç
 * durumuna (süren duruş IN_MAINTENANCE) yansır.
 */
@Service
public class BreakdownService implements ResourceBusyProvider {

  /** Saat farkı için olay zamanında tanınan ileri pay. */
  private static final long FUTURE_TOLERANCE_MINUTES = 5;

  /** Liste süzgeci; boş alanlar süzmez. */
  @Schema(name = "BreakdownListQuery")
  public record ListQuery(
      List<BreakdownType> types,
      List<UUID> vehicleIds,
      List<UUID> branchIds,
      Boolean open,
      LocalDate from,
      LocalDate to,
      String search) {}

  private final BreakdownRepository breakdowns;
  private final VehicleRepository vehicles;
  private final ShipmentRepository shipments;
  private final BranchScopeService scope;
  private final TenantClock clock;

  public BreakdownService(
      BreakdownRepository breakdowns,
      VehicleRepository vehicles,
      ShipmentRepository shipments,
      BranchScopeService scope,
      TenantClock clock) {
    this.breakdowns = breakdowns;
    this.vehicles = vehicles;
    this.shipments = shipments;
    this.scope = scope;
    this.clock = clock;
  }

  // --- müsaitlik ve araç durumu

  /** Dönemle ({@code [from, to]} günleri) kesişen duruşu olan araçlar; sürücüde boş. */
  @Override
  @Transactional(readOnly = true)
  public Set<UUID> busyBetween(SubjectType type, LocalDate from, LocalDate to) {
    if (type != SubjectType.VEHICLE) {
      return Set.of();
    }
    return breakdowns.overlapping(clock.startOf(from), clock.startOf(to.plusDays(1))).stream()
        .map(Breakdown::getVehicleId)
        .collect(Collectors.toSet());
  }

  /** {@code at} anında duruşta olan araçların en son duruş kaydı. */
  @Transactional(readOnly = true)
  public Map<UUID, Breakdown> downAt(Collection<UUID> vehicleIds, Instant at) {
    if (vehicleIds.isEmpty()) {
      return Map.of();
    }
    Map<UUID, Breakdown> result = new HashMap<>();
    breakdowns.downAt(vehicleIds, at).forEach(b -> result.putIfAbsent(b.getVehicleId(), b));
    return result;
  }

  // --- okuma

  @Transactional(readOnly = true)
  public Page<BreakdownResponse> list(ListQuery query, Pageable pageable) {
    BranchFilter filter = scope.filter(null, query.branchIds());
    LocalDate to = ListFilters.toOrMax(query.to());
    Page<Breakdown> page =
        breakdowns.search(
            ListFilters.all(query.types()),
            ListFilters.orPlaceholder(query.types(), BreakdownType.OTHER),
            ListFilters.all(query.vehicleIds()),
            ListFilters.orPlaceholder(query.vehicleIds(), BranchFilter.NONE),
            filter.allBranches(),
            filter.branchIds(),
            query.open() == null ? -1 : query.open() ? 1 : 0,
            clock.startOf(ListFilters.fromOrMin(query.from())),
            to.equals(ListFilters.MAX_DATE) ? clock.startOf(to) : clock.startOf(to.plusDays(1)),
            ListFilters.likeTerm(query.search()),
            PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id"))));
    return new PageImpl<>(
        toResponses(page.getContent()), page.getPageable(), page.getTotalElements());
  }

  @Transactional(readOnly = true)
  public BreakdownResponse get(UUID id) {
    return toResponses(List.of(visible(id))).get(0);
  }

  // --- yazım

  @Transactional
  public BreakdownResponse create(SaveBreakdownRequest request) {
    scope.requireNew(request.branchId());
    Breakdown breakdown = breakdowns.save(new Breakdown(details(request)));
    return toResponses(List.of(breakdown)).get(0);
  }

  /** Güncelleme (servise giriş/çıkış dahil); çıkış girilince duruş kapanır. */
  @Transactional
  public BreakdownResponse update(UUID id, SaveBreakdownRequest request) {
    Breakdown breakdown = visible(id);
    scope.requireForUpdate(request.branchId(), breakdown.getBranchId());
    breakdown.update(details(request));
    breakdowns.flush();
    return toResponses(List.of(breakdown)).get(0);
  }

  // --- yardımcılar

  private Breakdown.Details details(SaveBreakdownRequest request) {
    Vehicle vehicle =
        vehicles
            .findById(request.vehicleId())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı."));
    scope.requireVisible(vehicle.getBranchId());
    Instant now = Instant.now();
    if (request.occurredAt().isAfter(now.plus(FUTURE_TOLERANCE_MINUTES, ChronoUnit.MINUTES))) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "BREAKDOWN_FUTURE",
          "İleri tarihli arıza kaydı girilemez.");
    }
    Instant in = request.serviceInAt();
    Instant out = request.serviceOutAt();
    if ((in != null && in.isBefore(request.occurredAt()))
        || (out != null && out.isBefore(in != null ? in : request.occurredAt()))) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "BREAKDOWN_TIMES_INVALID",
          "Servise giriş arızadan, servisten çıkış girişten önce olamaz.");
    }
    if (request.shipmentId() != null && !shipments.existsById(request.shipmentId())) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "SHIPMENT_NOT_FOUND", "Sefer bulunamadı.");
    }
    return new Breakdown.Details(
        request.branchId(),
        vehicle.getId(),
        request.type(),
        request.occurredAt(),
        request.locationKind(),
        blankToNull(request.location()),
        in,
        out,
        request.shipmentId(),
        blankToNull(request.description()));
  }

  private Breakdown visible(UUID id) {
    Breakdown breakdown =
        breakdowns
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "BREAKDOWN_NOT_FOUND", "Arıza kaydı bulunamadı."));
    scope.requireVisible(breakdown.getBranchId());
    return breakdown;
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private List<BreakdownResponse> toResponses(List<Breakdown> list) {
    Set<UUID> vehicleIds = new HashSet<>();
    Set<UUID> shipmentIds = new HashSet<>();
    for (Breakdown b : list) {
      vehicleIds.add(b.getVehicleId());
      if (b.getShipmentId() != null) {
        shipmentIds.add(b.getShipmentId());
      }
    }
    Map<UUID, String> plates = new HashMap<>();
    vehicles.findAllById(vehicleIds).forEach(v -> plates.put(v.getId(), v.getPlate()));
    Map<UUID, String> numbers = new HashMap<>();
    shipments.findAllById(shipmentIds).forEach(s -> numbers.put(s.getId(), number(s)));
    Instant now = Instant.now();
    List<BreakdownResponse> result = new ArrayList<>();
    for (Breakdown b : list) {
      result.add(
          new BreakdownResponse(
              b.getId(),
              b.getBranchId(),
              b.getVehicleId(),
              plates.get(b.getVehicleId()),
              b.getType(),
              b.getOccurredAt(),
              b.getLocationKind(),
              b.getLocation(),
              b.getServiceInAt(),
              b.getServiceOutAt(),
              b.getShipmentId(),
              b.getShipmentId() == null ? null : numbers.get(b.getShipmentId()),
              b.getDescription(),
              b.getServiceOutAt() == null,
              MaintenanceRules.minutes(b.getOccurredAt(), b.getServiceOutAt(), now)));
    }
    return result;
  }

  private static String number(Shipment shipment) {
    return shipment.getNumber();
  }
}
