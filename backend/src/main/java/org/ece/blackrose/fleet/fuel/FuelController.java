package org.ece.blackrose.fleet.fuel;

import jakarta.validation.Valid;
import java.util.UUID;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.fleet.fuel.FuelDtos.FuelStatementPreviewResponse;
import org.ece.blackrose.fleet.fuel.FuelDtos.FuelStatementResponse;
import org.ece.blackrose.fleet.fuel.FuelDtos.FuelStatementSummaryResponse;
import org.ece.blackrose.fleet.fuel.FuelDtos.FuelStationResponse;
import org.ece.blackrose.fleet.fuel.FuelDtos.SaveFuelStatementRequest;
import org.ece.blackrose.fleet.fuel.FuelDtos.SaveFuelStationRequest;
import org.ece.blackrose.fleet.web.FleetDtos.ReverseExpenseRequest;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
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

/** Yakıt istasyonu kartı ve yakıt ekstresi (P7-B1). */
@RestController
@RequestMapping("/api/v1/fleet")
public class FuelController {

  private static final String VIEW = "hasAuthority('FLEET_VIEW')";
  private static final String EDIT = "hasAuthority('FLEET_EDIT')";

  private final FuelStationService stations;
  private final FuelStatementService statements;
  private final BranchScopeService scope;

  public FuelController(
      FuelStationService stations, FuelStatementService statements, BranchScopeService scope) {
    this.stations = stations;
    this.statements = statements;
    this.scope = scope;
  }

  /** Aramalı istasyon listesi (ad, marka, il, ilçe); pasifler yalnız {@code includeInactive}. */
  @GetMapping("/fuel-stations")
  @PreAuthorize(VIEW)
  PageResponse<FuelStationResponse> listStations(
      @RequestParam(required = false) String search,
      @RequestParam(defaultValue = "false") boolean includeInactive,
      @PageableDefault(size = 50, sort = "name", direction = Sort.Direction.ASC)
          Pageable pageable) {
    return PageResponse.from(stations.list(search, includeInactive, pageable), s -> s);
  }

  @PostMapping("/fuel-stations")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  FuelStationResponse createStation(@Valid @RequestBody SaveFuelStationRequest request) {
    return stations.create(request);
  }

  @PutMapping("/fuel-stations/{id}")
  @PreAuthorize(EDIT)
  FuelStationResponse updateStation(
      @PathVariable UUID id, @Valid @RequestBody SaveFuelStationRequest request) {
    return stations.update(id, request);
  }

  /** Etkin ekstreler (yeniden eskiye); {@code stationId} ile istasyona göre süzülür. */
  @GetMapping("/fuel-statements")
  @PreAuthorize(VIEW)
  PageResponse<FuelStatementSummaryResponse> listStatements(
      @RequestParam(required = false) UUID stationId,
      @PageableDefault(size = 50, sort = "periodTo", direction = Sort.Direction.DESC)
          Pageable pageable) {
    return PageResponse.from(statements.list(stationId, pageable), s -> s);
  }

  /** Ekstre iptali: satır giderleri ve istasyon carisindeki toplam ters kayıtla kapanır. */
  @PostMapping("/fuel-statements/{id}/reverse")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(EDIT)
  void reverseStatement(@PathVariable UUID id, @Valid @RequestBody ReverseExpenseRequest request) {
    statements.reverse(id, request.date());
  }

  /** Ekstreyi yazmadan denetler: satır hataları, mükerrerler ve uyarılar. */
  @PostMapping("/fuel-statements/preview")
  @PreAuthorize(EDIT)
  FuelStatementPreviewResponse previewStatement(
      @Valid @RequestBody SaveFuelStatementRequest request) {
    return statements.preview(request);
  }

  @PostMapping("/fuel-statements")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  FuelStatementResponse createStatement(@Valid @RequestBody SaveFuelStatementRequest request) {
    scope.requireNew(request.branchId());
    return statements.create(request);
  }
}
