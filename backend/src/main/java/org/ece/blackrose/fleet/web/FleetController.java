package org.ece.blackrose.fleet.web;

import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.alert.AlertDtos.AlertBadge;
import org.ece.blackrose.alert.AlertService;
import org.ece.blackrose.alert.AlertTypes.AlertSubjectType;
import org.ece.blackrose.alert.IssueOrder;
import org.ece.blackrose.common.changelog.EntityChangeLogDtos.EntityChangeLogResponse;
import org.ece.blackrose.common.completeness.CompletenessTypes.MissingItem;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.FundAccountRepository;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.FleetSettings;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;
import org.ece.blackrose.fleet.domain.FleetTypes.OperationStatus;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleKind;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleStatus;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.score.PerformanceScoreService;
import org.ece.blackrose.fleet.score.ScoreTypes.ScoreSubject;
import org.ece.blackrose.fleet.service.AssignmentService;
import org.ece.blackrose.fleet.service.DriverAdvanceRequestService.DirectAdvance;
import org.ece.blackrose.fleet.service.DriverAdvanceService;
import org.ece.blackrose.fleet.service.DriverLedgerService;
import org.ece.blackrose.fleet.service.DriverOverviewService;
import org.ece.blackrose.fleet.service.DriverOverviewService.DriverStats;
import org.ece.blackrose.fleet.service.FleetInsightService;
import org.ece.blackrose.fleet.service.FleetRegistryService;
import org.ece.blackrose.fleet.service.FuelAllocationService;
import org.ece.blackrose.fleet.service.OdometerService;
import org.ece.blackrose.fleet.service.PersonnelDocumentTypeService;
import org.ece.blackrose.fleet.service.VehicleExpenseService;
import org.ece.blackrose.fleet.service.VehicleLedgerService;
import org.ece.blackrose.fleet.service.VehicleOperationStatusService;
import org.ece.blackrose.fleet.service.VehicleOperationStatusService.OperationPage;
import org.ece.blackrose.fleet.service.VehiclePairingQuery;
import org.ece.blackrose.fleet.web.FleetDtos.AssignDriverRequest;
import org.ece.blackrose.fleet.web.FleetDtos.AssignTrailerRequest;
import org.ece.blackrose.fleet.web.FleetDtos.AvailabilityResponse;
import org.ece.blackrose.fleet.web.FleetDtos.BlockResponse;
import org.ece.blackrose.fleet.web.FleetDtos.CloseAssignmentRequest;
import org.ece.blackrose.fleet.web.FleetDtos.CreateDriverRequest;
import org.ece.blackrose.fleet.web.FleetDtos.CreatePersonnelDocumentTypeRequest;
import org.ece.blackrose.fleet.web.FleetDtos.CurrentAssignmentResponse;
import org.ece.blackrose.fleet.web.FleetDtos.DocumentResponse;
import org.ece.blackrose.fleet.web.FleetDtos.DriverAdvanceRequest;
import org.ece.blackrose.fleet.web.FleetDtos.DriverAdvanceResponse;
import org.ece.blackrose.fleet.web.FleetDtos.DriverAssignmentResponse;
import org.ece.blackrose.fleet.web.FleetDtos.DriverDocumentResponse;
import org.ece.blackrose.fleet.web.FleetDtos.DriverPersonalDataResponse;
import org.ece.blackrose.fleet.web.FleetDtos.DriverResponse;
import org.ece.blackrose.fleet.web.FleetDtos.FleetOptionsResponse;
import org.ece.blackrose.fleet.web.FleetDtos.FleetSettingsResponse;
import org.ece.blackrose.fleet.web.FleetDtos.FuelConsumptionResponse;
import org.ece.blackrose.fleet.web.FleetDtos.FundOption;
import org.ece.blackrose.fleet.web.FleetDtos.LegOdometerRequest;
import org.ece.blackrose.fleet.web.FleetDtos.LegOdometerResponse;
import org.ece.blackrose.fleet.web.FleetDtos.OdometerReadingRequest;
import org.ece.blackrose.fleet.web.FleetDtos.OdometerReadingResponse;
import org.ece.blackrose.fleet.web.FleetDtos.Option;
import org.ece.blackrose.fleet.web.FleetDtos.PersonnelDocumentTypeResponse;
import org.ece.blackrose.fleet.web.FleetDtos.ReminderResponse;
import org.ece.blackrose.fleet.web.FleetDtos.ReverseExpenseRequest;
import org.ece.blackrose.fleet.web.FleetDtos.SaveBlockRequest;
import org.ece.blackrose.fleet.web.FleetDtos.SaveDocumentRequest;
import org.ece.blackrose.fleet.web.FleetDtos.SaveDriverDocumentRequest;
import org.ece.blackrose.fleet.web.FleetDtos.SaveFleetSettingsRequest;
import org.ece.blackrose.fleet.web.FleetDtos.SaveVehicleExpenseRequest;
import org.ece.blackrose.fleet.web.FleetDtos.SaveVehicleRequest;
import org.ece.blackrose.fleet.web.FleetDtos.SetVehicleOperationRequest;
import org.ece.blackrose.fleet.web.FleetDtos.TrackingProviderResponse;
import org.ece.blackrose.fleet.web.FleetDtos.TrailerAssignmentResponse;
import org.ece.blackrose.fleet.web.FleetDtos.UpdateDriverRequest;
import org.ece.blackrose.fleet.web.FleetDtos.UpdatePersonnelDocumentTypeRequest;
import org.ece.blackrose.fleet.web.FleetDtos.VehicleCostRow;
import org.ece.blackrose.fleet.web.FleetDtos.VehicleExpenseResponse;
import org.ece.blackrose.fleet.web.FleetDtos.VehicleListResponse;
import org.ece.blackrose.fleet.web.FleetDtos.VehicleOperationResponse;
import org.ece.blackrose.fleet.web.FleetDtos.VehiclePairing;
import org.ece.blackrose.fleet.web.FleetDtos.VehicleResponse;
import org.ece.blackrose.fleet.web.LedgerDtos.DriverLedgerResponse;
import org.ece.blackrose.fleet.web.LedgerDtos.VehicleDriverBreakdownResponse;
import org.ece.blackrose.fleet.web.LedgerDtos.VehicleLedgerResponse;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/fleet")
public class FleetController {

