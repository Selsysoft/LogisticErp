package org.ece.blackrose.fleet.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleKind;
import org.ece.blackrose.fleet.domain.TractorTrailerAssignment;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleDriverAssignment;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.TractorTrailerAssignmentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleDriverAssignmentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.web.FleetDtos.AssignDriverRequest;
import org.ece.blackrose.fleet.web.FleetDtos.AssignTrailerRequest;
import org.ece.blackrose.fleet.web.FleetDtos.CurrentAssignmentResponse;
import org.ece.blackrose.fleet.web.FleetDtos.DriverAssignmentResponse;
import org.ece.blackrose.fleet.web.FleetDtos.TrailerAssignmentResponse;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Geçerlilik tarihli araç–sürücü ve çekici–dorse eşlemesi (DA-2 2.1).
 *
 * <p>Kurallar: yeni eşleme aracın (ve sürücünün/dorsenin) güncel kaydını bir gün önceyle kapatır;
 * aynı gün yapılan değişiklik önceki kaydın yerine geçer (düzeltme sayılır, denetim olayı yazılır);
 * güncel kaydın başlangıcından önceki ya da kapanmış bir geçmiş aralıkla kesişen eşleme 422 {@code
 * ASSIGNMENT_OVERLAP}. Aynı kaynağa aynı eşleme tekrar istenirse güncel kayıt değişmeden döner.
 *
 * <p>Başlangıç en çok {@value #MAX_DAYS_AHEAD} gün ileri olabilir (422 {@code
 * ASSIGNMENT_DATE_TOO_FAR}); yanlış girilen güncel eşleme iptal edilebilir. Yanıtlarda kullanıcının
 * iş yeri kapsamı dışındaki sürücü/aracın kimliği ve adı/plakası boş döner.
 */
@Service
public class AssignmentService {

  /** Etap ataması için verilen gün geçerli sürücü ve dorse; yoksa boş. */
  public record Defaults(UUID driverId, UUID trailerId) {}

  static final int MAX_DAYS_AHEAD = 31;

  private final VehicleDriverAssignmentRepository driverAssignments;
  private final TractorTrailerAssignmentRepository trailerAssignments;
  private final VehicleRepository vehicles;
  private final DriverRepository drivers;
  private final BranchScopeService scope;
  private final AuditService audit;
  private final TenantClock clock;

  public AssignmentService(
      VehicleDriverAssignmentRepository driverAssignments,
      TractorTrailerAssignmentRepository trailerAssignments,
      VehicleRepository vehicles,
      DriverRepository drivers,
      BranchScopeService scope,
      AuditService audit,
      TenantClock clock) {
    this.clock = clock;
    this.driverAssignments = driverAssignments;
    this.trailerAssignments = trailerAssignments;
    this.vehicles = vehicles;
    this.drivers = drivers;
    this.scope = scope;
    this.audit = audit;
  }

  // --- Araç–sürücü

  @Transactional(readOnly = true)
  public List<DriverAssignmentResponse> vehicleDrivers(UUID vehicleId) {
    scope.requireVisible(findVehicle(vehicleId).getBranchId());
    return toDriverResponses(driverAssignments.findByVehicleIdOrderByValidFromDesc(vehicleId));
  }

  @Transactional(readOnly = true)
  public List<DriverAssignmentResponse> driverVehicles(UUID driverId) {
    scope.requireVisible(findDriver(driverId).getBranchId());
    return toDriverResponses(driverAssignments.findByDriverIdOrderByValidFromDesc(driverId));
  }

  @Transactional
  public DriverAssignmentResponse assignDriver(UUID vehicleId, AssignDriverRequest request) {
    Vehicle vehicle = lockVehicle(vehicleId);
    scope.requireVisible(vehicle.getBranchId());
    requireMotorized(vehicle);
    Driver driver =
        drivers.findForUpdate(request.driverId()).orElseThrow(AssignmentService::driverNotFound);
    scope.requireVisible(driver.getBranchId());
    LocalDate from = requireNotTooFar(request.validFrom());

    Optional<VehicleDriverAssignment> current =
        driverAssignments.findFirstByVehicleIdAndValidToIsNull(vehicleId);
    if (current.isPresent()
        && current.get().getDriverId().equals(driver.getId())
        && !from.isBefore(current.get().getValidFrom())) {
      return toDriverResponses(List.of(current.get())).get(0);
    }
    List<UUID> replaced = new ArrayList<>();
    current.ifPresent(a -> end(a, a.getId(), a.getValidFrom(), from, replaced, a::close));
    Optional<VehicleDriverAssignment> driverCurrent =
        driverAssignments.findFirstByDriverIdAndValidToIsNull(driver.getId());
    if (driverCurrent.isPresent() && !driverCurrent.get().getVehicleId().equals(vehicleId)) {
      VehicleDriverAssignment other = driverCurrent.get();
      // Sürücü başka araçtan alınıyor: o aracın iş yeri de kullanıcının kapsamında olmalı.
      vehicles
          .findById(other.getVehicleId())
          .map(Vehicle::getBranchId)
          .ifPresent(scope::requireVisible);
      end(other, other.getId(), other.getValidFrom(), from, replaced, other::close);
    }
    driverAssignments.flush();
    if (!driverAssignments.overlappingByVehicle(vehicleId, from, null).isEmpty()
        || !driverAssignments.overlappingByDriver(driver.getId(), from, null).isEmpty()) {
      throw overlap();
    }
    VehicleDriverAssignment saved =
        driverAssignments.saveAndFlush(
            new VehicleDriverAssignment(vehicleId, driver.getId(), from, request.note()));
    recordReplaced(replaced, "VEHICLE_DRIVER");
    return toDriverResponses(List.of(saved)).get(0);
  }

