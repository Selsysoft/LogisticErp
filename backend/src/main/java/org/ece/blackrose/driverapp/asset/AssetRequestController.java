package org.ece.blackrose.driverapp.asset;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.driverapp.asset.AssetRequestService.ApproveBody;
import org.ece.blackrose.driverapp.asset.AssetRequestService.AssetReceiptResponse;
import org.ece.blackrose.driverapp.asset.AssetRequestService.AssetRequestResponse;
import org.ece.blackrose.driverapp.asset.AssetRequestService.QuoteBody;
import org.ece.blackrose.driverapp.asset.AssetRequestService.RejectBody;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Zimmet teslim onayı ve talepleri (sofor.md SFR-F07). Şoför uçları DRIVER_APP; ofis kuyruğu
 * FLEET_VIEW, karar FLEET_EDIT (Filo Müdürü).
 */
@RestController
public class AssetRequestController {

  private static final String DRIVER = "hasAuthority('DRIVER_APP')";

  private final AssetRequestService service;

  public AssetRequestController(AssetRequestService service) {
    this.service = service;
  }

  @PostMapping(
      value = "/api/v1/driver/assets/{id}/receive",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize(DRIVER)
  AssetReceiptResponse receive(
      @PathVariable UUID id, @RequestParam(required = false) MultipartFile file) {
    return service.receive(id, file);
  }

  @PostMapping(
      value = "/api/v1/driver/assets/{id}/requests",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(DRIVER)
  AssetRequestResponse create(
      @PathVariable UUID id,
      @RequestParam UUID clientId,
      @RequestParam AssetRequest.Kind kind,
      @RequestParam(required = false) String note,
      @RequestParam(required = false) MultipartFile file) {
    return service.create(id, clientId, kind, note, file);
  }

  @GetMapping("/api/v1/driver/asset-requests")
  @PreAuthorize(DRIVER)
  List<AssetRequestResponse> mine() {
    return service.mine();
  }

  @GetMapping("/api/v1/fleet/asset-requests")
  @PreAuthorize("hasAuthority('FLEET_VIEW')")
  List<AssetRequestResponse> list(@RequestParam(defaultValue = "true") boolean open) {
    return service.list(open);
  }

  @PostMapping("/api/v1/fleet/asset-requests/{id}/quote")
  @PreAuthorize("hasAuthority('FLEET_EDIT')")
  AssetRequestResponse quote(@PathVariable UUID id, @Valid @RequestBody QuoteBody body) {
    return service.quote(id, body);
  }

  @PostMapping("/api/v1/fleet/asset-requests/{id}/approve")
  @PreAuthorize("hasAuthority('FLEET_EDIT')")
  AssetRequestResponse approve(@PathVariable UUID id, @Valid @RequestBody ApproveBody body) {
    return service.approve(id, body);
  }

  @PostMapping("/api/v1/fleet/asset-requests/{id}/reject")
  @PreAuthorize("hasAuthority('FLEET_EDIT')")
  AssetRequestResponse reject(@PathVariable UUID id, @Valid @RequestBody RejectBody body) {
    return service.reject(id, body);
  }
}