  private static final String VIEW = "hasAuthority('FLEET_VIEW')";

  /** P5-B1: araç maliyet raporu tamamen mali içeriklidir; mali görme izni ister. */
  private static final String VIEW_FINANCIAL =
      "hasAuthority('FLEET_VIEW') and hasAuthority('FINANCIAL_VIEW')";

  private static final String EDIT = "hasAuthority('FLEET_EDIT')";
  private static final String DISPATCH = "hasAuthority('SHIPMENT_DISPATCH')";

  private final FleetRegistryService registry;
  private final VehicleExpenseService expenses;
  private final FleetInsightService insights;
  private final AccountRepository accounts;
  private final FundAccountRepository funds;
  private final TenantClock clock;
  private final FleetMapper mapper;
  private final DriverAdvanceService advances;
  private final BranchScopeService scope;
  private final AssignmentService assignments;
  private final OdometerService odometer;
  private final PersonnelDocumentTypeService personnelDocuments;
  private final DriverOverviewService overview;
  private final VehicleOperationStatusService operations;
  private final FuelAllocationService fuelAllocation;
  private final VehicleLedgerService vehicleLedger;
  private final DriverLedgerService driverLedger;
  private final VehiclePairingQuery pairingQuery;
  private final PerformanceScoreService scores;
  private final AlertService alerts;

  private static final Set<AlertSubjectType> VEHICLE_SUBJECTS =
      EnumSet.of(AlertSubjectType.VEHICLE, AlertSubjectType.TRAILER);
  private static final Set<AlertSubjectType> DRIVER_SUBJECTS = EnumSet.of(AlertSubjectType.DRIVER);

