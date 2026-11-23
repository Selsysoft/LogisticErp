package org.ece.blackrose.fleet.incident;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.fleet.incident.FleetIncidentDtos.CreateIncidentRequest;
import org.ece.blackrose.fleet.incident.FleetIncidentDtos.DriverShareRequest;
import org.ece.blackrose.fleet.incident.FleetIncidentDtos.DriverSuggestionResponse;
import org.ece.blackrose.fleet.incident.FleetIncidentDtos.IncidentDateRequest;
import org.ece.blackrose.fleet.incident.FleetIncidentDtos.IncidentResponse;
import org.ece.blackrose.fleet.incident.IncidentTypes.IncidentType;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ceza ve hasar/kaza kaydı (P7-B4). Okuma FLEET_VIEW, yazma FLEET_EDIT; iş yeri kapsamı serviste.
 */
@RestController
@RequestMapping("/api/v1/fleet/incidents")
public class FleetIncidentController {

  private static final String VIEW = "hasAuthority('FLEET_VIEW')";
  private static final String EDIT = "hasAuthority('FLEET_EDIT')";

  private final FleetIncidentService service;

  public FleetIncidentController(FleetIncidentService service) {
    this.service = service;
  }

  /** Aramalı süzgeçli liste; {@code search} plaka, sürücü, yer, belge no ve açıklamada. */
  @GetMapping
  @PreAuthorize(VIEW)
  @SuppressWarnings("java:S107")
  PageResponse<IncidentResponse> list(
      @RequestParam(required = false) List<IncidentType> type,
      @RequestParam(required = false) List<UUID> vehicleId,
      @RequestParam(required = false) List<UUID> driverId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) Boolean paid,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) String search,
      Pageable pageable) {
    var query =
        new FleetIncidentService.ListQuery(
            type, vehicleId, driverId, branchId, paid, from, to, search);
    return PageResponse.from(service.list(query, pageable), row -> row);
  }

  /** O tarihteki araç–sürücü eşlemesinden sürücü önerisi. */
  @GetMapping("/suggest-driver")
  @PreAuthorize(VIEW)
  DriverSuggestionResponse suggestDriver(
      @RequestParam UUID vehicleId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    return service.suggestDriver(vehicleId, date);
  }

  @GetMapping("/{id}")
  @PreAuthorize(VIEW)
  IncidentResponse get(@PathVariable UUID id) {
    return service.get(id);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  IncidentResponse create(@Valid @RequestBody CreateIncidentRequest request) {
    return service.create(request);
  }

  @PostMapping("/{id}/paid")
  @PreAuthorize(EDIT)
  IncidentResponse markPaid(
      @PathVariable UUID id, @Valid @RequestBody(required = false) IncidentDateRequest request) {
    return service.markPaid(id, request == null ? null : request.date());
  }

  /** Sürücüye yaz (kısmi ya da tam); masraf payı olarak sürücü carisine borç. */
  @PostMapping("/{id}/driver-share")
  @PreAuthorize(EDIT)
  IncidentResponse assignToDriver(
      @PathVariable UUID id, @Valid @RequestBody DriverShareRequest request) {
    return service.assignToDriver(id, request);
  }

  /** Sürücü payını ters kayıtla kapatır. */
  @PostMapping("/{id}/driver-share/cancel")
  @PreAuthorize(EDIT)
  IncidentResponse cancelDriverShare(
      @PathVariable UUID id, @Valid @RequestBody(required = false) IncidentDateRequest request) {
    return service.cancelDriverShare(id, request == null ? null : request.date());
  }

  /** Olay iptali: bağlı masraf ve payları ters kayıtla kapanır. */
  @PostMapping("/{id}/reverse")
  @PreAuthorize(EDIT)
  IncidentResponse reverse(
      @PathVariable UUID id, @Valid @RequestBody(required = false) IncidentDateRequest request) {
    return service.reverse(id, request == null ? null : request.date());
  }
}
