package org.ece.blackrose.shipment.web;

import java.util.UUID;
import org.ece.blackrose.shipment.service.ProfitDetailService;
import org.ece.blackrose.shipment.service.ShipmentService;
import org.ece.blackrose.shipment.web.ProfitDetailDtos.ProfitDetailResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Kârlılık sekmesi detayı (2026-12-04): tamamen mali içerik, mali görme izni ister. */
@RestController
public class ProfitDetailController {

  private final ShipmentService shipments;
  private final ProfitDetailService details;

  public ProfitDetailController(ShipmentService shipments, ProfitDetailService details) {
    this.shipments = shipments;
    this.details = details;
  }

  @GetMapping("/api/v1/shipment/shipments/{id}/profit/detail")
  @PreAuthorize("hasAuthority('SHIPMENT_VIEW') and hasAuthority('FINANCIAL_VIEW')")
  ProfitDetailResponse detail(@PathVariable UUID id) {
    return details.detail(shipments.get(id));
  }
}
