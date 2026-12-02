package org.ece.blackrose.fleet.tour;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.fleet.tour.TourDtos.FixedCostRequest;
import org.ece.blackrose.fleet.tour.TourDtos.FixedCostResponse;
import org.ece.blackrose.fleet.tour.TourDtos.VehiclePurchaseRequest;
import org.ece.blackrose.fleet.tour.TourDtos.VehiclePurchaseResponse;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostScope;
import org.springframework.http.HttpStatus;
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
 * Sabit gider tanımları (14 §5.6) ve araç alış bilgisi (07 9.6 amortisman). Tutarlar mali olduğu
 * için okuma FLEET_VIEW + FINANCIAL_VIEW, yazma FLEET_EDIT + FINANCIAL_VIEW.
 */
@RestController
@RequestMapping("/api/v1/fleet/fixed-costs")
public class FixedCostController {

  private static final String VIEW =
      "hasAuthority('FLEET_VIEW') and hasAuthority('FINANCIAL_VIEW')";
  private static final String EDIT =
      "hasAuthority('FLEET_EDIT') and hasAuthority('FINANCIAL_VIEW')";

  private final FixedCostService service;

  public FixedCostController(FixedCostService service) {
    this.service = service;
  }

  /** Süzgeçli liste; {@code search} etikette. */
  @GetMapping
  @PreAuthorize(VIEW)
  List<FixedCostResponse> list(
      @RequestParam(required = false) List<FixedCostScope> scope,
      @RequestParam(required = false) List<UUID> vehicleId,
      @RequestParam(required = false) List<UUID> driverId,
      @RequestParam(required = false) String search) {
    return service.list(scope, vehicleId, driverId, search);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  FixedCostResponse create(@Valid @RequestBody FixedCostRequest request) {
    return service.create(request);
  }

  @PutMapping("/{id}")
  @PreAuthorize(EDIT)
  FixedCostResponse update(@PathVariable UUID id, @Valid @RequestBody FixedCostRequest request) {
    return service.update(id, request);
  }

  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(EDIT)
  void delete(@PathVariable UUID id) {
    service.delete(id);
  }

  @GetMapping("/vehicles/{vehicleId}/purchase")
  @PreAuthorize(VIEW)
  VehiclePurchaseResponse purchase(@PathVariable UUID vehicleId) {
    return service.purchase(vehicleId);
  }

  @PutMapping("/vehicles/{vehicleId}/purchase")
  @PreAuthorize(EDIT)
  VehiclePurchaseResponse updatePurchase(
      @PathVariable UUID vehicleId, @Valid @RequestBody VehiclePurchaseRequest request) {
    return service.updatePurchase(vehicleId, request);
  }
}
