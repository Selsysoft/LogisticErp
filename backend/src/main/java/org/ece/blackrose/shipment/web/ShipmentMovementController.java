package org.ece.blackrose.shipment.web;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.finance.web.FinanceDtos.SettlementResponse;
import org.ece.blackrose.finance.web.FinanceMapper;
import org.ece.blackrose.shipment.domain.ShipmentTypes.MovementType;
import org.ece.blackrose.shipment.service.ShipmentMovementService;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentCollectionRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentMovementListResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sefer hareketleri ve sefer çekmecesinden tahsilat (P6-B3, DA 1.19). Tahsilatın düzeltmesi mevcut
 * {@code POST /api/v1/finance/settlements/{id}/reverse} ters kayıt ucundandır.
 */
@RestController
@RequestMapping("/api/v1/shipment")
public class ShipmentMovementController {

  private static final String VIEW = "hasAuthority('SHIPMENT_VIEW')";
  private static final String COLLECT = "hasAuthority('FINANCE_PAYMENT_CREATE')";
  private static final String IDEMPOTENCY_HEADER = "Idempotency-Key";

  private final ShipmentMovementService movements;
  private final FinanceMapper financeMapper;

  public ShipmentMovementController(
      ShipmentMovementService movements, FinanceMapper financeMapper) {
    this.movements = movements;
    this.financeMapper = financeMapper;
  }

  /**
   * Seferin tüm para hareketleri, kronolojik; {@code types} tür süzgeci (tekrarlı), {@code q}
   * açıklama/cari araması. Tutarlar ve toplamlar {@code FINANCIAL_VIEW} olmadan null.
   */
  @GetMapping("/shipments/{id}/movements")
  @PreAuthorize(VIEW)
  ShipmentMovementListResponse listShipmentMovements(
      @PathVariable UUID id,
      @RequestParam(required = false) List<MovementType> types,
      @RequestParam(required = false) String q) {
    return movements.movements(id, types, q);
  }

  /**
   * Sefer tahsilatı: seferin müşteri carisine, seferin iş yerinde (şirketinde) tahsilat; aynı
   * {@code Idempotency-Key} ile tekrar ilk kaydı döner.
   */
  @PostMapping("/shipments/{id}/collections")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(COLLECT)
  SettlementResponse createShipmentCollection(
      @PathVariable UUID id,
      @Valid @RequestBody ShipmentCollectionRequest request,
      @RequestHeader(name = IDEMPOTENCY_HEADER, required = false) String idempotencyKey) {
    return financeMapper.toResponse(movements.collect(id, request, idempotencyKey));
  }
}
