package org.ece.blackrose.fleet.tour;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.fleet.tour.TourDtos.EntitlementRequest;
import org.ece.blackrose.fleet.tour.TourDtos.EntitlementResponse;
import org.ece.blackrose.fleet.tour.TourDtos.FuelChargeRequest;
import org.ece.blackrose.fleet.tour.TourDtos.FuelChargeResponse;
import org.ece.blackrose.fleet.tour.TourDtos.FuelReverseRequest;
import org.ece.blackrose.fleet.tour.TourDtos.TourRequest;
import org.ece.blackrose.fleet.tour.TourDtos.TourResponse;
import org.ece.blackrose.fleet.tour.TourDtos.TourShipmentResponse;
import org.ece.blackrose.fleet.tour.TourDtos.TourShipmentsRequest;
import org.ece.blackrose.fleet.tour.TourSheetDtos.TourSheetResponse;
import org.ece.blackrose.fleet.tour.TourTypes.TourStatus;
import org.ece.blackrose.reporting.service.ExportBranding;
import org.ece.blackrose.reporting.service.TableDownload;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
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
 * "Sefer Hesabı" tur kartı (K12; 14 §5.8). Okuma FLEET_VIEW (mali alanlar FINANCIAL_VIEW ile,
 * FinancialMask), düzenleme FLEET_EDIT; ek hak ediş ve yakıt açığı kesintisi ayrıca FINANCIAL_VIEW,
 * dışa aktarım FLEET_VIEW + FINANCIAL_VIEW. İş yeri kapsamı serviste.
 */
@RestController
@RequestMapping("/api/v1/fleet/tours")
public class VehicleTourController {

  private static final String VIEW = "hasAuthority('FLEET_VIEW')";
  private static final String EDIT = "hasAuthority('FLEET_EDIT')";
  private static final String EDIT_FIN =
      "hasAuthority('FLEET_EDIT') and hasAuthority('FINANCIAL_VIEW')";
  private static final String VIEW_FIN =
      "hasAuthority('FLEET_VIEW') and hasAuthority('FINANCIAL_VIEW')";

  private final VehicleTourService service;
  private final ExportBranding branding;

  public VehicleTourController(VehicleTourService service, ExportBranding branding) {
    this.service = service;
    this.branding = branding;
  }

