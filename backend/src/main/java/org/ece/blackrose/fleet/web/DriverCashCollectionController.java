package org.ece.blackrose.fleet.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.fleet.service.DriverCashCollectionService;
import org.ece.blackrose.fleet.service.DriverCashCollectionService.CollectionView;
import org.ece.blackrose.fleet.service.DriverCashCollectionService.CreateCommand;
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

/** Şoförün alıcıdan elden nakit tahsilat uçları. */
@RestController
@RequestMapping("/api/v1/fleet")
public class DriverCashCollectionController {

  private static final String VIEW =
      "hasAnyAuthority('FLEET_VIEW', 'FINANCE_VIEW', 'SHIPMENT_VIEW')";
  private static final String CREATE =
      "hasAnyAuthority('FLEET_EDIT', 'FINANCE_PAYMENT_CREATE', 'SHIPMENT_DISPATCH')";
  private static final String REVERSE = "hasAnyAuthority('FLEET_EDIT', 'FINANCE_PAYMENT_CREATE')";

  public record CreateDriverCollectionRequest(
      @NotNull UUID customerId,
      UUID shipmentId,
      @NotNull LocalDate date,
      @NotNull @Valid Money money,
      @Positive BigDecimal exchangeRate,
      @Size(max = 500) String note) {}

  public record ReverseDriverCollectionRequest(LocalDate date, @Size(max = 500) String reason) {}

  private final DriverCashCollectionService service;

  public DriverCashCollectionController(DriverCashCollectionService service) {
    this.service = service;
  }

  @GetMapping("/drivers/{driverId}/cash-collections")
  @PreAuthorize(VIEW)
  List<CollectionView> byDriver(@PathVariable UUID driverId) {
    return service.byDriver(driverId);
  }

  @PostMapping("/drivers/{driverId}/cash-collections")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(CREATE)
  CollectionView create(
      @PathVariable UUID driverId,
      @Valid @RequestBody CreateDriverCollectionRequest request,
      @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey) {
    return service.record(
        driverId,
        new CreateCommand(
            request.customerId(),
            request.shipmentId(),
            request.date(),
            request.money(),
            request.exchangeRate(),
            request.note(),
            idempotencyKey));
  }

  @GetMapping("/shipments/{shipmentId}/driver-collections")
  @PreAuthorize(VIEW)
  List<CollectionView> byShipment(@PathVariable UUID shipmentId) {
    return service.byShipment(shipmentId);
  }

  @PostMapping("/driver-collections/{id}/reverse")
  @PreAuthorize(REVERSE)
  CollectionView reverse(
      @PathVariable UUID id,
      @Valid @RequestBody(required = false) ReverseDriverCollectionRequest request) {
    return service.reverse(
        id, request == null ? null : request.date(), request == null ? null : request.reason());
  }
}