  @SuppressWarnings("java:S107")
  public FleetController(
      FleetRegistryService registry,
      VehicleExpenseService expenses,
      FleetInsightService insights,
      AccountRepository accounts,
      FundAccountRepository funds,
      TenantClock clock,
      FleetMapper mapper,
      DriverAdvanceService advances,
      BranchScopeService scope,
      AssignmentService assignments,
      OdometerService odometer,
      PersonnelDocumentTypeService personnelDocuments,
      DriverOverviewService overview,
      VehicleOperationStatusService operations,
      FuelAllocationService fuelAllocation,
      VehicleLedgerService vehicleLedger,
      DriverLedgerService driverLedger,
      VehiclePairingQuery pairingQuery,
      PerformanceScoreService scores,
      AlertService alerts) {
    this.alerts = alerts;
    this.scores = scores;
    this.pairingQuery = pairingQuery;
    this.vehicleLedger = vehicleLedger;
    this.driverLedger = driverLedger;
    this.fuelAllocation = fuelAllocation;
    this.operations = operations;
    this.overview = overview;
    this.personnelDocuments = personnelDocuments;
    this.scope = scope;
    this.assignments = assignments;
    this.odometer = odometer;
    this.advances = advances;
    this.registry = registry;
    this.expenses = expenses;
    this.insights = insights;
    this.accounts = accounts;
    this.funds = funds;
    this.clock = clock;
    this.mapper = mapper;
  }

  // Araç

