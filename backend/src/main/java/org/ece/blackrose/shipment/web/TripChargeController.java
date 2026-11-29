package org.ece.blackrose.shipment.web;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.shipment.service.ShipmentViews;
import org.ece.blackrose.shipment.service.TripChargeService;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.StopChargeRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.StopResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.WaitingRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Seferin ek alacakları (P9-B2): bekleme (saat × ücret) ve durak masrafı. Fatura kesilene kadar
 * sevk izniyle yazılır; iş yeri kapsamı serviste (sefer kilidi). Yanıttaki tutarlar {@code
 * FINANCIAL_VIEW} yoksa boştur.
 */
@RestController
@RequestMapping("/api/v1/shipment")
public class TripChargeController {

  private static final String DISPATCH = "hasAuthority('SHIPMENT_DISPATCH')";

  private final TripChargeService charges;
  private final ShipmentViews views;

  public TripChargeController(TripChargeService charges, ShipmentViews views) {
    this.charges = charges;
    this.views = views;
  }

  @PutMapping("/shipments/{id}/waiting")
  @PreAuthorize(DISPATCH)
  ShipmentResponse changeWaiting(
      @PathVariable UUID id, @Valid @RequestBody WaitingRequest request) {
    return views.detail(charges.changeWaiting(id, request));
  }

  @PutMapping("/stops/{id}/charge")
  @PreAuthorize(DISPATCH)
  StopResponse changeStopCharge(
      @PathVariable UUID id, @Valid @RequestBody StopChargeRequest request) {
    return views.stopResponses(List.of(charges.changeCharge(id, request))).get(0);
  }
}