  /** Aramalı süzgeçli liste; {@code search} tur no, not, plaka ve sürücü adında. */
  @GetMapping
  @PreAuthorize(VIEW)
  @SuppressWarnings("java:S107")
  PageResponse<TourResponse> list(
      @RequestParam(required = false) List<UUID> companyId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) List<UUID> vehicleId,
      @RequestParam(required = false) List<UUID> driverId,
      @RequestParam(required = false) List<TourStatus> status,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) String search,
      Pageable pageable) {
    var query =
        new VehicleTourService.ListQuery(
            companyId, branchId, vehicleId, driverId, status, from, to, search);
    return PageResponse.from(service.list(query, pageable), row -> row);
  }

  @GetMapping("/{id}")
  @PreAuthorize(VIEW)
  TourResponse get(@PathVariable UUID id) {
    return service.get(id);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  TourResponse create(@Valid @RequestBody TourRequest request) {
    return service.create(request);
  }

  @PutMapping("/{id}")
  @PreAuthorize(EDIT)
  TourResponse update(@PathVariable UUID id, @Valid @RequestBody TourRequest request) {
    return service.update(id, request);
  }

  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(EDIT)
  void delete(@PathVariable UUID id) {
    service.delete(id);
  }

  @PostMapping("/{id}/close")
  @PreAuthorize(EDIT)
  TourResponse close(@PathVariable UUID id) {
    return service.close(id);
  }

  @PostMapping("/{id}/reopen")
  @PreAuthorize(EDIT)
  TourResponse reopen(@PathVariable UUID id) {
    return service.reopen(id);
  }

  @GetMapping("/{id}/shipments")
  @PreAuthorize(VIEW)
  List<TourShipmentResponse> shipments(@PathVariable UUID id) {
    return service.shipments(id);
  }

  /** Aynı çekicinin tur tarihlerindeki (başlangıçtan 3 gün önce dahil) seferleri. */
  @GetMapping("/{id}/candidates")
  @PreAuthorize(VIEW)
  List<TourShipmentResponse> candidates(@PathVariable UUID id) {
    return service.candidates(id);
  }

  @PostMapping("/{id}/shipments")
  @PreAuthorize(EDIT)
  List<TourShipmentResponse> link(
      @PathVariable UUID id, @Valid @RequestBody TourShipmentsRequest request) {
    return service.link(id, request.shipmentIds());
  }

  @DeleteMapping("/{id}/shipments/{shipmentId}")
  @PreAuthorize(EDIT)
  List<TourShipmentResponse> unlink(@PathVariable UUID id, @PathVariable UUID shipmentId) {
    return service.unlink(id, shipmentId);
  }

  @GetMapping("/{id}/entitlements")
  @PreAuthorize(VIEW)
  List<EntitlementResponse> entitlements(@PathVariable UUID id) {
    return service.entitlements(id);
  }

  @PostMapping("/{id}/entitlements")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT_FIN)
  EntitlementResponse addEntitlement(
      @PathVariable UUID id, @Valid @RequestBody EntitlementRequest request) {
    return service.addEntitlement(id, request);
  }

  @PutMapping("/{id}/entitlements/{entitlementId}")
  @PreAuthorize(EDIT_FIN)
  EntitlementResponse updateEntitlement(
      @PathVariable UUID id,
      @PathVariable UUID entitlementId,
      @Valid @RequestBody EntitlementRequest request) {
    return service.updateEntitlement(id, entitlementId, request);
  }

  @DeleteMapping("/{id}/entitlements/{entitlementId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(EDIT_FIN)
  void removeEntitlement(@PathVariable UUID id, @PathVariable UUID entitlementId) {
    service.removeEntitlement(id, entitlementId);
  }

  /** Tur hesabı (görüntü para biriminde); mali izni olmayana tutarlar boş. */
  @GetMapping("/{id}/sheet")
  @PreAuthorize(VIEW)
  TourSheetResponse sheet(@PathVariable UUID id) {
    return service.sheet(id);
  }

  /** Müşteri tablosu düzeninde Excel/PDF ({@code format=xlsx|pdf|csv}). */
  @GetMapping("/{id}/sheet/export")
  @PreAuthorize(VIEW_FIN)
  ResponseEntity<byte[]> export(@PathVariable UUID id, @RequestParam String format) {
    TableDownload.requireFormat(format);
    TourResponse tour = service.get(id);
    TourSheetResponse sheet = service.sheet(id);
    return TableDownload.respond(
        branding.brand(
            TourSheetExport.table(sheet),
            tour.companyId(),
            ExportBranding.summary("Tur", tour.tourNo(), "Para birimi", tour.displayCurrency())),
        format,
        "sefer-hesabi-" + tour.tourNo());
  }

  /** Yakıt açığını şoföre keser (K9 sürücü kesintisi; tur başına tek). */
  @PostMapping("/{id}/fuel-shortage/charge")
  @PreAuthorize(EDIT_FIN)
  FuelChargeResponse chargeFuelShortage(
      @PathVariable UUID id, @Valid @RequestBody FuelChargeRequest request) {
    return service.chargeFuelShortage(id, request);
  }

  @PostMapping("/{id}/fuel-shortage/reverse")
  @PreAuthorize(EDIT_FIN)
  FuelChargeResponse reverseFuelShortage(
      @PathVariable UUID id, @Valid @RequestBody FuelReverseRequest request) {
    return service.reverseFuelShortage(id, request);
  }
}
