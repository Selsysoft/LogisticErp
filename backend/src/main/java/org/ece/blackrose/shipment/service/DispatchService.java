package org.ece.blackrose.shipment.service;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.costshare.domain.CostShareTypes.SourceType;
import org.ece.blackrose.costshare.service.CostShareService;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.FleetTypes.Availability;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;
import org.ece.blackrose.fleet.domain.FleetTypes.Ownership;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleKind;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.service.AssignmentService;
import org.ece.blackrose.fleet.service.DriverLeaveRequestService;
import org.ece.blackrose.fleet.service.FleetInsightService;
import org.ece.blackrose.fleet.service.FleetInsightService.AvailabilityContext;
import org.ece.blackrose.fleet.service.FleetRegistryService;
import org.ece.blackrose.fleet.service.OdometerService;
import org.ece.blackrose.fleet.service.ResourceBusyProvider;
import org.ece.blackrose.fleet.service.VehicleOperationStatusService;
import org.ece.blackrose.fleet.web.FleetDtos.AvailabilityResponse;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentCargo;
import org.ece.blackrose.shipment.domain.ShipmentEvent;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.domain.ShipmentLeg.TransportInfo;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ChangeEntity;
import org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.EventType;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.TransportMode;
import org.ece.blackrose.shipment.domain.TripCost;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentCargoRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentEventRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentLegRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.TripCostRepository;
import org.ece.blackrose.shipment.web.ShipmentDtos.AssignLegRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.AssignmentResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.BoardRow;
import org.ece.blackrose.shipment.web.ShipmentDtos.CandidatesResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.LegResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.SaveLegRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.SwapLegRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.TransportDetailsRequest;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Etap planlama ve kaynak atama. Çakışma ve belge kuralları burada uygulanır. */
@Service
public class DispatchService implements ResourceBusyProvider {

  private static final BigDecimal KG_PER_TON = new BigDecimal("1000");
  private static final String CARRIER_ADR_WARNING =
      "ADR'li yük: taşeronun ADR yetkisi ve belgeleri ayrıca kontrol edilmelidir.";
  private static final Set<ShipmentStatus> EDITABLE =
      Set.of(ShipmentStatus.QUOTED, ShipmentStatus.PLANNED);
  private static final Set<ShipmentStatus> TRANSPORT_LOCKED =
      Set.of(ShipmentStatus.CANCELLED, ShipmentStatus.INVOICED, ShipmentStatus.CLOSED);
  private static final int EVENT_MESSAGE_MAX = 500;
  private static final String DRIVER_ON_LEAVE = "DRIVER_ON_LEAVE";
  private static final Set<ShipmentStatus> ON_ROAD =
      Set.of(ShipmentStatus.LOADED, ShipmentStatus.IN_TRANSIT);

  private final ShipmentLegRepository legs;
  private final ShipmentRepository shipments;
  private final ShipmentCargoRepository cargo;
  private final ShipmentEventRepository events;
  private final TripCostRepository costs;
  private final VehicleRepository vehicles;
  private final DriverRepository drivers;
  private final AccountRepository accounts;
  private final FleetInsightService insights;
  private final ExchangeRateService rates;
  private final ShipmentViews views;
  private final TenantClock clock;
  private final BranchScopeService scope;
  private final AssignmentService assignments;
  private final OdometerService odometer;
  private final ShipmentChangeLogService changeLog;
  private final AuditService audit;
  private final DriverLeaveRequestService leaves;
  private final CostShareService costShares;
  private final VehicleOperationStatusService operationStatus;

  @SuppressWarnings("java:S107")
  public DispatchService(
      ShipmentLegRepository legs,
      ShipmentRepository shipments,
      ShipmentCargoRepository cargo,
      ShipmentEventRepository events,
      TripCostRepository costs,
      VehicleRepository vehicles,
      DriverRepository drivers,
      AccountRepository accounts,
      FleetInsightService insights,
      ExchangeRateService rates,
      ShipmentViews views,
      TenantClock clock,
      BranchScopeService scope,
      AssignmentService assignments,
      OdometerService odometer,
      ShipmentChangeLogService changeLog,
      AuditService audit,
      DriverLeaveRequestService leaves,
      CostShareService costShares,
      VehicleOperationStatusService operationStatus) {
    this.operationStatus = operationStatus;
    this.leaves = leaves;
    this.costShares = costShares;
    this.changeLog = changeLog;
    this.audit = audit;
    this.odometer = odometer;
    this.scope = scope;
    this.assignments = assignments;
    this.legs = legs;
    this.shipments = shipments;
    this.cargo = cargo;
    this.events = events;
    this.costs = costs;
    this.vehicles = vehicles;
    this.drivers = drivers;
    this.accounts = accounts;
    this.insights = insights;
    this.rates = rates;
    this.views = views;
    this.clock = clock;
  }

  @Transactional
  public ShipmentLeg addLeg(UUID shipmentId, SaveLegRequest request) {
    Shipment shipment = lockEditable(shipmentId);
    ensureOrder(request.plannedStart(), request.plannedEnd());
    int next =
        legs.findByShipmentIdOrderBySequenceNo(shipmentId).stream()
                .mapToInt(ShipmentLeg::getSequenceNo)
                .max()
                .orElse(0)
            + 1;
    ShipmentLeg leg =
        new ShipmentLeg(
            shipment.getId(),
            next,
            request.origin(),
            request.destination(),
            request.plannedStart(),
            request.plannedEnd());
    if (request.transport() != null) {
      leg.applyTransportInfo(LegTransport.toInfo(request.transport()));
      leg.changeTransportMode(request.transport().transportMode());
    }
    return legs.save(leg);
  }

