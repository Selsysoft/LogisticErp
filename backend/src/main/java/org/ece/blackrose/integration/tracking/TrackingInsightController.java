package org.ece.blackrose.integration.tracking;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.integration.repository.IntegrationRepositories.VehiclePositionRepository;
import org.ece.blackrose.integration.tracking.TrackingDtos.ShipmentEtaResponse;
import org.ece.blackrose.integration.tracking.TrackingDtos.TrackingOdometerResponse;
import org.ece.blackrose.integration.tracking.TrackingEtaService.Eta;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * DA-21c takip çıkarımları: seferin tahmini varışı (SHIPMENT_VIEW) ve aracın tarih aralığındaki
 * takip km'si (FLEET_VIEW; tur kartında öneri). İş yeri kapsamı uygulanır.
 */
@RestController
@RequestMapping("/api/v1/integration/gps")
public class TrackingInsightController {

  private static final ZoneId ISTANBUL = ZoneId.of("Europe/Istanbul");

  private final TrackingEtaService etas;
  private final ShipmentRepository shipments;
  private final VehicleRepository vehicles;
  private final VehiclePositionRepository positions;
  private final BranchScopeService scope;
  private final Clock clock = Clock.systemUTC();

  public TrackingInsightController(
      TrackingEtaService etas,
      ShipmentRepository shipments,
      VehicleRepository vehicles,
      VehiclePositionRepository positions,
      BranchScopeService scope) {
    this.etas = etas;
    this.shipments = shipments;
    this.vehicles = vehicles;
    this.positions = positions;
    this.scope = scope;
  }

  @GetMapping("/shipments/{id}/eta")
  @PreAuthorize("hasAuthority('SHIPMENT_VIEW')")
  ShipmentEtaResponse eta(@PathVariable UUID id) {
    Shipment shipment =
        shipments
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "SHIPMENT_NOT_FOUND", "Sefer bulunamadı."));
    scope.requireVisible(shipment.getBranchId());
    Eta eta = etas.forShipment(shipment);
    return new ShipmentEtaResponse(
        eta.shipmentId(),
        eta.status(),
        eta.vehicleId(),
        eta.plate(),
        eta.positionAt(),
        eta.stopId(),
        eta.stopName(),
        eta.distanceKm(),
        eta.speedKmh(),
        eta.eta(),
        eta.plannedAt(),
        eta.delayMinutes(),
        etas.delayThresholdMinutes());
  }

  /** {@code to} boşsa bugün; aralık İstanbul gün sınırlarıyla, iki uç dahil. */
  @GetMapping("/vehicles/{vehicleId}/odometer")
  @PreAuthorize("hasAuthority('FLEET_VIEW')")
  TrackingOdometerResponse odometer(
      @PathVariable UUID vehicleId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    Vehicle vehicle =
        vehicles
            .findById(vehicleId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı."));
    scope.requireVisible(vehicle.getBranchId());
    LocalDate end = to == null ? LocalDate.now(clock.withZone(ISTANBUL)) : to;
    if (end.isBefore(from)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY, "DATE_RANGE_INVALID", "Bitiş başlangıçtan önce.");
    }
    Instant start = from.atStartOfDay(ISTANBUL).toInstant();
    Instant stop = end.plusDays(1).atStartOfDay(ISTANBUL).toInstant();
    List<Object[]> rows = positions.odometerRange(vehicleId, start, stop);
    Object[] row = rows.isEmpty() ? new Object[] {null, null, 0L} : rows.get(0);
    BigDecimal min = decimal(row[0]);
    BigDecimal max = decimal(row[1]);
    long count = row[2] == null ? 0 : ((Number) row[2]).longValue();
    BigDecimal distance = count >= 2 && min != null && max != null ? max.subtract(min) : null;
    return new TrackingOdometerResponse(vehicleId, from, end, min, max, distance, count);
  }

  private static BigDecimal decimal(Object value) {
    if (value == null) {
      return null;
    }
    return value instanceof BigDecimal big ? big : new BigDecimal(value.toString());
  }
}
