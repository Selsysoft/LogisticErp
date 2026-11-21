package org.ece.blackrose.shipment.service;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.shipment.domain.LocationPoint;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentCargo;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.domain.ShipmentStop;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ChangeEntity;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentCargoRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentLegRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentStopRepository;
import org.ece.blackrose.shipment.web.ShipmentDtos.StopRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Seferin güzergâhını tek yerden değiştirir (P4-B2a): sefer düzenlemesi (durak yoksa) ve durak
 * servisi (durak varsa, {@link StopRoutes} türetmesiyle) aynı yolu kullanır; ilk/son etabın sefer
 * değerini taşıyan ucu birlikte değişir, her değişiklik günlüğe yazılır. Durak isteğini nokta
 * kartından ve yük kalemlerinden çözer.
 */
@Component
public class ShipmentRouteSupport {

  private final ShipmentStopRepository stops;
  private final ShipmentLegRepository legs;
  private final ShipmentCargoRepository cargo;
  private final ShipmentChangeLogService changeLog;
  private final LocationPointService points;
  private final AccountRepository accounts;

  public ShipmentRouteSupport(
      ShipmentStopRepository stops,
      ShipmentLegRepository legs,
      ShipmentCargoRepository cargo,
      ShipmentChangeLogService changeLog,
      LocationPointService points,
      AccountRepository accounts) {
    this.stops = stops;
    this.legs = legs;
    this.cargo = cargo;
    this.changeLog = changeLog;
    this.points = points;
    this.accounts = accounts;
  }

  /** Seferin durağı var mı (varsa çıkış/varış doğrudan düzenlenmez). */
  boolean hasStops(UUID shipmentId) {
    return stops.existsByShipmentId(shipmentId);
  }

  /**
   * Durağın yeri: nokta kartı seçildiyse kart değerleri (istekte dolu alan önce gelir), değilse
   * istek; ad zorunlu, koordinat birlikte.
   */
  ShipmentStop.Place resolve(StopRequest request) {
    LocationPoint point =
        request.locationPointId() == null ? null : points.forStop(request.locationPointId());
    boolean requestCoordinates = request.latitude() != null || request.longitude() != null;
    if (requestCoordinates && (request.latitude() == null || request.longitude() == null)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "COORDINATES_INCOMPLETE",
          "Enlem ve boylam birlikte girilmelidir.");
    }
    String name = pick(request.name(), point == null ? null : point.getName());
    if (name == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "STOP_PLACE_REQUIRED",
          "Durak için nokta kartı seçin ya da yer adı yazın.");
    }
    UUID accountId =
        request.accountId() != null
            ? request.accountId()
            : (point == null ? null : point.getAccountId());
    if (accountId != null && !accounts.existsById(accountId)) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Cari bulunamadı.");
    }
    return new ShipmentStop.Place(
        point == null ? null : point.getId(),
        accountId,
        name,
        pick(request.address(), point == null ? null : point.getAddress()),
        pick(request.city(), point == null ? null : point.getCity()),
        pick(request.district(), point == null ? null : point.getDistrict()),
        requestCoordinates ? request.latitude() : (point == null ? null : point.getLatitude()),
        requestCoordinates ? request.longitude() : (point == null ? null : point.getLongitude()),
        pick(request.contactName(), point == null ? null : point.getContactName()),
        pick(request.contactPhone(), point == null ? null : point.getContactPhone()));
  }

  /** Durağı istekle doldurur; yük kalemleri bu seferin olmalı (422). */
  void fill(ShipmentStop stop, StopRequest request) {
    ShipmentStop.Place place = resolve(request);
    List<UUID> cargoIds = request.cargoIds() == null ? List.of() : request.cargoIds();
    if (!cargoIds.isEmpty()) {
      Set<UUID> own =
          cargo.findByShipmentIdOrderByCreatedAt(stop.getShipmentId()).stream()
              .map(ShipmentCargo::getId)
              .collect(Collectors.toSet());
      if (!own.containsAll(cargoIds)) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "CARGO_NOT_IN_SHIPMENT",
            "Durağa yalnız bu seferin yük kalemleri bağlanır.");
      }
    }
    stop.apply(request.kind(), place, request.plannedAt(), pick(request.notes(), null), cargoIds);
  }

  /** Duraklardan çıkış/varışı yeniden türetir ve uygular. */
  void rederive(Shipment shipment, String reason) {
    List<StopRoutes.Place> places =
        stops.findByShipmentIdOrderBySequenceNo(shipment.getId()).stream()
            .map(stop -> new StopRoutes.Place(stop.getKind(), stop.getName(), stop.getCity()))
            .toList();
    StopRoutes.Route route =
        StopRoutes.derive(places, shipment.getOrigin(), shipment.getDestination());
    applyRoute(shipment, route.origin(), route.destination(), reason);
  }

  /**
   * Güzergâhı değiştirir: ilk etabın çıkışı ve son etabın varışı sefer değerini taşıyorsa birlikte
   * değişir. Değişmeyen değer günlüğe yazılmaz.
   */
  void applyRoute(Shipment shipment, String origin, String destination, String reason) {
    List<ShipmentLeg> list = legs.findByShipmentIdOrderBySequenceNo(shipment.getId());
    if (!list.isEmpty()) {
      ShipmentLeg first = list.get(0);
      ShipmentLeg last = list.get(list.size() - 1);
      for (ShipmentLeg leg : list) {
        String legOrigin =
            leg == first && leg.getOrigin().equals(shipment.getOrigin()) ? origin : leg.getOrigin();
        String legDestination =
            leg == last && leg.getDestination().equals(shipment.getDestination())
                ? destination
                : leg.getDestination();
        changeLog.record(
            leg.getShipmentId(),
            ChangeEntity.LEG,
            leg.getId(),
            "origin",
            leg.getOrigin(),
            legOrigin,
            reason);
        changeLog.record(
            leg.getShipmentId(),
            ChangeEntity.LEG,
            leg.getId(),
            "destination",
            leg.getDestination(),
            legDestination,
            reason);
        leg.changeRoute(legOrigin, legDestination);
      }
    }
    changeLog.record(
        shipment.getId(),
        ChangeEntity.SHIPMENT,
        shipment.getId(),
        "origin",
        shipment.getOrigin(),
        origin,
        reason);
    changeLog.record(
        shipment.getId(),
        ChangeEntity.SHIPMENT,
        shipment.getId(),
        "destination",
        shipment.getDestination(),
        destination,
        reason);
    shipment.changeRoute(origin, destination);
  }

  private static String pick(String requested, String fallback) {
    return requested == null || requested.isBlank() ? fallback : requested.trim();
  }
}
