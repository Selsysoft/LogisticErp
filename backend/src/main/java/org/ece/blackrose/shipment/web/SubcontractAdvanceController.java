package org.ece.blackrose.shipment.web;

import jakarta.validation.Valid;
import java.util.UUID;
import org.ece.blackrose.shipment.service.SubcontractAdvanceService;
import org.ece.blackrose.shipment.web.SubcontractAdvanceDtos.CreateSubcontractAdvanceRequest;
import org.ece.blackrose.shipment.web.SubcontractAdvanceDtos.ReverseSubcontractAdvanceRequest;
import org.ece.blackrose.shipment.web.SubcontractAdvanceDtos.SubcontractAdvanceListResponse;
import org.ece.blackrose.shipment.web.SubcontractAdvanceDtos.SubcontractAdvanceResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Taşeron yakıt/nakit avansı (P6-B8). Yazma {@code FINANCE_PAYMENT_CREATE}; okuma sefer ya da ödeme
 * izniyle, tutar {@code FINANCIAL_VIEW} maskesiyle. İş yeri kapsamı seferden serviste denetlenir.
 */
@RestController
@RequestMapping("/api/v1/shipment")
public class SubcontractAdvanceController {

  private static final String VIEW = "hasAnyAuthority('SHIPMENT_VIEW', 'FINANCE_PAYMENT_CREATE')";
  private static final String PAY = "hasAuthority('FINANCE_PAYMENT_CREATE')";

  private final SubcontractAdvanceService service;

  public SubcontractAdvanceController(SubcontractAdvanceService service) {
    this.service = service;
  }

  /** Etabın avansları ve açıkta kalan avans uyarıları. */
  @GetMapping("/legs/{legId}/subcontract-advances")
  @PreAuthorize(VIEW)
  SubcontractAdvanceListResponse list(@PathVariable UUID legId) {
    return service.list(legId);
  }

  /** Yeni avans; aynı {@code Idempotency-Key} ilk kaydı döner. */
  @PostMapping("/legs/{legId}/subcontract-advances")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(PAY)
  SubcontractAdvanceResponse create(
      @PathVariable UUID legId,
      @Valid @RequestBody CreateSubcontractAdvanceRequest request,
      @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey) {
    return service.create(legId, request, idempotencyKey);
  }

  /** Ters kayıt; mahsup edilmiş avans 409 {@code ADVANCE_OFFSET}. */
  @PostMapping("/subcontract-advances/{id}/reverse")
  @PreAuthorize(PAY)
  SubcontractAdvanceResponse reverse(
      @PathVariable UUID id, @Valid @RequestBody ReverseSubcontractAdvanceRequest request) {
    return service.reverse(id, request);
  }
}