  @Transactional
  public DriverAssignmentResponse closeDriver(UUID vehicleId, LocalDate validTo) {
    Vehicle vehicle = lockVehicle(vehicleId);
    scope.requireVisible(vehicle.getBranchId());
    VehicleDriverAssignment current =
        driverAssignments
            .findFirstByVehicleIdAndValidToIsNull(vehicleId)
            .orElseThrow(AssignmentService::assignmentNotFound);
    requireNotBefore(validTo, current.getValidFrom());
    current.close(validTo);
    return toDriverResponses(List.of(current)).get(0);
  }

  @Transactional
  public void cancelDriver(UUID vehicleId) {
    Vehicle vehicle = lockVehicle(vehicleId);
    scope.requireVisible(vehicle.getBranchId());
    VehicleDriverAssignment current =
        driverAssignments
            .findFirstByVehicleIdAndValidToIsNull(vehicleId)
            .orElseThrow(AssignmentService::assignmentNotFound);
    current.markDeleted();
    audit.record(
        AuditEvent.FLEET_ASSIGNMENT_CANCELLED,
        "VEHICLE_DRIVER:" + current.getId(),
        vehicle.getPlate() + " " + current.getValidFrom() + " başlangıçlı eşleme iptal edildi");
  }

  // --- Çekici–dorse

  /** Çekici kartında çektiği dorseler, dorse kartında bağlandığı çekiciler. */
  @Transactional(readOnly = true)
  public List<TrailerAssignmentResponse> vehicleTrailers(UUID vehicleId) {
    Vehicle vehicle = findVehicle(vehicleId);
    scope.requireVisible(vehicle.getBranchId());
    return toTrailerResponses(
        vehicle.getKind() == VehicleKind.TRAILER
            ? trailerAssignments.findByTrailerIdOrderByValidFromDesc(vehicleId)
            : trailerAssignments.findByTractorIdOrderByValidFromDesc(vehicleId));
  }

