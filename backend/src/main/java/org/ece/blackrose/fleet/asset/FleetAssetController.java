package org.ece.blackrose.fleet.asset;

import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.fleet.asset.AssetDtos.AssetResponse;
import org.ece.blackrose.fleet.asset.AssetDtos.AssignAssetRequest;
import org.ece.blackrose.fleet.asset.AssetDtos.AssignmentResponse;
import org.ece.blackrose.fleet.asset.AssetDtos.CloseAssignmentRequest;
import org.ece.blackrose.fleet.asset.AssetDtos.ReverseDeductionRequest;
import org.ece.blackrose.fleet.asset.AssetDtos.SaveAssetRequest;
import org.ece.blackrose.fleet.asset.AssetTypes.AssetStatus;
import org.ece.blackrose.fleet.asset.AssetTypes.AssignmentStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
 * Demirbaş ve zimmet (P7-B7). Okuma FLEET_VIEW, yazma FLEET_EDIT; iş yeri kapsamı serviste. Kapanış
 * belgesi genel dosya ucundan ({@code ownerType=ASSET_ASSIGNMENT}) yüklenir.
 */
@RestController
@RequestMapping("/api/v1/fleet")
public class FleetAssetController {

  private static final String VIEW = "hasAuthority('FLEET_VIEW')";
  private static final String EDIT = "hasAuthority('FLEET_EDIT')";

  private final FleetAssetService service;

  public FleetAssetController(FleetAssetService service) {
    this.service = service;
  }

  // --- demirbaş

  /** Aramalı süzgeçli liste; {@code search} ad, kategori, kod ve seri noda. */
  @GetMapping("/assets")
  @PreAuthorize(VIEW)
  PageResponse<AssetResponse> list(
      @RequestParam(required = false) List<String> category,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) List<AssetStatus> status,
      @RequestParam(required = false) Boolean assigned,
      @RequestParam(required = false) String search,
      Pageable pageable) {
    var query =
        new FleetAssetService.AssetQuery(category, companyId, branchId, status, assigned, search);
    return PageResponse.from(service.list(query, pageable), row -> row);
  }

  /** Kategori süzgecinin seçenekleri. */
  @GetMapping("/assets/categories")
  @PreAuthorize(VIEW)
  List<String> categories() {
    return service.categories();
  }

  /** Aynı araca aynı adlı demirbaşın geçmiş zimmetlerini döner (mükerrer alım uyarısı). */
  @GetMapping("/assets/vehicle-history")
  @PreAuthorize(VIEW)
  List<AssignmentResponse> vehicleHistory(
      @RequestParam UUID vehicleId, @RequestParam String name) {
    return service.vehicleAssetHistory(vehicleId, name);
  }

  @GetMapping("/assets/{id}")
  @PreAuthorize(VIEW)
  AssetResponse get(@PathVariable UUID id) {
    return service.get(id);
  }

  @PostMapping("/assets")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  AssetResponse create(@Valid @RequestBody SaveAssetRequest request) {
    return service.create(request);
  }

  @PutMapping("/assets/{id}")
  @PreAuthorize(EDIT)
  AssetResponse update(@PathVariable UUID id, @Valid @RequestBody SaveAssetRequest request) {
    return service.update(id, request);
  }

  /** Pasife alma (silme yok). */
  @PostMapping("/assets/{id}/deactivate")
  @PreAuthorize(EDIT)
  AssetResponse deactivate(@PathVariable UUID id) {
    return service.deactivate(id);
  }

  // --- zimmet

  @PostMapping("/assets/{id}/assignments")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  AssignmentResponse assign(@PathVariable UUID id, @Valid @RequestBody AssignAssetRequest request) {
    return service.assign(id, request);
  }

  /** Süzgeçli zimmet listesi; {@code search} demirbaş, plaka, sürücü ve açıklamada. */
  @GetMapping("/asset-assignments")
  @PreAuthorize(VIEW)
  @SuppressWarnings("java:S107")
  PageResponse<AssignmentResponse> listAssignments(
      @RequestParam(required = false) List<UUID> assetId,
      @RequestParam(required = false) List<UUID> vehicleId,
      @RequestParam(required = false) List<UUID> driverId,
      @RequestParam(required = false) List<AssignmentStatus> status,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) String search,
      Pageable pageable) {
    var query =
        new FleetAssetService.AssignmentQuery(
            assetId, vehicleId, driverId, status, companyId, branchId, search);
    return PageResponse.from(service.listAssignments(query, pageable), row -> row);
  }

  @GetMapping("/asset-assignments/{id}")
  @PreAuthorize(VIEW)
  AssignmentResponse getAssignment(@PathVariable UUID id) {
    return service.getAssignment(id);
  }

  /** Kapanış: iade, kayıp ya da hurda. */
  @PostMapping("/asset-assignments/{id}/close")
  @PreAuthorize(EDIT)
  AssignmentResponse close(
      @PathVariable UUID id, @Valid @RequestBody CloseAssignmentRequest request) {
    return service.close(id, request);
  }

  /** Sürücü carisine yazılmış kayıp kesintisinin iptali (ters kayıt; mali izin gerekir). */
  @PostMapping("/asset-assignments/{id}/deduction/reverse")
  @PreAuthorize(EDIT)
  AssignmentResponse reverseDeduction(
      @PathVariable UUID id, @Valid @RequestBody ReverseDeductionRequest request) {
    return service.reverseDeduction(id, request);
  }

  /** Zimmet ve devir tutanağı (PDF, imza alanlı). */
  @GetMapping("/asset-assignments/{id}/pdf")
  @PreAuthorize(VIEW)
  ResponseEntity<byte[]> sheet(@PathVariable UUID id) {
    FleetAssetService.AssignmentSheet sheet = service.sheet(id);
    return ResponseEntity.ok()
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(sheet.fileName(), StandardCharsets.UTF_8)
                .build()
                .toString())
        .contentType(MediaType.APPLICATION_PDF)
        .body(sheet.content());
  }

  /** Aracın (dorse dahil) zimmetleri; açıklar önce. */
  @GetMapping("/vehicles/{vehicleId}/asset-assignments")
  @PreAuthorize(VIEW)
  List<AssignmentResponse> forVehicle(@PathVariable UUID vehicleId) {
    return service.forVehicle(vehicleId);
  }

  /** Sürücünün zimmetleri; açıklar önce. */
  @GetMapping("/drivers/{driverId}/asset-assignments")
  @PreAuthorize(VIEW)
  List<AssignmentResponse> forDriver(@PathVariable UUID driverId) {
    return service.forDriver(driverId);
  }
}
