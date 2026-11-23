package org.ece.blackrose.fleet.maintenance;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.ListFilters;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleExpense;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.CreateTyreRequest;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.MountRequest;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.MountResponse;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.TyreResponse;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.UnmountRequest;
import org.ece.blackrose.fleet.maintenance.MaintenanceRepositories.TyreMountRepository;
import org.ece.blackrose.fleet.maintenance.MaintenanceRepositories.TyreRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleExpenseRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.organization.BranchScopeService;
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
 * Lastik kaydı ve araca takma/sökme (P7-B5, 7.20). Alım araç masrafı olarak kalır; lastiğin kat
 * ettiği km takmalardan hesaplanır (sökme km − takma km, takılıysa aracın güncel km'si). Bir lastik
 * aynı anda tek araçta takılı olabilir (409); seri no tekildir (409).
 */
@Service
public class TyreService {

  /** Liste süzgeci; boş alanlar süzmez. */
  @Schema(name = "TyreListQuery")
  public record ListQuery(
      List<UUID> branchIds, Boolean mounted, List<UUID> vehicleIds, String search) {}

  private final TyreRepository tyres;
  private final TyreMountRepository mounts;
  private final VehicleRepository vehicles;
  private final VehicleExpenseRepository expenses;
  private final BranchScopeService scope;
  private final TenantClock clock;

  public TyreService(
      TyreRepository tyres,
      TyreMountRepository mounts,
      VehicleRepository vehicles,
      VehicleExpenseRepository expenses,
      BranchScopeService scope,
      TenantClock clock) {
    this.tyres = tyres;
    this.mounts = mounts;
    this.vehicles = vehicles;
    this.expenses = expenses;
    this.scope = scope;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public Page<TyreResponse> list(ListQuery query, Pageable pageable) {
    Page<Tyre> page =
        tyres.search(
            scope.filter(null, query.branchIds()),
            query.mounted(),
            query.vehicleIds(),
            ListFilters.likeTerm(query.search()),
            PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                Sort.by(Sort.Order.asc("brand"), Sort.Order.asc("size"), Sort.Order.asc("id"))));
    return new PageImpl<>(
        toResponses(page.getContent()), page.getPageable(), page.getTotalElements());
  }

  @Transactional(readOnly = true)
  public TyreResponse get(UUID id) {
    return toResponses(List.of(visible(id))).get(0);
  }

  @Transactional
  public TyreResponse create(CreateTyreRequest request) {
    scope.requireNew(request.branchId());
    String serial = blankToNull(request.serialNo());
    if (serial != null && tyres.existsBySerialNoIgnoreCase(serial)) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "TYRE_SERIAL_EXISTS", "Bu seri numaralı lastik zaten kayıtlı.");
    }
    if (request.vehicleExpenseId() != null) {
      VehicleExpense expense =
          expenses
              .findById(request.vehicleExpenseId())
              .orElseThrow(
                  () ->
                      new BusinessException(
                          HttpStatus.NOT_FOUND, "EXPENSE_NOT_FOUND", "Gider bulunamadı."));
      scope.requireVisible(expense.getBranchId());
      if (expense.getKind() != ExpenseKind.TIRE) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "TYRE_EXPENSE_INVALID",
            "Lastik alımı yalnız lastik türündeki araç masrafına bağlanır.");
      }
    }
    Tyre tyre =
        tyres.save(
            new Tyre(
                new Tyre.Details(
                    request.branchId(),
                    request.brand().trim(),
                    request.size().trim(),
                    serial,
                    request.quantity() == null ? 1 : request.quantity(),
                    request.purchasedOn(),
                    request.vehicleExpenseId(),
                    blankToNull(request.note()))));
    return toResponses(List.of(tyre)).get(0);
  }

  /** Lastiği araca takar; lastik başka araçta takılıysa 409 {@code TYRE_ALREADY_MOUNTED}. */
  @Transactional
  public TyreResponse mount(UUID id, MountRequest request) {
    Tyre tyre = locked(id);
    Vehicle vehicle =
        vehicles
            .findById(request.vehicleId())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı."));
    scope.requireVisible(vehicle.getBranchId());
    notFuture(request.date());
    mounts
        .findFirstByTyreIdAndRemovedOnIsNull(id)
        .ifPresent(
            open -> {
              throw new BusinessException(
                  HttpStatus.CONFLICT,
                  "TYRE_ALREADY_MOUNTED",
                  "Lastik başka bir araçta takılı; önce sökülmelidir.");
            });
    mounts
        .findFirstByTyreIdAndRemovedOnIsNotNullOrderByRemovedOnDesc(id)
        .filter(last -> request.date().isBefore(last.getRemovedOn()))
        .ifPresent(
            last -> {
              throw new BusinessException(
                  HttpStatus.UNPROCESSABLE_ENTITY,
                  "TYRE_DATE_INVALID",
                  "Takma tarihi son sökme tarihinden önce olamaz.");
            });
    mounts.saveAndFlush(
        new TyreMount(
            tyre.getId(),
            vehicle.getId(),
            request.date(),
            request.km(),
            blankToNull(request.position())));
    return toResponses(List.of(tyre)).get(0);
  }

  /** Lastiği takılı olduğu araçtan söker; takılı değilse 409 {@code TYRE_NOT_MOUNTED}. */
  @Transactional
  public TyreResponse unmount(UUID id, UnmountRequest request) {
    Tyre tyre = locked(id);
    TyreMount open =
        mounts
            .findFirstByTyreIdAndRemovedOnIsNull(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.CONFLICT,
                        "TYRE_NOT_MOUNTED",
                        "Lastik bir araçta takılı değil."));
    notFuture(request.date());
    if (request.km().compareTo(open.getMountKm()) < 0) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "TYRE_KM_INVALID",
          "Sökme km'si takma km'sinden küçük olamaz.");
    }
    if (request.date().isBefore(open.getMountedOn())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "TYRE_DATE_INVALID",
          "Sökme tarihi takma tarihinden önce olamaz.");
    }
    open.remove(request.date(), request.km());
    mounts.flush();
    return toResponses(List.of(tyre)).get(0);
  }

  // --- yardımcılar

  private void notFuture(LocalDate date) {
    if (date.isAfter(clock.today())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "TYRE_DATE_FUTURE",
          "İleri tarihli lastik takma/sökme girilemez.");
    }
  }

  private Tyre visible(UUID id) {
    Tyre tyre = tyres.findById(id).orElseThrow(TyreService::notFound);
    scope.requireVisible(tyre.getBranchId());
    return tyre;
  }

  private Tyre locked(UUID id) {
    Tyre tyre = tyres.findForUpdate(id).orElseThrow(TyreService::notFound);
    scope.requireVisible(tyre.getBranchId());
    return tyre;
  }

  private static BusinessException notFound() {
    return new BusinessException(HttpStatus.NOT_FOUND, "TYRE_NOT_FOUND", "Lastik bulunamadı.");
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private List<TyreResponse> toResponses(List<Tyre> list) {
    if (list.isEmpty()) {
      return List.of();
    }
    Map<UUID, List<TyreMount>> byTyre = new HashMap<>();
    Set<UUID> vehicleIds = new HashSet<>();
    for (TyreMount mount :
        mounts.findByTyreIdInOrderByMountedOnAscCreatedAtAsc(
            list.stream().map(Tyre::getId).toList())) {
      byTyre.computeIfAbsent(mount.getTyreId(), k -> new ArrayList<>()).add(mount);
      vehicleIds.add(mount.getVehicleId());
    }
    Map<UUID, Vehicle> vehicleById = vehicleMap(vehicleIds);
    List<TyreResponse> result = new ArrayList<>();
    for (Tyre tyre : list) {
      List<MountResponse> history = new ArrayList<>();
      BigDecimal total = BigDecimal.ZERO;
      MountResponse current = null;
      for (TyreMount mount : byTyre.getOrDefault(tyre.getId(), List.of())) {
        MountResponse row = mountResponse(mount, vehicleById.get(mount.getVehicleId()));
        history.add(row);
        total = total.add(row.kmUsed());
        if (row.open()) {
          current = row;
        }
      }
      result.add(
          new TyreResponse(
              tyre.getId(),
              tyre.getBranchId(),
              tyre.getBrand(),
              tyre.getSize(),
              tyre.getSerialNo(),
              tyre.getQuantity(),
              tyre.getPurchasedOn(),
              tyre.getVehicleExpenseId(),
              tyre.getNote(),
              current != null,
              current == null ? null : current.vehicleId(),
              current == null ? null : current.plate(),
              current == null ? null : current.position(),
              total,
              history));
    }
    return result;
  }

  static MountResponse mountResponse(TyreMount mount, Vehicle vehicle) {
    BigDecimal currentKm = vehicle == null ? null : vehicle.getOdometerKm();
    return new MountResponse(
        mount.getId(),
        mount.getVehicleId(),
        vehicle == null ? null : vehicle.getPlate(),
        mount.getMountedOn(),
        mount.getMountKm(),
        mount.getPosition(),
        mount.getRemovedOn(),
        mount.getRemoveKm(),
        MaintenanceRules.tyreKm(mount.getMountKm(), mount.getRemoveKm(), currentKm),
        mount.isOpen());
  }

  private Map<UUID, Vehicle> vehicleMap(Collection<UUID> ids) {
    Map<UUID, Vehicle> map = new HashMap<>();
    vehicles.findAllById(ids).forEach(v -> map.put(v.getId(), v));
    return map;
  }
}
