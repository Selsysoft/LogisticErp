package org.ece.blackrose.fleet.maintenance;

import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.BreakdownResponse;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.CreateServiceRequest;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.CreateTyreRequest;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.DateRequest;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.MountRequest;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.SaveBreakdownRequest;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.ServiceResponse;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.SuggestionResponse;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.TyreResponse;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.UnmountRequest;
import org.ece.blackrose.fleet.maintenance.MaintenanceDtos.VehicleMaintenanceResponse;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.BreakdownType;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.ServiceType;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Servis, lastik ve arıza/duruş (P7-B5). Okuma FLEET_VIEW, yazma FLEET_EDIT; iş yeri kapsamı
 * serviste.
 */
@RestController
@RequestMapping("/api/v1/fleet/maintenance")
public class MaintenanceController {

  private static final String VIEW = "hasAuthority('FLEET_VIEW')";
  private static final String EDIT = "hasAuthority('FLEET_EDIT')";

  private final ServiceRecordService services;
  private final TyreService tyres;
  private final BreakdownService breakdowns;
  private final VehicleMaintenanceService status;

  public MaintenanceController(
      ServiceRecordService services,
      TyreService tyres,
      BreakdownService breakdowns,
      VehicleMaintenanceService status) {
    this.services = services;
    this.tyres = tyres;
    this.breakdowns = breakdowns;
    this.status = status;
  }

  // --- servis

  /** Aramalı süzgeçli liste; {@code search} plaka, servis adı, açıklama ve parça adında. */
  @GetMapping("/services")
  @PreAuthorize(VIEW)
  PageResponse<ServiceResponse> services(
      @RequestParam(required = false) List<ServiceType> type,
      @RequestParam(required = false) List<UUID> vehicleId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) String search,
      Pageable pageable) {
    var query = new ServiceRecordService.ListQuery(type, vehicleId, branchId, from, to, search);
    return PageResponse.from(services.list(query, pageable), row -> row);
  }

  /** Yeni servis formu önerisi (önceki bakım, aradaki km, sonraki bakım km'si, garanti). */
  @GetMapping("/services/suggestion")
  @PreAuthorize(VIEW)
  SuggestionResponse suggestion(
      @RequestParam UUID vehicleId,
      @RequestParam BigDecimal odometerKm,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate date) {
    return services.suggest(vehicleId, odometerKm, date);
  }

  @GetMapping("/services/{id}")
  @PreAuthorize(VIEW)
  ServiceResponse service(@PathVariable UUID id) {
    return services.get(id);
  }

  @PostMapping("/services")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  ServiceResponse createService(@Valid @RequestBody CreateServiceRequest request) {
    return services.create(request);
  }

  /** İptal: bağlı masraf ters kayıtla kapanır. */
  @PostMapping("/services/{id}/reverse")
  @PreAuthorize(EDIT)
  ServiceResponse reverseService(
      @PathVariable UUID id, @Valid @RequestBody(required = false) DateRequest request) {
    return services.reverse(id, request == null ? null : request.date());
  }

  // --- lastik

  /** Aramalı süzgeçli liste; {@code vehicleId} o araca takılı olanlar. */
  @GetMapping("/tyres")
  @PreAuthorize(VIEW)
  PageResponse<TyreResponse> tyres(
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) Boolean mounted,
      @RequestParam(required = false) List<UUID> vehicleId,
      @RequestParam(required = false) String search,
      Pageable pageable) {
    var query = new TyreService.ListQuery(branchId, mounted, vehicleId, search);
    return PageResponse.from(tyres.list(query, pageable), row -> row);
  }

  @GetMapping("/tyres/{id}")
  @PreAuthorize(VIEW)
  TyreResponse tyre(@PathVariable UUID id) {
    return tyres.get(id);
  }

  @PostMapping("/tyres")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  TyreResponse createTyre(@Valid @RequestBody CreateTyreRequest request) {
    return tyres.create(request);
  }

  @PostMapping("/tyres/{id}/mount")
  @PreAuthorize(EDIT)
  TyreResponse mount(@PathVariable UUID id, @Valid @RequestBody MountRequest request) {
    return tyres.mount(id, request);
  }

  @PostMapping("/tyres/{id}/unmount")
  @PreAuthorize(EDIT)
  TyreResponse unmount(@PathVariable UUID id, @Valid @RequestBody UnmountRequest request) {
    return tyres.unmount(id, request);
  }

  // --- arıza/duruş

  /** Aramalı süzgeçli liste; {@code open=true} süren duruşlar, dönem olay gününe göre. */
  @GetMapping("/breakdowns")
  @PreAuthorize(VIEW)
  @SuppressWarnings("java:S107")
  PageResponse<BreakdownResponse> breakdowns(
      @RequestParam(required = false) List<BreakdownType> type,
      @RequestParam(required = false) List<UUID> vehicleId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) Boolean open,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) String search,
      Pageable pageable) {
    var query = new BreakdownService.ListQuery(type, vehicleId, branchId, open, from, to, search);
    return PageResponse.from(breakdowns.list(query, pageable), row -> row);
  }

  @GetMapping("/breakdowns/{id}")
  @PreAuthorize(VIEW)
  BreakdownResponse breakdown(@PathVariable UUID id) {
    return breakdowns.get(id);
  }

  @PostMapping("/breakdowns")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  BreakdownResponse createBreakdown(@Valid @RequestBody SaveBreakdownRequest request) {
    return breakdowns.create(request);
  }

  @PutMapping("/breakdowns/{id}")
  @PreAuthorize(EDIT)
  BreakdownResponse updateBreakdown(
      @PathVariable UUID id, @Valid @RequestBody SaveBreakdownRequest request) {
    return breakdowns.update(id, request);
  }

  // --- araç bakım durumu

  /** Araç detayındaki bakım, lastik kullanımı ve süren duruş özeti. */
  @GetMapping("/vehicles/{vehicleId}")
  @PreAuthorize(VIEW)
  VehicleMaintenanceResponse vehicle(@PathVariable UUID vehicleId) {
    return status.status(vehicleId);
  }

  /** Bakımı yaklaşan (1.000 km ya da 15 gün) ya da geciken araçlar. */
  @GetMapping("/due")
  @PreAuthorize(VIEW)
  List<VehicleMaintenanceResponse> due() {
    return status.due();
  }
}