  @GetMapping("/vehicles")
  @PreAuthorize(VIEW)
  PageResponse<VehicleListResponse> listVehicles(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) VehicleKind kind,
      @RequestParam(required = false) VehicleStatus status,
      @RequestParam(required = false) Set<OperationStatus> operationStatus,
      Pageable pageable) {
    Map<UUID, AlertBadge> badges = alerts.badges(VEHICLE_SUBJECTS);
    OperationPage result;
    Page<Vehicle> page;
    if (IssueOrder.requested(pageable)) {
      // Paket 15 K4: süzülmüş tüm araçlar uyarıya göre sıralanır, sayfa sonra dilimlenir.
      result = operations.list(search, kind, status, operationStatus, IssueOrder.all("plate"));
      page =
          IssueOrder.page(
              result.page().getContent(), Vehicle::getId, Vehicle::getPlate, badges, pageable);
    } else {
      result = operations.list(search, kind, status, operationStatus, pageable);
      page = result.page();
    }
    Map<UUID, List<MissingItem>> missing = insights.vehicleMissing(page.getContent());
    Map<UUID, VehiclePairing> pairings = pairingQuery.of(page.getContent());
    return PageResponse.from(
        page,
        vehicle ->
            mapper.toListResponse(
                vehicle,
                missing.getOrDefault(vehicle.getId(), List.of()),
                result.operations().get(vehicle.getId()),
                pairings.get(vehicle.getId()),
                badges.get(vehicle.getId())));
  }

  /** Araç kartının alan düzeyi değişiklik günlüğü (P9-B1); kişisel alanda değer yok. */
  @GetMapping("/vehicles/{id}/change-log")
  @PreAuthorize(VIEW)
  List<EntityChangeLogResponse> vehicleChangeLog(@PathVariable UUID id) {
    return registry.vehicleChangeLog(id);
  }

  @GetMapping("/vehicles/{id}")
  @PreAuthorize(VIEW)
  VehicleResponse getVehicle(@PathVariable UUID id) {
    Vehicle vehicle = registry.getVehicle(id);
    return mapper.toResponse(vehicle, operations.of(vehicle));
  }

  /** Elle "Boş dönüşte" / "Garajda" (P6-B10); yolda/bakımda araçta 422. */
  @PutMapping("/vehicles/{id}/operation-status")
  @PreAuthorize(EDIT)
  VehicleOperationResponse setOperationStatus(
      @PathVariable UUID id, @Valid @RequestBody SetVehicleOperationRequest request) {
    return operations.set(id, request);
  }

  /** Elle yazımı kaldırır; durum türetilmiş değere döner. */
  @DeleteMapping("/vehicles/{id}/operation-status")
  @PreAuthorize(EDIT)
  VehicleOperationResponse clearOperationStatus(@PathVariable UUID id) {
    return operations.clear(id);
  }

  @PostMapping("/vehicles")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  VehicleResponse createVehicle(@Valid @RequestBody SaveVehicleRequest request) {
    if (request.branchId() != null) {
      scope.requireNew(request.branchId());
    }
    return mapper.toResponse(registry.createVehicle(request));
  }

  @PutMapping("/vehicles/{id}")
  @PreAuthorize(EDIT)
  VehicleResponse updateVehicle(
      @PathVariable UUID id, @Valid @RequestBody SaveVehicleRequest request) {
    return mapper.toResponse(registry.updateVehicle(id, request));
  }

  // Sürücü

  /**
   * Sürücü listesi; her satırda bugünkü durum, güncel araç, bekleyen avans/masraf sayıları ve
   * {@code month} (YYYY-AA, boşsa bu ay) için sürüş günü (P4b-B2a).
   */
  @GetMapping("/drivers")
  @PreAuthorize(VIEW)
  PageResponse<DriverResponse> listDrivers(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
      Pageable pageable) {
    Map<UUID, AlertBadge> badges = alerts.badges(DRIVER_SUBJECTS);
    Page<Driver> page;
    if (IssueOrder.requested(pageable)) {
      // Paket 15 K4: süzülmüş tüm sürücüler uyarıya göre sıralanır, sayfa sonra dilimlenir.
      page =
          IssueOrder.page(
              registry.listDrivers(search, IssueOrder.all("fullName")).getContent(),
              Driver::getId,
              Driver::getFullName,
              badges,
              pageable);
    } else {
      page = registry.listDrivers(search, pageable);
    }
    Map<UUID, List<String>> missing = personnelDocuments.missingFor(page.getContent());
    Map<UUID, DriverStats> stats = overview.stats(page.getContent(), month);
    List<UUID> driverIds = page.getContent().stream().map(Driver::getId).toList();
    Map<UUID, BigDecimal> fuel = fuelAllocation.driverAverages(driverIds);
    Map<UUID, BigDecimal> score = scores.storedScores(ScoreSubject.DRIVER, driverIds);
    return PageResponse.from(
        page,
        driver ->
            mapper.toResponse(
                driver,
                missing.getOrDefault(driver.getId(), List.of()),
                stats.getOrDefault(driver.getId(), DriverOverviewService.empty()),
                fuel.get(driver.getId()),
                score.get(driver.getId()),
                badges.get(driver.getId())));
  }

  /** Sürücü kartının alan düzeyi değişiklik günlüğü (P9-B1); T.C. no/telefon/adres değeri yok. */
  @GetMapping("/drivers/{id}/change-log")
  @PreAuthorize(VIEW)
  List<EntityChangeLogResponse> driverChangeLog(@PathVariable UUID id) {
    return registry.driverChangeLog(id);
  }

  @GetMapping("/drivers/{id}")
  @PreAuthorize(VIEW)
  DriverResponse getDriver(@PathVariable UUID id) {
    return toResponse(registry.getDriver(id));
  }

  /** İş yeri zorunlu (2.11); LIMITED kullanıcı yalnız kendi iş yerine ekler. */
  @PostMapping("/drivers")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  DriverResponse createDriver(@Valid @RequestBody CreateDriverRequest request) {
    scope.requireNew(request.branchId());
    return toResponse(registry.createDriver(request));
  }

  @PutMapping("/drivers/{id}")
  @PreAuthorize(EDIT)
  DriverResponse updateDriver(
      @PathVariable UUID id, @Valid @RequestBody UpdateDriverRequest request) {
    return toResponse(registry.updateDriver(id, request));
  }

  /** Düz T.C. kimlik no ve adres (2.10): yalnız düzenleme izniyle, denetim olayıyla. */
  @GetMapping("/drivers/{id}/personal-data")
  @PreAuthorize(EDIT)
  DriverPersonalDataResponse driverPersonalData(@PathVariable UUID id) {
    return registry.personalData(id);
  }

  // Personel belge tipi ve sürücü belgesi (DA-2 2.9)

  @GetMapping("/personnel-document-types")
  @PreAuthorize(VIEW)
  List<PersonnelDocumentTypeResponse> personnelDocumentTypes(
      @RequestParam(defaultValue = "false") boolean activeOnly) {
    return personnelDocuments.list(activeOnly).stream().map(mapper::toResponse).toList();
  }

  @PostMapping("/personnel-document-types")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  PersonnelDocumentTypeResponse createPersonnelDocumentType(
      @Valid @RequestBody CreatePersonnelDocumentTypeRequest request) {
    return mapper.toResponse(personnelDocuments.create(request));
  }

  @PutMapping("/personnel-document-types/{id}")
  @PreAuthorize(EDIT)
  PersonnelDocumentTypeResponse updatePersonnelDocumentType(
      @PathVariable UUID id, @Valid @RequestBody UpdatePersonnelDocumentTypeRequest request) {
    return mapper.toResponse(personnelDocuments.update(id, request));
  }

  @DeleteMapping("/personnel-document-types/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(EDIT)
  void deletePersonnelDocumentType(@PathVariable UUID id) {
    personnelDocuments.delete(id);
  }

  @GetMapping("/drivers/{id}/personnel-documents")
  @PreAuthorize(VIEW)
  List<DriverDocumentResponse> driverDocuments(@PathVariable UUID id) {
    return personnelDocuments.driverDocuments(id);
  }

  @PostMapping("/drivers/{id}/personnel-documents")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  DriverDocumentResponse addDriverDocument(
      @PathVariable UUID id, @Valid @RequestBody SaveDriverDocumentRequest request) {
    return personnelDocuments.addDocument(id, request);
  }

  @PutMapping("/personnel-documents/{id}")
  @PreAuthorize(EDIT)
  DriverDocumentResponse updateDriverDocument(
      @PathVariable UUID id, @Valid @RequestBody SaveDriverDocumentRequest request) {
    return personnelDocuments.updateDocument(id, request);
  }

  @DeleteMapping("/personnel-documents/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(EDIT)
  void deleteDriverDocument(@PathVariable UUID id) {
    personnelDocuments.deleteDocument(id);
  }

  // Takip sağlayıcısı (2.3): yalnız seçim listesi; yönetim DA-5

  @GetMapping("/tracking-providers")
  @PreAuthorize(VIEW)
  List<TrackingProviderResponse> trackingProviders() {
    return registry.trackingProviders().stream().map(mapper::toResponse).toList();
  }

  /**
   * Ofisten doğrudan avans (eski uç, P4b-B2a): ofis kanallı talep açılır ve aynı işlemde ödenir;
   * eşik kuralı ve ödeme izni geçerlidir.
   */
  @PostMapping("/drivers/{id}/advances")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasAuthority('FINANCE_PAYMENT_CREATE')")
  DriverAdvanceResponse giveAdvance(
      @PathVariable UUID id,
      @Valid @RequestBody DriverAdvanceRequest request,
      @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey) {
    scope.requireNew(request.branchId());
    DirectAdvance given = advances.giveAdvance(id, request, idempotencyKey);
    return new DriverAdvanceResponse(given.settlementId(), given.requestId());
  }

  // Eşleme (DA-2 2.1): araç–sürücü ve çekici–dorse, geçerlilik tarihli

  @GetMapping("/vehicles/{id}/drivers")
  @PreAuthorize(VIEW)
  List<DriverAssignmentResponse> vehicleDrivers(@PathVariable UUID id) {
    return assignments.vehicleDrivers(id);
  }

  @PostMapping("/vehicles/{id}/drivers")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  DriverAssignmentResponse assignDriver(
      @PathVariable UUID id, @Valid @RequestBody AssignDriverRequest request) {
    return assignments.assignDriver(id, request);
  }

  @PostMapping("/vehicles/{id}/drivers/close")
  @PreAuthorize(EDIT)
  DriverAssignmentResponse closeDriver(
      @PathVariable UUID id, @Valid @RequestBody CloseAssignmentRequest request) {
    return assignments.closeDriver(id, request.validTo());
  }

  /** Yanlış girilen güncel eşlemeyi iptal eder (önceki kayıt yeniden açılmaz). */
  @DeleteMapping("/vehicles/{id}/drivers/current")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(EDIT)
  void cancelDriver(@PathVariable UUID id) {
    assignments.cancelDriver(id);
  }

  @GetMapping("/drivers/{id}/vehicles")
  @PreAuthorize(VIEW)
  List<DriverAssignmentResponse> driverVehicles(@PathVariable UUID id) {
    return assignments.driverVehicles(id);
  }

  @GetMapping("/vehicles/{id}/trailers")
  @PreAuthorize(VIEW)
  List<TrailerAssignmentResponse> vehicleTrailers(@PathVariable UUID id) {
    return assignments.vehicleTrailers(id);
  }

  @PostMapping("/vehicles/{id}/trailers")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  TrailerAssignmentResponse assignTrailer(
      @PathVariable UUID id, @Valid @RequestBody AssignTrailerRequest request) {
    return assignments.assignTrailer(id, request);
  }

  @PostMapping("/vehicles/{id}/trailers/close")
  @PreAuthorize(EDIT)
  TrailerAssignmentResponse closeTrailer(
      @PathVariable UUID id, @Valid @RequestBody CloseAssignmentRequest request) {
    return assignments.closeTrailer(id, request.validTo());
  }

  @DeleteMapping("/vehicles/{id}/trailers/current")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(EDIT)
  void cancelTrailer(@PathVariable UUID id) {
    assignments.cancelTrailer(id);
  }

  /** Verilen gün (varsayılan bugün) geçerli sürücü ve dorse; etap formunda varsayılan için. */
  @GetMapping("/vehicles/{id}/current-assignment")
  @PreAuthorize(VIEW)
  CurrentAssignmentResponse currentAssignment(
      @PathVariable UUID id,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate date) {
    return assignments.current(id, date != null ? date : clock.today());
  }

  // Km (DA-2 2.2)

  @GetMapping("/vehicles/{id}/odometer-readings")
  @PreAuthorize(VIEW)
  PageResponse<OdometerReadingResponse> odometerReadings(@PathVariable UUID id, Pageable pageable) {
    return PageResponse.from(odometer.list(id, pageable), mapper::toResponse);
  }

  @PostMapping("/vehicles/{id}/odometer-readings")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  OdometerReadingResponse addOdometerReading(
      @PathVariable UUID id, @Valid @RequestBody OdometerReadingRequest request) {
    return mapper.toResponse(odometer.add(id, request));
  }

  /** Hatalı elle/içe aktarma km kaydını iptal eder; güncel km yeniden hesaplanır. */
  @DeleteMapping("/vehicles/{id}/odometer-readings/{readingId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(EDIT)
  void cancelOdometerReading(@PathVariable UUID id, @PathVariable UUID readingId) {
    odometer.cancel(id, readingId);
  }

  /** Etap başı/sonu sayacı; etap sevkiyata ait olduğundan sevk izniyle. */
  @PutMapping("/legs/{legId}/odometer")
  @PreAuthorize(DISPATCH)
  LegOdometerResponse legOdometer(
      @PathVariable UUID legId, @Valid @RequestBody LegOdometerRequest request) {
    return odometer.recordLeg(legId, request);
  }

  // Belge ve takvim (subject: VEHICLE veya DRIVER)

  @GetMapping("/{subject}/{id}/documents")
  @PreAuthorize(VIEW)
  List<DocumentResponse> listDocuments(@PathVariable SubjectType subject, @PathVariable UUID id) {
    return registry.listDocuments(subject, id).stream().map(mapper::toResponse).toList();
  }

  @PostMapping("/{subject}/{id}/documents")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  DocumentResponse addDocument(
      @PathVariable SubjectType subject,
      @PathVariable UUID id,
      @Valid @RequestBody SaveDocumentRequest request) {
    return mapper.toResponse(registry.addDocument(subject, id, request));
  }

  @DeleteMapping("/documents/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(EDIT)
  void deleteDocument(@PathVariable UUID id) {
    registry.deleteDocument(id);
  }

  @GetMapping("/{subject}/{id}/blocks")
  @PreAuthorize(VIEW)
  List<BlockResponse> listBlocks(@PathVariable SubjectType subject, @PathVariable UUID id) {
    return registry.listBlocks(subject, id).stream().map(mapper::toResponse).toList();
  }

  @PostMapping("/{subject}/{id}/blocks")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  BlockResponse addBlock(
      @PathVariable SubjectType subject,
      @PathVariable UUID id,
      @Valid @RequestBody SaveBlockRequest request) {
    return mapper.toResponse(registry.addBlock(subject, id, request));
  }

  @DeleteMapping("/blocks/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(EDIT)
  void deleteBlock(@PathVariable UUID id) {
    registry.deleteBlock(id);
  }

  // Gider

  @GetMapping("/expenses")
  @PreAuthorize(VIEW)
  PageResponse<VehicleExpenseResponse> listExpenses(
      @RequestParam(required = false) List<UUID> vehicleId,
      @RequestParam(required = false) List<ExpenseKind> kind,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) String search,
      Pageable pageable) {
    var query = new VehicleExpenseService.ListQuery(vehicleId, kind, branchId, from, to, search);
    return PageResponse.from(
        expenses.list(query, pageable), expense -> masked(mapper.toResponse(expense)));
  }

  @PostMapping("/vehicles/{id}/expenses")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  VehicleExpenseResponse createExpense(
      @PathVariable UUID id, @Valid @RequestBody SaveVehicleExpenseRequest request) {
    scope.requireNew(request.branchId());
    return mapper.toResponse(expenses.create(id, request));
  }

  @PostMapping("/expenses/{id}/reverse")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(EDIT)
  void reverseExpense(@PathVariable UUID id, @Valid @RequestBody ReverseExpenseRequest request) {
    expenses.reverse(id, request.date());
  }

  @GetMapping("/options")
  @PreAuthorize(VIEW)
  FleetOptionsResponse options() {
    return new FleetOptionsResponse(
        accounts.findAll().stream()
            .filter(Account::isActive)
            .filter(
                account ->
                    account.getType() == AccountType.SUPPLIER
                        || account.getType() == AccountType.CARRIER)
            .map(account -> new Option(account.getId(), account.getName()))
            .toList(),
        // Pasif hesaplar seçim listelerinde yok (12.2 §3.1.4).
        funds.searchFiltered(scope.filter(null, null), null, null, true, null).stream()
            .map(
                fund ->
                    new FundOption(
                        fund.getId(),
                        fund.getName(),
                        fund.getKind(),
                        fund.getCurrency(),
                        fund.getCompanyId()))
            .toList());
  }

  // Hatırlatma, uygunluk ve rapor

  @GetMapping("/reminders")
  @PreAuthorize(VIEW)
  List<ReminderResponse> reminders(@RequestParam(required = false) Integer days) {
    return insights.reminders(clock.today(), days, scope.allowedOrNull());
  }

  @GetMapping("/availability")
  @PreAuthorize(VIEW)
  List<AvailabilityResponse> availability(
      @RequestParam SubjectType type,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) BigDecimal minTon,
      @RequestParam(required = false) List<String> countries) {
    // DA-19: ekran seçicileri onaylı izni ve (ülke verilirse) yurt dışı belge kuralını da görür.
    Set<String> foreign =
        countries == null
            ? Set.of()
            : countries.stream()
                .filter(c -> c != null && c.matches("^[A-Za-z]{2}$"))
                .map(c -> c.toUpperCase(java.util.Locale.ROOT))
                .filter(c -> !"TR".equals(c))
                .collect(java.util.stream.Collectors.toSet());
    return insights.availability(
        type, from, to, minTon, new FleetInsightService.AvailabilityContext(foreign, null));
  }

  @GetMapping("/vehicles/{id}/fuel-consumption")
  @PreAuthorize(VIEW)
  FuelConsumptionResponse fuelConsumption(@PathVariable UUID id) {
    return insights.fuelConsumption(id);
  }

  /**
   * Araç dökümü (P7-B3): sefer, yakıt, bakım, masraf, masraf payı tek kronolojik listede; {@code
   * type} tek tür ya da {@code EXPENSE} (yalnız giderler). Dorse için de çalışır. Tarih boşsa son
   * 12 ay. Tutarlar mali görme izni yoksa null.
   */
  @GetMapping("/vehicles/{id}/ledger")
  @PreAuthorize(VIEW)
  VehicleLedgerResponse vehicleLedger(
      @PathVariable UUID id,
      @RequestParam(required = false) String type,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      Pageable pageable) {
    return vehicleLedger.ledger(id, type, from, to, pageable);
  }

  /** Aracın sürücü başına sefer, km, yakıt ve masraf kırılımı (P7-B3). */
  @GetMapping("/vehicles/{id}/driver-breakdown")
  @PreAuthorize(VIEW)
  List<VehicleDriverBreakdownResponse> vehicleDriverBreakdown(
      @PathVariable UUID id,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    return vehicleLedger.driverBreakdown(id, from, to);
  }

  /** Sürücü dökümü (P7-B3): sefer, masraf, avans, harcırah, prim tek listede. */
  @GetMapping("/drivers/{id}/ledger")
  @PreAuthorize(VIEW)
  DriverLedgerResponse driverLedger(
      @PathVariable UUID id,
      @RequestParam(required = false) String type,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      Pageable pageable) {
    return driverLedger.ledger(id, type, from, to, pageable);
  }

  @GetMapping("/reports/vehicle-costs")
  @PreAuthorize(VIEW_FINANCIAL)
  List<VehicleCostRow> vehicleCosts(
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    return insights.vehicleCosts(from, to);
  }

  // Ayarlar

  @GetMapping("/settings")
  @PreAuthorize(VIEW)
  FleetSettingsResponse getSettings() {
    return toResponse(registry.settings());
  }

  @PutMapping("/settings")
  @PreAuthorize(EDIT)
  FleetSettingsResponse saveSettings(@Valid @RequestBody SaveFleetSettingsRequest request) {
    return toResponse(registry.updateSettings(request));
  }

  private DriverResponse toResponse(Driver driver) {
    return mapper.toDetailResponse(
        driver,
        personnelDocuments.missingFor(List.of(driver)).getOrDefault(driver.getId(), List.of()),
        overview.stats(List.of(driver), null).get(driver.getId()),
        fuelAllocation.driverAverages(List.of(driver.getId())).get(driver.getId()),
        scores.storedScores(ScoreSubject.DRIVER, List.of(driver.getId())).get(driver.getId()),
        alerts.badges(DRIVER_SUBJECTS).get(driver.getId()));
  }

  private static FleetSettingsResponse toResponse(FleetSettings settings) {
    return new FleetSettingsResponse(
        settings.isBlockOnExpired(),
        settings.getDocumentPolicy(),
        List.copyOf(settings.getRequiredVehicleDocuments()),
        List.copyOf(settings.getRequiredDriverDocuments()),
        settings.isPersonnelDocumentsRequired(),
        settings.getReminderDays(),
        settings.isReminderEmail(),
        settings.getFuelAnomalyPct(),
        List.copyOf(settings.getRequiredTrailerDocuments()),
        settings.getCriticalDays(),
        settings.isFuelAllocationToTrips(),
        settings.getFixedCostAllocation(),
        settings.getRestGapDays());
  }

  /** P5-B1: {@code FINANCIAL_VIEW} yoksa masraf tutarları (tutar, TL, net) boş. */
  static VehicleExpenseResponse masked(VehicleExpenseResponse e) {
    if (FinancialMask.visible()) {
      return e;
    }
    return new VehicleExpenseResponse(
        e.id(),
        e.vehicleId(),
        e.kind(),
        e.expenseDate(),
        e.odometerKm(),
        e.description(),
        null,
        null,
        e.branchId(),
        e.companyId(),
        e.supplierAccountId(),
        e.fundAccountId(),
        e.settlementId(),
        e.liters(),
        e.station(),
        e.tirePosition(),
        e.nextDueDate(),
        e.nextDueKm(),
        e.rebill(),
        e.rebillAccountId(),
        e.paidBy(),
        e.driverId(),
        e.receiptNo(),
        e.vatRate(),
        null,
        e.tripCostId(),
        e.partialFill(),
        e.fuelStationId(),
        e.fuelStatementId(),
        e.warnings(),
        e.country(),
        e.fleetAssetId(),
        e.fleetAssetAssignmentId());
  }
}