  /**
   * Etap taşıma bilgisi (P6-B4, 1.38): grup bütün olarak değişir, taşıma şekli boşsa korunur. Yola
   * çıkmış seferde de güncellenir (takip, kantar); iptal, faturalı ve kapalı seferde değişmez.
   * İkinci nakliye bedeli yalnız bilgidir, gider/cari satırı yazılmaz.
   */
  @Transactional
  public ShipmentLeg updateTransport(UUID legId, TransportDetailsRequest request) {
    ShipmentLeg leg = findLeg(legId);
    Shipment shipment = shipments.findForUpdate(leg.getShipmentId()).orElseThrow();
    if (TRANSPORT_LOCKED.contains(shipment.getStatus())) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "SHIPMENT_NOT_EDITABLE",
          "İptal, faturalı ya da kapalı seferin taşıma bilgisi değiştirilemez.");
    }
    TransportInfo before = leg.transportInfo();
    TransportMode modeBefore = leg.getTransportMode();
    TransportInfo after = LegTransport.toInfo(request);
    if (!FinancialMask.visible()) {
      // Mali izni olmayan kullanıcı bedeli maskeli (boş) görür; grubu kaydederken bedel korunur.
      after = LegTransport.keepSecondCarrierMoney(after, before);
    }
    leg.applyTransportInfo(after);
    if (request != null && request.transportMode() != null) {
      leg.changeTransportMode(request.transportMode());
    }
    logLeg(leg, "transportMode", modeBefore, leg.getTransportMode(), null);
    logTransportChanges(leg, before, after);
    return leg;
  }

  /** Mali olmayan alanların değişimi; ikinci nakliye bedeli günlüğe girmez (mali veri). */
  private void logTransportChanges(ShipmentLeg leg, TransportInfo before, TransportInfo after) {
    for (RecordComponent component : TransportInfo.class.getRecordComponents()) {
      String name = component.getName();
      if (name.startsWith("secondCarrierAmount") || name.startsWith("secondCarrierCurrency")) {
        continue;
      }
      try {
        Object oldValue = component.getAccessor().invoke(before);
        Object newValue = component.getAccessor().invoke(after);
        logLeg(leg, name, oldValue, newValue, null);
      } catch (ReflectiveOperationException e) {
        throw new IllegalStateException("Taşıma bilgisi okunamadı: " + name, e);
      }
    }
  }

  @Transactional
  public void removeLeg(UUID legId) {
    ShipmentLeg leg = findLeg(legId);
    Shipment shipment = lockEditable(leg.getShipmentId());
    if (legs.findByShipmentIdOrderBySequenceNo(leg.getShipmentId()).size() <= 1) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "LAST_LEG", "Seferin en az bir etabı olmalıdır.");
    }
    removeCarrierCost(legId, shipment.getNumber());
    leg.markDeleted();
    audit.record(
        AuditEvent.SHIPMENT_LEG_DELETED,
        shipment.getNumber(),
        "etap " + leg.getSequenceNo() + ": " + leg.getOrigin() + " -> " + leg.getDestination());
  }

  /**
   * Aynı anda iki istek aynı kaynağı atamasın diye araç ve sürücü satırları kilitlenir. Çakışma her
   * zaman engeller; belge sorunu firma ayarına göre engeller veya uyarı döner.
   */
  @Transactional
  public AssignmentResponse assign(UUID legId, AssignLegRequest request) {
    ShipmentLeg leg = findLeg(legId);
    lockEditable(leg.getShipmentId());
    boolean carrier = request.carrierAccountId() != null;
    boolean ownFleet =
        request.vehicleId() != null || request.driverId() != null || request.trailerId() != null;
    if (carrier == ownFleet) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "ASSIGNMENT_INVALID",
          "Araç ve sürücü ya da taşeron seçilmelidir; ikisi birlikte seçilemez.");
    }
    LegResponse before = views.legResponses(List.of(leg)).get(0);
    List<String> warnings = new ArrayList<>();
    if (carrier) {
      warnings.addAll(assignCarrier(leg, request));
    } else {
      AssignLegRequest effective = withFleetDefaults(leg, request, warnings);
      warnings.addAll(assignOwnFleet(leg, effective));
    }
    // İlk atama değişiklik değildir; atanmış etabın kaynağı değişirse günlüğe (DA-1 1.1).
    if (hasResource(before)) {
      logResources(leg, before, views.legResponses(List.of(leg)).get(0), null);
    }
    events.save(
        new ShipmentEvent(
            leg.getShipmentId(),
            EventType.NOTE,
            null,
            null,
            "Etap " + leg.getSequenceNo() + " atandı"));
    LegResponse response = views.legResponses(List.of(leg)).get(0);
    return new AssignmentResponse(response, warnings);
  }

  /**
   * Araç seçilip sürücü ya da dorse boş bırakıldıysa etabın başlangıç günü geçerli kalıcı eşleme
   * (DA-2 2.1) varsayılan olur; istekte verilen değere dokunulmaz. {@code useFleetDefaults=false}
   * boş alanı boş bırakır (ör. dorsesiz çekici). Varsayılan kaynak bu etapta kullanılamıyorsa
   * (çakışma, engelleyen belge/takvim, ADR) eklenmez ve uyarı döner; kullanıcının seçmediği kaynak
   * atamayı engellemez.
   */
  private AssignLegRequest withFleetDefaults(
      ShipmentLeg leg, AssignLegRequest request, List<String> warnings) {
    if (request.vehicleId() == null
        || Boolean.FALSE.equals(request.useFleetDefaults())
        || (request.driverId() != null && request.trailerId() != null)) {
      return request;
    }
    AssignmentService.Defaults defaults =
        assignments.defaultsFor(request.vehicleId(), clock.dateOf(leg.getPlannedStart()));
    UUID trailerId = request.trailerId();
    if (trailerId == null && defaults.trailerId() != null) {
      trailerId =
          usableDefault(leg, SubjectType.VEHICLE, defaults.trailerId(), "dorse", warnings)
              ? defaults.trailerId()
              : null;
    }
    UUID driverId = request.driverId();
    if (driverId == null && defaults.driverId() != null) {
      driverId =
          usableDefault(leg, SubjectType.DRIVER, defaults.driverId(), "sürücü", warnings)
              ? defaults.driverId()
              : null;
    }
    return new AssignLegRequest(
        request.vehicleId(),
        trailerId,
        driverId,
        request.carrierAccountId(),
        request.carrierCost(),
        request.transportMode(),
        null,
        null,
        null,
        null,
        request.useFleetDefaults());
  }

  /** Varsayılan kaynak bu etapta atanabilir mi; değilse nedeni uyarıya yazılır. */
  private boolean usableDefault(
      ShipmentLeg leg, SubjectType type, UUID id, String label, List<String> warnings) {
    LocalDate from = clock.dateOf(leg.getPlannedStart());
    LocalDate to = clock.dateOf(leg.getPlannedEnd());
    AvailabilityResponse status = insights.check(type, id, from, to);
    String reason = null;
    if (!legs.conflicting(leg.getId(), Set.of(id), leg.getPlannedStart(), leg.getPlannedEnd())
        .isEmpty()) {
      reason = "aynı zaman aralığında başka seferde";
    } else if (status.availability() == Availability.BLOCKED) {
      reason = describe(status.issues());
    } else if (hasDangerousGoods(leg.getShipmentId())) {
      DocumentType adr =
          type == SubjectType.DRIVER ? DocumentType.DRIVER_ADR : DocumentType.VEHICLE_ADR;
      reason =
          insights
              .documentIssue(type, id, adr, to)
              .filter(issue -> insights.blocksOnExpired())
              .map(issue -> describe(List.of(issue)))
              .orElse(null);
    }
    if (reason == null) {
      return true;
    }
    warnings.add("Kalıcı " + label + " " + status.name() + " eklenmedi: " + reason);
    return false;
  }

  /**
   * Atanmış öz filo etabında tarih değişir ya da yüke ADR eklenirse kaynakların belge, takvim ve
   * ADR kuralları yeni aralıkta yeniden denetlenir (DA-1 1.7): BLOCK politikasında 422 {@code
   * DOCUMENTS_INVALID}; WARN politikasında uyarılar döner. Taşeron ya da atanmamış etap atlanır.
   */
  public List<String> recheckCompliance(
      ShipmentLeg leg, Instant start, Instant end, boolean dangerous) {
    List<String> warnings = new ArrayList<>();
    if (leg.getVehicleId() == null || leg.getDriverId() == null) {
      return warnings;
    }
    LocalDate from = clock.dateOf(start);
    LocalDate to = clock.dateOf(end);
    collectCompliance(SubjectType.VEHICLE, leg.getVehicleId(), from, to, warnings);
    collectCompliance(
        SubjectType.DRIVER, leg.getDriverId(), from, to, foreignOf(leg.getShipmentId()), warnings);
    if (leg.getTrailerId() != null) {
      collectCompliance(SubjectType.VEHICLE, leg.getTrailerId(), from, to, warnings);
    }
    if (dangerous) {
      requireAdr(
          SubjectType.VEHICLE, leg.getVehicleId(), DocumentType.VEHICLE_ADR, from, to, warnings);
      requireAdr(
          SubjectType.DRIVER, leg.getDriverId(), DocumentType.DRIVER_ADR, from, to, warnings);
      if (leg.getTrailerId() != null) {
        requireAdr(
            SubjectType.VEHICLE, leg.getTrailerId(), DocumentType.VEHICLE_ADR, from, to, warnings);
      }
    }
    return warnings;
  }

  private List<String> assignOwnFleet(ShipmentLeg leg, AssignLegRequest request) {
    if (request.vehicleId() == null || request.driverId() == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "ASSIGNMENT_INVALID", "Araç ve sürücü birlikte seçilmelidir.");
    }
    Vehicle vehicle = lockVehicle(request.vehicleId());
    if (vehicle.getKind() == VehicleKind.TRAILER) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "VEHICLE_IS_TRAILER", "Dorse, araç olarak atanamaz.");
    }
    Set<UUID> resources = new HashSet<>(Set.of(request.vehicleId(), request.driverId()));
    if (request.trailerId() != null) {
      Vehicle trailer = lockVehicle(request.trailerId());
      if (trailer.getKind() != VehicleKind.TRAILER) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "TRAILER_INVALID", "Seçilen kayıt dorse değil.");
      }
      resources.add(request.trailerId());
    }
    Driver driver =
        drivers
            .findForUpdate(request.driverId())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı."));

    ensureNoConflict(leg, resources);

    LocalDate from = clock.dateOf(leg.getPlannedStart());
    LocalDate to = clock.dateOf(leg.getPlannedEnd());
    List<String> warnings = new ArrayList<>();
    collectCompliance(SubjectType.VEHICLE, request.vehicleId(), from, to, warnings);
    collectCompliance(
        SubjectType.DRIVER, request.driverId(), from, to, foreignOf(leg.getShipmentId()), warnings);
    // Onaylı izinle çakışan etap engellenmez, uyarı döner (P4b-B2b).
    if (leaves.onApprovedLeave(driver.getId(), from, to)) {
      warnings.add(driver.getFullName() + " · " + DRIVER_ON_LEAVE);
    }
    if (request.trailerId() != null) {
      collectCompliance(SubjectType.VEHICLE, request.trailerId(), from, to, warnings);
    }
    if (hasDangerousGoods(leg.getShipmentId())) {
      requireAdr(
          SubjectType.VEHICLE, request.vehicleId(), DocumentType.VEHICLE_ADR, from, to, warnings);
      requireAdr(
          SubjectType.DRIVER, request.driverId(), DocumentType.DRIVER_ADR, from, to, warnings);
      if (request.trailerId() != null) {
        requireAdr(
            SubjectType.VEHICLE, request.trailerId(), DocumentType.VEHICLE_ADR, from, to, warnings);
      }
    }
    removeCarrierCost(leg);
    if (leg.getVehicleId() != null && !leg.getVehicleId().equals(request.vehicleId())) {
      odometer.clearLeg(leg);
    }
    leg.assignOwnFleet(request.vehicleId(), request.trailerId(), request.driverId());
    // Yeni atamada aracın elle operasyon durumu sıfırlanır (P6-B10).
    operationStatus.resetOnAssignment(request.vehicleId());
    return warnings;
  }

  private List<String> assignCarrier(ShipmentLeg leg, AssignLegRequest request) {
    if (request.carrierCost() == null || request.carrierCost().amount().signum() <= 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "CARRIER_COST_REQUIRED", "Taşeron maliyeti girilmelidir.");
    }
    boolean validCarrier =
        accounts
            .findById(request.carrierAccountId())
            .filter(
                account ->
                    account.getType() == AccountType.CARRIER
                        || account.getType() == AccountType.SUPPLIER)
            .isPresent();
    if (!validCarrier) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "CARRIER_INVALID", "Seçilen cari taşeron değil.");
    }
    removeCarrierCost(leg);
    if (leg.getVehicleId() != null) {
      odometer.clearLeg(leg);
    }
    boolean sameCarrier = request.carrierAccountId().equals(leg.getCarrierAccountId());
    leg.assignCarrier(request.carrierAccountId());
    describeCarrierVehicle(leg, request, sameCarrier);
    if (request.transportMode() != null) {
      leg.changeTransportMode(request.transportMode());
    }
    var conversion =
        rates.convert(request.carrierCost(), clock.dateOf(leg.getPlannedStart()), null);
    costs.save(
        new TripCost(
            leg.getShipmentId(),
            leg.getId(),
            CostKind.SUBCONTRACTOR,
            request.carrierAccountId(),
            null,
            request.carrierCost(),
            conversion.tlAmount(),
            "Etap " + leg.getSequenceNo() + " taşeron"));
    return hasDangerousGoods(leg.getShipmentId()) ? List.of(CARRIER_ADR_WARNING) : List.of();
  }

  /**
   * Taşeron aracının plaka, dorse ve şoförü (2.12). Taşeron aynı kalıp istekte dördü de boşsa
   * etaptaki bilgi korunur; taşeron değiştiyse eski taşeronun aracı etapta kalmaz. Plaka bir piyasa
   * (SUBCONTRACTED) aracının kartıyla eşleşirse boş bırakılan şoför adı ve telefonu karttan gelir
   * (2.8).
   */
  private void describeCarrierVehicle(
      ShipmentLeg leg, AssignLegRequest request, boolean sameCarrier) {
    String plate = plate(request.carrierPlate());
    String trailerPlate = plate(request.carrierTrailerPlate());
    String driverName = blankToNull(request.carrierDriverName());
    String driverPhone = blankToNull(request.carrierDriverPhone());
    if (plate == null && trailerPlate == null && driverName == null && driverPhone == null) {
      if (!sameCarrier) {
        leg.describeCarrierVehicle(null, null, null, null);
      }
      return;
    }
    if (plate != null && (driverName == null || driverPhone == null)) {
      Vehicle market =
          vehicles
              .findByPlate(plate)
              .filter(vehicle -> vehicle.getOwnership() == Ownership.SUBCONTRACTED)
              .orElse(null);
      if (market != null) {
        driverName = driverName != null ? driverName : market.getMarketDriverName();
        driverPhone = driverPhone != null ? driverPhone : market.getMarketDriverPhone();
      }
    }
    leg.describeCarrierVehicle(plate, trailerPlate, driverName, driverPhone);
  }

  /** Araç kütüğüyle aynı plaka biçimi (tek kaynak: {@link FleetRegistryService#normalizePlate}). */
  private static String plate(String raw) {
    String value = blankToNull(raw);
    return value == null ? null : FleetRegistryService.normalizePlate(value);
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private boolean hasDangerousGoods(UUID shipmentId) {
    return cargo.findByShipmentIdOrderByCreatedAt(shipmentId).stream()
        .anyMatch(item -> item.getAdrClass() != null && !item.getAdrClass().isBlank());
  }

  /** ADR belgesi de diğer belgeler gibi firma ayarına göre engeller veya uyarır. */
  private void requireAdr(
      SubjectType type,
      UUID id,
      DocumentType docType,
      LocalDate from,
      LocalDate to,
      List<String> warnings) {
    insights
        .documentIssue(type, id, docType, to)
        .ifPresent(
            issue -> {
              String name = insights.check(type, id, from, to).name();
              if (insights.blocksOnExpired()) {
                throw documentsInvalid(name, List.of(issue));
              }
              warnings.add(name + " · " + issue);
            });
  }

  /** ADR'li yükte adaylara eksik ADR belgesini de işler. */
  private AvailabilityResponse withAdr(
      AvailabilityResponse row, DocumentType docType, LocalDate to) {
    return insights
        .documentIssue(row.subjectType(), row.subjectId(), docType, to)
        .map(
            issue -> {
              List<String> issues = new ArrayList<>(row.issues());
              issues.add(issue);
              Availability availability =
                  insights.blocksOnExpired() || row.availability() == Availability.BLOCKED
                      ? Availability.BLOCKED
                      : Availability.WARNING;
              return new AvailabilityResponse(
                  row.subjectType(), row.subjectId(), row.name(), availability, issues);
            })
        .orElse(row);
  }

  /**
   * Taşeron değişirse veya etap öz filoya alınırsa eski maliyet kalmamalıdır. Cariye işlenmiş
   * (POSTED) taşeron gideri varken etap yeniden atanamaz ve silinemez: önce ters kaydı yapılır
   * (12.7 §3.3.3, OK-12.7-6). Yazılmamış (OPEN) satırlar silinir.
   */
  private void removeCarrierCost(ShipmentLeg leg) {
    String number = shipments.findById(leg.getShipmentId()).map(Shipment::getNumber).orElse("");
    removeCarrierCost(leg.getId(), number);
  }

  private void removeCarrierCost(UUID legId, String shipmentNumber) {
    List<TripCost> existing =
        costs.findByLegIdAndKindOrderByCreatedAt(legId, CostKind.SUBCONTRACTOR);
    if (existing.stream().anyMatch(cost -> cost.isPosted() || cost.getPostedAt() != null)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "COST_POSTED",
          "Cariye işlenmiş taşeron gideri var; önce ters kaydını yapın.");
    }
    // Silinen açık giderin payları (P4b-B4) ters kayıtla kapanır.
    for (TripCost cost : existing) {
      costShares.reverseAllFor(SourceType.TRIP_COST, cost.getId(), clock.today());
      cost.markDeleted();
      audit.record(
          AuditEvent.SHIPMENT_COST_DELETED,
          "TRIP_COST:" + cost.getId(),
          shipmentNumber + " taşeron (etap silindi)");
    }
    costs.flush();
  }

  private void ensureNoConflict(ShipmentLeg leg, Set<UUID> resources) {
    List<ShipmentLeg> conflicts =
        legs.conflicting(leg.getId(), resources, leg.getPlannedStart(), leg.getPlannedEnd());
    if (!conflicts.isEmpty()) {
      Shipment other = shipments.findById(conflicts.get(0).getShipmentId()).orElseThrow();
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "ASSIGNMENT_CONFLICT",
          "Kaynak aynı zaman aralığında " + other.getNumber() + " seferinde kullanılıyor.");
    }
  }

  private void collectCompliance(
      SubjectType type, UUID id, LocalDate from, LocalDate to, List<String> warnings) {
    collectCompliance(type, id, from, to, Set.of(), warnings);
  }

  /** {@code foreignCountries}: sürücünün yurt dışı belge kuralı için seferin TR dışı ülkeleri. */
  private void collectCompliance(
      SubjectType type,
      UUID id,
      LocalDate from,
      LocalDate to,
      Set<String> foreignCountries,
      List<String> warnings) {
    AvailabilityResponse status = insights.check(type, id, from, to, foreignCountries);
    if (status.availability() == Availability.BLOCKED) {
      if (status.issues().stream().allMatch(DispatchService::isDocumentIssue)) {
        throw documentsInvalid(status.name(), status.issues());
      }
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "RESOURCE_BLOCKED",
          status.name() + " atanamaz: " + describe(status.issues()));
    }
    if (status.availability() == Availability.WARNING) {
      status.issues().forEach(issue -> warnings.add(status.name() + " · " + issue));
    }
  }

  private static boolean isDocumentIssue(String issue) {
    return issue.startsWith("MISSING:")
        || issue.startsWith("EXPIRED:")
        || issue.startsWith("INTL_MISSING:")
        || issue.startsWith("INTL_EXPIRED:");
  }

  /** Seferin TR dışı ülkeleri (DA-19 yurt dışı belge kuralı); yurt içi seferde boş. */
  private Set<String> foreignOf(UUID shipmentId) {
    return shipments
        .findById(shipmentId)
        .map(
            shipment ->
                AvailabilityContext.foreignOf(
                    shipment.getOriginCountry(), shipment.getDestinationCountry()))
        .orElse(Set.of());
  }

  /**
   * Firma politikası BLOCK iken eksik ya da süresi dolmuş zorunlu belge (DA-1 1.7): 422, ayrıntıda
   * {@code "<ad> · <kod>"} listesi (uyarı biçimiyle aynı).
   */
  private static BusinessException documentsInvalid(String name, List<String> issues) {
    return new BusinessException(
        HttpStatus.UNPROCESSABLE_ENTITY,
        "DOCUMENTS_INVALID",
        name + " atanamaz: " + describe(issues),
        issues.stream().map(issue -> name + " · " + issue).toList());
  }

  /** Kullanıcıya gösterilen mesajda kodlar yerine okunur metin olur. */
  private static String describe(List<String> issues) {
    return issues.stream()
        .map(
            issue -> {
              String[] parts = issue.split(":", 2);
              return switch (parts[0]) {
                case "MISSING" -> "eksik belge " + documentName(parts[1]);
                case "EXPIRED" -> "süresi dolmuş belge " + documentName(parts[1]);
                case "INTL_MISSING" -> "yurt dışı için eksik belge " + documentName(parts[1]);
                case "INTL_EXPIRED" ->
                    "yurt dışı için süresi dolmuş belge " + documentName(parts[1]);
                case "LEAVE" -> "onaylı izinde";
                case "LEAVE_PENDING" -> "bekleyen izin talebi var";
                case "BUSY" -> "aynı dönemde başka seferde";
                case "CALENDAR" -> "takvimde kapalı";
                case "STATUS" -> "durumu uygun değil";
                default -> issue;
              };
            })
        .collect(Collectors.joining(", "));
  }

  private static String documentName(String code) {
    return switch (code) {
      case "INSPECTION" -> "muayene";
      case "TRAFFIC_INSURANCE" -> "trafik sigortası";
      case "LICENSE" -> "ehliyet";
      case "PSYCHOTECHNIC" -> "psikoteknik";
      case "KASKO" -> "kasko";
      case "K_CERTIFICATE" -> "K belgesi";
      case "U_ETT" -> "U-ETT";
      case "EXHAUST" -> "egzoz muayenesi";
      case "HEALTH" -> "sağlık raporu";
      case "VEHICLE_ADR" -> "araç ADR";
      case "DRIVER_ADR" -> "sürücü ADR";
      case "REGISTRATION" -> "ruhsat";
      case "CMR_INSURANCE" -> "CMR sigortası";
      default -> code;
    };
  }

  /**
   * Yoldaki (yüklenmiş ya da yolda) seferde araç, dorse ve sürücü değişimi (DA-1 1.2). Etap
   * planlanan başlangıcını geçtiyse değişim anında bölünür: eski etap {@code location}'da ve şu
   * anda kapanır (eski aracın km kaydı ve etap geçmişi korunur, kaynak serbest kalır), kalan yol
   * yeni kaynaklarla yeni etap olur; sonraki etapların sırası kayar. Etap henüz başlamadıysa kaynak
   * yerinde değişir. Boş sürücü/dorse kalıcı eşlemeden gelir (DA-2 2.1). Çakışma ve belge kuralları
   * normal atamayla aynıdır. Değişim günlüğe, zaman çizelgesine ve denetime yazılır. Taşeron etabı
   * bu uçla değişmez.
   */
  @Transactional
  public AssignmentResponse swap(UUID legId, SwapLegRequest request) {
    ShipmentLeg leg = findLeg(legId);
    Shipment shipment = lockOnRoad(leg.getShipmentId());
    if (leg.getCarrierAccountId() != null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "LEG_IS_CARRIER",
          "Taşerona verilmiş etapta araç değişimi taşeron aracı bilgisiyle yapılır.");
    }
    if (request.vehicleId().equals(leg.getVehicleId())
        && Objects.equals(request.trailerId(), leg.getTrailerId())
        && Objects.equals(request.driverId(), leg.getDriverId())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "SWAP_NO_CHANGE",
          "Araç, dorse ve sürücü etaptakiyle aynı; değişim yapılmadı.");
    }
    LegResponse before = views.legResponses(List.of(leg)).get(0);
    Instant at = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    ShipmentLeg target = leg;
    if (at.isAfter(leg.getPlannedStart())) {
      target = split(shipment, leg, at, request);
    }
    List<String> warnings = new ArrayList<>();
    AssignLegRequest effective =
        withFleetDefaults(
            target,
            new AssignLegRequest(
                request.vehicleId(),
                request.trailerId(),
                request.driverId(),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                request.useFleetDefaults()),
            warnings);
    warnings.addAll(assignOwnFleet(target, effective));
    LegResponse after = views.legResponses(List.of(target)).get(0);
    logResources(target, before, after, request.reason());
    String summary = describeSwap(before, after);
    // Neden günlükte tam durur; zaman çizelgesi iletisi sütun sınırına (500) kırpılır.
    events.save(
        new ShipmentEvent(
            shipment.getId(),
            EventType.NOTE,
            null,
            null,
            clip(
                "Etap "
                    + target.getSequenceNo()
                    + " kaynak değişimi: "
                    + summary
                    + " ("
                    + request.reason()
                    + ")",
                EVENT_MESSAGE_MAX)));
    audit.record(AuditEvent.SHIPMENT_RESOURCE_SWAPPED, shipment.getNumber(), summary);
    return new AssignmentResponse(after, warnings);
  }

  private static String clip(String value, int max) {
    return value.length() <= max ? value : value.substring(0, max - 1) + "…";
  }

  /**
   * Etabı {@code at} anında böler; yeni etap aynı varışla, istenen tahmini varışa (yoksa eski plan
   * bitişine) kadar açılır. Plan bitişi geçmiş etapta tahmini varış zorunludur; son etapta seferin
   * teslim tarihi gerekirse ileri alınır (günlüğe).
   */
  private ShipmentLeg split(
      Shipment shipment, ShipmentLeg leg, Instant at, SwapLegRequest request) {
    String location = request.location() == null ? null : request.location().trim();
    if (location == null || location.isEmpty()) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "SWAP_LOCATION_REQUIRED",
          "Yolda değişimde değişimin yapıldığı yer yazılmalıdır.");
    }
    for (ShipmentLeg later : legs.findByShipmentIdOrderBySequenceNo(leg.getShipmentId())) {
      if (later.getSequenceNo() > leg.getSequenceNo()) {
        later.renumber(later.getSequenceNo() + 1);
      }
    }
    Instant end = request.plannedEnd() != null ? request.plannedEnd() : leg.getPlannedEnd();
    if (!end.isAfter(at)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          request.plannedEnd() == null ? "SWAP_END_REQUIRED" : "SWAP_END_INVALID",
          request.plannedEnd() == null
              ? "Etabın planlanan bitişi geçmiş; yeni araç için tahmini varış yazılmalıdır."
              : "Tahmini varış değişim anından sonra olmalıdır.");
    }
    boolean last =
        legs.findByShipmentIdOrderBySequenceNo(leg.getShipmentId()).stream()
            .noneMatch(other -> other.getSequenceNo() > leg.getSequenceNo());
    if (last && end.isAfter(shipment.getPlannedDelivery())) {
      changeLog.record(
          shipment.getId(),
          ChangeEntity.SHIPMENT,
          shipment.getId(),
          "plannedDelivery",
          shipment.getPlannedDelivery(),
          end,
          request.reason());
      shipment.reschedule(shipment.getPlannedPickup(), end);
    }
    ShipmentLeg next =
        new ShipmentLeg(
            leg.getShipmentId(), leg.getSequenceNo() + 1, location, leg.getDestination(), at, end);
    next.changeTransportMode(leg.getTransportMode());
    logLeg(leg, "destination", leg.getDestination(), location, request.reason());
    logLeg(leg, "plannedEnd", leg.getPlannedEnd(), at, request.reason());
    leg.changeRoute(leg.getOrigin(), location);
    leg.reschedule(leg.getPlannedStart(), at);
    ShipmentLeg saved = legs.save(next);
    changeLog.record(
        leg.getShipmentId(),
        ChangeEntity.LEG,
        saved.getId(),
        "split",
        "Etap " + leg.getSequenceNo(),
        "Etap " + saved.getSequenceNo() + " " + location + " → " + saved.getDestination(),
        request.reason());
    legs.flush();
    return saved;
  }

  private static boolean hasResource(LegResponse leg) {
    return leg.vehicleId() != null
        || leg.trailerId() != null
        || leg.driverId() != null
        || leg.carrierAccountId() != null;
  }

  /** Araç, dorse, sürücü ve taşeron değişimini okunur adlarla günlüğe yazar. */
  private void logResources(ShipmentLeg leg, LegResponse before, LegResponse after, String reason) {
    logLeg(leg, "vehicle", before.vehiclePlate(), after.vehiclePlate(), reason);
    logLeg(leg, "trailer", before.trailerPlate(), after.trailerPlate(), reason);
    logLeg(leg, "driver", before.driverName(), after.driverName(), reason);
    logLeg(leg, "carrier", before.carrierName(), after.carrierName(), reason);
  }

  private void logLeg(
      ShipmentLeg leg, String field, Object oldValue, Object newValue, String reason) {
    changeLog.record(
        leg.getShipmentId(), ChangeEntity.LEG, leg.getId(), field, oldValue, newValue, reason);
  }

  private static String describeSwap(LegResponse before, LegResponse after) {
    List<String> parts = new ArrayList<>();
    if (!Objects.equals(before.vehiclePlate(), after.vehiclePlate())) {
      parts.add("araç " + before.vehiclePlate() + " → " + after.vehiclePlate());
    }
    if (!Objects.equals(before.trailerPlate(), after.trailerPlate())) {
      parts.add("dorse " + before.trailerPlate() + " → " + after.trailerPlate());
    }
    if (!Objects.equals(before.driverName(), after.driverName())) {
      parts.add("sürücü " + before.driverName() + " → " + after.driverName());
    }
    return parts.isEmpty() ? "değişiklik yok" : String.join(", ", parts);
  }

  private Shipment lockOnRoad(UUID shipmentId) {
    Shipment shipment =
        shipments
            .findForUpdate(shipmentId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "SHIPMENT_NOT_FOUND", "Sefer bulunamadı."));
    scope.requireVisible(shipment.getBranchId());
    if (!ON_ROAD.contains(shipment.getStatus())) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "SHIPMENT_NOT_ON_ROAD",
          "Araç değişimi yalnız yüklenmiş ya da yoldaki seferde yapılır; planlı seferde etap ataması"
              + " kullanılır.");
    }
    return shipment;
  }

  /** Etabın tarihlerinde uygun kaynaklar; kapasite yükün ağırlığına göre süzülür. */
  @Transactional(readOnly = true)
  public CandidatesResponse candidates(UUID legId) {
    ShipmentLeg leg = findLeg(legId);
    LocalDate from = clock.dateOf(leg.getPlannedStart());
    LocalDate to = clock.dateOf(leg.getPlannedEnd());
    BigDecimal weightTon = weightTon(leg.getShipmentId());
    Map<UUID, Vehicle> all = ShipmentViews.index(vehicles.findAll(), Vehicle::getId);

    List<AvailabilityResponse> motorized = new ArrayList<>();
    List<AvailabilityResponse> trailers = new ArrayList<>();
    boolean dangerous = hasDangerousGoods(leg.getShipmentId());
    // DA-19: etabın kendi ataması doluluğa sayılmaz; yurt dışı seferde sürücü belge kuralı işler.
    AvailabilityContext ctx = new AvailabilityContext(foreignOf(leg.getShipmentId()), leg.getId());
    for (AvailabilityResponse listed :
        insights.availability(SubjectType.VEHICLE, from, to, null, ctx)) {
      AvailabilityResponse row = dangerous ? withAdr(listed, DocumentType.VEHICLE_ADR, to) : listed;
      Vehicle vehicle = all.get(row.subjectId());
      if (vehicle == null) {
        // Uygunluk sorgusu araç listesinden sonra okunur (ayrı anlık görüntü): arada eklenen araç
        // bir sonraki istekte gelir; NPE ile 500 dönülmez (12.1 son kapı, paralel e2e).
        continue;
      }
      boolean fits =
          vehicle.getKind() == VehicleKind.TRACTOR
              || vehicle.getCapacityTon() == null
              || vehicle.getCapacityTon().compareTo(weightTon) >= 0;
      if (fits) {
        (vehicle.getKind() == VehicleKind.TRAILER ? trailers : motorized).add(row);
      }
    }
    Comparator<AvailabilityResponse> usableFirst =
        Comparator.comparing(AvailabilityResponse::availability);
    motorized.sort(usableFirst);
    trailers.sort(usableFirst);
    List<AvailabilityResponse> people = new ArrayList<>();
    for (AvailabilityResponse listed :
        insights.availability(SubjectType.DRIVER, from, to, null, ctx)) {
      people.add(dangerous ? withAdr(listed, DocumentType.DRIVER_ADR, to) : listed);
    }
    people.sort(usableFirst);
    return new CandidatesResponse(motorized, trailers, people);
  }

  @Transactional(readOnly = true)
  public List<BoardRow> board(LocalDate from, LocalDate to) {
    Instant start = clock.startOf(from);
    Instant end = clock.startOf(to.plusDays(1));
    List<ShipmentLeg> active = legs.activeBetween(start, end);
    Set<UUID> allowed = scope.allowedOrNull();
    Map<UUID, Shipment> byId =
        ShipmentViews.index(
            shipments.findAllById(active.stream().map(ShipmentLeg::getShipmentId).toList()).stream()
                .filter(shipment -> allowed == null || allowed.contains(shipment.getBranchId()))
                .toList(),
            Shipment::getId);
    List<ShipmentLeg> visible =
        active.stream().filter(leg -> byId.containsKey(leg.getShipmentId())).toList();
    Map<UUID, LegResponse> responses =
        ShipmentViews.index(views.legResponses(visible), LegResponse::id);
    return visible.stream()
        .sorted(Comparator.comparing(ShipmentLeg::getPlannedStart))
        .map(
            leg -> {
              Shipment shipment = byId.get(leg.getShipmentId());
              return new BoardRow(
                  shipment.getId(),
                  shipment.getNumber(),
                  shipment.getStatus(),
                  responses.get(leg.getId()));
            })
        .toList();
  }

  /** Filo uygunluk ekranı atamaları da görsün diye dönemde kullanılan kaynakları verir. */
  @Override
  @Transactional(readOnly = true)
  public Set<UUID> busyBetween(SubjectType type, LocalDate from, LocalDate to) {
    return busyBetween(type, from, to, null);
  }

  @Override
  @Transactional(readOnly = true)
  public Set<UUID> busyBetween(SubjectType type, LocalDate from, LocalDate to, UUID excludeLegId) {
    Set<UUID> busy = new HashSet<>();
    for (ShipmentLeg leg : legs.activeBetween(clock.startOf(from), clock.startOf(to.plusDays(1)))) {
      if (leg.getId().equals(excludeLegId)) {
        continue;
      }
      if (type == SubjectType.DRIVER) {
        add(busy, leg.getDriverId());
      } else {
        add(busy, leg.getVehicleId());
        add(busy, leg.getTrailerId());
      }
    }
    return busy;
  }

  private static void add(Set<UUID> set, UUID id) {
    if (id != null) {
      set.add(id);
    }
  }

  private BigDecimal weightTon(UUID shipmentId) {
    BigDecimal kg =
        cargo.findByShipmentIdOrderByCreatedAt(shipmentId).stream()
            .map(ShipmentCargo::getWeightKg)
            .filter(java.util.Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    return kg.divide(KG_PER_TON);
  }

  private Vehicle lockVehicle(UUID id) {
    return vehicles
        .findForUpdate(id)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı."));
  }

  /** Etabı yükler; seferi kullanıcının kapsamı dışındaysa 403. */
  private ShipmentLeg findLeg(UUID id) {
    ShipmentLeg leg =
        legs.findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "LEG_NOT_FOUND", "Etap bulunamadı."));
    shipments
        .findById(leg.getShipmentId())
        .ifPresent(shipment -> scope.requireVisible(shipment.getBranchId()));
    return leg;
  }

  private Shipment lockEditable(UUID shipmentId) {
    Shipment shipment =
        shipments
            .findForUpdate(shipmentId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "SHIPMENT_NOT_FOUND", "Sefer bulunamadı."));
    scope.requireVisible(shipment.getBranchId());
    if (!EDITABLE.contains(shipment.getStatus())) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "SHIPMENT_NOT_EDITABLE",
          "Yola çıkmış seferin etabı değiştirilemez.");
    }
    return shipment;
  }

  private static void ensureOrder(Instant start, Instant end) {
    if (end.isBefore(start)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "LEG_DATES_INVALID", "Bitiş başlangıçtan önce olamaz.");
    }
  }
}