  @Transactional
  public TrailerAssignmentResponse assignTrailer(UUID tractorId, AssignTrailerRequest request) {
    Vehicle tractor = lockVehicle(tractorId);
    scope.requireVisible(tractor.getBranchId());
    requireMotorized(tractor);
    Vehicle trailer = lockVehicle(request.trailerId());
    scope.requireVisible(trailer.getBranchId());
    if (trailer.getKind() != VehicleKind.TRAILER) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY, "TRAILER_INVALID", "Seçilen kayıt dorse değil.");
    }
    LocalDate from = requireNotTooFar(request.validFrom());

    Optional<TractorTrailerAssignment> current =
        trailerAssignments.findFirstByTractorIdAndValidToIsNull(tractorId);
    if (current.isPresent()
        && current.get().getTrailerId().equals(trailer.getId())
        && !from.isBefore(current.get().getValidFrom())) {
      return toTrailerResponses(List.of(current.get())).get(0);
    }
    List<UUID> replaced = new ArrayList<>();
    current.ifPresent(a -> end(a, a.getId(), a.getValidFrom(), from, replaced, a::close));
    Optional<TractorTrailerAssignment> trailerCurrent =
        trailerAssignments.findFirstByTrailerIdAndValidToIsNull(trailer.getId());
    if (trailerCurrent.isPresent() && !trailerCurrent.get().getTractorId().equals(tractorId)) {
      TractorTrailerAssignment other = trailerCurrent.get();
      vehicles
          .findById(other.getTractorId())
          .map(Vehicle::getBranchId)
          .ifPresent(scope::requireVisible);
      end(other, other.getId(), other.getValidFrom(), from, replaced, other::close);
    }
    trailerAssignments.flush();
    if (!trailerAssignments.overlappingByTractor(tractorId, from, null).isEmpty()
        || !trailerAssignments.overlappingByTrailer(trailer.getId(), from, null).isEmpty()) {
      throw overlap();
    }
    TractorTrailerAssignment saved =
        trailerAssignments.saveAndFlush(
            new TractorTrailerAssignment(tractorId, trailer.getId(), from, request.note()));
    recordReplaced(replaced, "TRACTOR_TRAILER");
    return toTrailerResponses(List.of(saved)).get(0);
  }

  @Transactional
  public TrailerAssignmentResponse closeTrailer(UUID tractorId, LocalDate validTo) {
    Vehicle tractor = lockVehicle(tractorId);
    scope.requireVisible(tractor.getBranchId());
    TractorTrailerAssignment current =
        trailerAssignments
            .findFirstByTractorIdAndValidToIsNull(tractorId)
            .orElseThrow(AssignmentService::assignmentNotFound);
    requireNotBefore(validTo, current.getValidFrom());
    current.close(validTo);
    return toTrailerResponses(List.of(current)).get(0);
  }

  @Transactional
  public void cancelTrailer(UUID tractorId) {
    Vehicle tractor = lockVehicle(tractorId);
    scope.requireVisible(tractor.getBranchId());
    TractorTrailerAssignment current =
        trailerAssignments
            .findFirstByTractorIdAndValidToIsNull(tractorId)
            .orElseThrow(AssignmentService::assignmentNotFound);
    current.markDeleted();
    audit.record(
        AuditEvent.FLEET_ASSIGNMENT_CANCELLED,
        "TRACTOR_TRAILER:" + current.getId(),
        tractor.getPlate() + " " + current.getValidFrom() + " başlangıçlı eşleme iptal edildi");
  }

  // --- Güncel eşleme ve etap varsayılanı

  @Transactional(readOnly = true)
  public CurrentAssignmentResponse current(UUID vehicleId, LocalDate date) {
    scope.requireVisible(findVehicle(vehicleId).getBranchId());
    Defaults defaults = defaultsFor(vehicleId, date);
    Driver driver =
        defaults.driverId() == null
            ? null
            : drivers
                .findById(defaults.driverId())
                .filter(d -> visible(d.getBranchId()))
                .orElse(null);
    Vehicle trailer =
        defaults.trailerId() == null
            ? null
            : vehicles
                .findById(defaults.trailerId())
                .filter(v -> visible(v.getBranchId()))
                .orElse(null);
    return new CurrentAssignmentResponse(
        vehicleId,
        date,
        driver == null ? null : driver.getId(),
        driver == null ? null : driver.getFullName(),
        trailer == null ? null : trailer.getId(),
        trailer == null ? null : trailer.getPlate());
  }

  /** Verilen gün geçerli eşlemeler (kapsam denetimi çağırana aittir). */
  @Transactional(readOnly = true)
  public Defaults defaultsFor(UUID vehicleId, LocalDate date) {
    UUID driverId =
        driverAssignments.overlappingByVehicle(vehicleId, date, date).stream()
            .findFirst()
            .map(VehicleDriverAssignment::getDriverId)
            .orElse(null);
    UUID trailerId =
        trailerAssignments.overlappingByTractor(vehicleId, date, date).stream()
            .findFirst()
            .map(TractorTrailerAssignment::getTrailerId)
            .orElse(null);
    return new Defaults(driverId, trailerId);
  }

  // --- yardımcılar

  /**
   * Güncel kaydı yeni başlangıçtan bir gün önceyle kapatır; aynı günse kaydın yerine geçilir
   * (silinir); yeni başlangıç güncel kayıttan önceyse çakışmadır.
   */
  private void end(
      AuditableEntity assignment,
      UUID id,
      LocalDate currentFrom,
      LocalDate newFrom,
      List<UUID> replaced,
      Consumer<LocalDate> close) {
    if (newFrom.isAfter(currentFrom)) {
      close.accept(newFrom.minusDays(1));
    } else if (newFrom.isEqual(currentFrom)) {
      assignment.markDeleted();
      replaced.add(id);
    } else {
      throw overlap();
    }
  }

  private void recordReplaced(List<UUID> replaced, String kind) {
    replaced.forEach(
        id ->
            audit.record(
                AuditEvent.FLEET_ASSIGNMENT_REPLACED,
                kind + ":" + id,
                "Aynı gün yeni eşlemeyle değiştirildi"));
  }

  private List<DriverAssignmentResponse> toDriverResponses(List<VehicleDriverAssignment> rows) {
    Map<UUID, String> plates =
        names(
            rows.stream().map(VehicleDriverAssignment::getVehicleId).toList(),
            vehicles::findAllById,
            Vehicle::getId,
            Vehicle::getBranchId,
            Vehicle::getPlate);
    Map<UUID, String> names =
        names(
            rows.stream().map(VehicleDriverAssignment::getDriverId).toList(),
            drivers::findAllById,
            Driver::getId,
            Driver::getBranchId,
            Driver::getFullName);
    return rows.stream()
        .map(
            a ->
                new DriverAssignmentResponse(
                    a.getId(),
                    plates.containsKey(a.getVehicleId()) ? a.getVehicleId() : null,
                    plates.get(a.getVehicleId()),
                    names.containsKey(a.getDriverId()) ? a.getDriverId() : null,
                    names.get(a.getDriverId()),
                    a.getValidFrom(),
                    a.getValidTo(),
                    a.getNote()))
        .toList();
  }

  private List<TrailerAssignmentResponse> toTrailerResponses(List<TractorTrailerAssignment> rows) {
    Set<UUID> ids = new HashSet<>();
    rows.forEach(
        a -> {
          ids.add(a.getTractorId());
          ids.add(a.getTrailerId());
        });
    Map<UUID, String> plates =
        names(ids, vehicles::findAllById, Vehicle::getId, Vehicle::getBranchId, Vehicle::getPlate);
    return rows.stream()
        .map(
            a ->
                new TrailerAssignmentResponse(
                    a.getId(),
                    plates.containsKey(a.getTractorId()) ? a.getTractorId() : null,
                    plates.get(a.getTractorId()),
                    plates.containsKey(a.getTrailerId()) ? a.getTrailerId() : null,
                    plates.get(a.getTrailerId()),
                    a.getValidFrom(),
                    a.getValidTo(),
                    a.getNote()))
        .toList();
  }

  /** Kimlik → ad/plaka; kullanıcının iş yeri kapsamı dışındaki kayıtlar haritaya girmez. */
  private <T> Map<UUID, String> names(
      Collection<UUID> ids,
      Function<Collection<UUID>, List<T>> load,
      Function<T, UUID> idOf,
      Function<T, UUID> branchOf,
      Function<T, String> nameOf) {
    if (ids.isEmpty()) {
      return Map.of();
    }
    return load.apply(new HashSet<>(ids)).stream()
        .filter(row -> visible(branchOf.apply(row)))
        .collect(Collectors.toMap(idOf, nameOf, (a, b) -> a));
  }

  private boolean visible(UUID branchId) {
    Set<UUID> allowed = scope.allowedOrNull();
    return branchId == null || allowed == null || allowed.contains(branchId);
  }

  private LocalDate requireNotTooFar(LocalDate from) {
    if (from.isAfter(clock.today().plusDays(MAX_DAYS_AHEAD))) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "ASSIGNMENT_DATE_TOO_FAR",
          "Eşleme başlangıcı en çok " + MAX_DAYS_AHEAD + " gün ileri olabilir.");
    }
    return from;
  }

  private static void requireMotorized(Vehicle vehicle) {
    if (vehicle.getKind() == VehicleKind.TRAILER) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "VEHICLE_IS_TRAILER",
          "Dorseye sürücü ya da dorse eşlenemez.");
    }
  }

  private static void requireNotBefore(LocalDate validTo, LocalDate validFrom) {
    if (validTo.isBefore(validFrom)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "ASSIGNMENT_DATES_INVALID",
          "Bitiş tarihi başlangıçtan önce olamaz.");
    }
  }

  private Vehicle findVehicle(UUID id) {
    return vehicles.findById(id).orElseThrow(AssignmentService::vehicleNotFound);
  }

  private Driver findDriver(UUID id) {
    return drivers.findById(id).orElseThrow(AssignmentService::driverNotFound);
  }

  private Vehicle lockVehicle(UUID id) {
    return vehicles.findForUpdate(id).orElseThrow(AssignmentService::vehicleNotFound);
  }

  private static BusinessException overlap() {
    return new BusinessException(
        HttpStatus.UNPROCESSABLE_ENTITY,
        "ASSIGNMENT_OVERLAP",
        "Bu tarih aralığı mevcut bir eşlemeyle çakışıyor.");
  }

  private static BusinessException assignmentNotFound() {
    return new BusinessException(
        HttpStatus.NOT_FOUND, "ASSIGNMENT_NOT_FOUND", "Güncel eşleme bulunamadı.");
  }

  private static BusinessException vehicleNotFound() {
    return new BusinessException(HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı.");
  }

  private static BusinessException driverNotFound() {
    return new BusinessException(HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı.");
  }
}
