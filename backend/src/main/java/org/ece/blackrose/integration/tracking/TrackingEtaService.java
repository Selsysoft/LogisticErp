package org.ece.blackrose.integration.tracking;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.integration.domain.VehiclePosition;
import org.ece.blackrose.integration.repository.IntegrationRepositories.VehiclePositionRepository;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.domain.ShipmentStop;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopStatus;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentLegRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentStopRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DA-21c tahmini varış (2026-12-04): yolda (yüklü/yolda) seferin aracının son konumundan sıradaki
 * bekleyen durağa kuş uçuşu mesafe × yol katsayısı (1,25), ortalama hız (varsayılan 70 km/sa,
 * {@code app.tracking.eta-speed-kmh}) ile süre. Tahmin = max(konum anı + süre, şimdi). Durağın
 * planlanan zamanı (son teslim durağında boşsa seferin planlanan teslimi) ile fark eşiği
 * (varsayılan 60 dk, {@code app.tracking.delay-minutes}) aşarsa gecikme. Koordinatsız durak tahmin
 * vermez.
 */
@Service
public class TrackingEtaService {

  /** Kuş uçuşundan karayoluna yaklaşık katsayı. */
  static final double ROAD_FACTOR = 1.25;

  private static final double EARTH_KM = 6371.0088;

  /** Tahminin durumu. */
  public enum EtaStatus {
    ON_TIME,
    DELAYED,
    /** Planlanan zaman yok; yalnız tahmin. */
    NO_PLAN,
    /** Araç atanmamış ya da konumu yok. */
    NO_POSITION,
    /** Bekleyen durak yok ya da koordinatı yok. */
    NO_TARGET,
    /** Sefer yüklü/yolda değil. */
    NOT_ON_ROAD
  }

  /** Tek seferin tahmini. Boş alanlar durumdan anlaşılır. */
  public record Eta(
      UUID shipmentId,
      String shipmentNumber,
      UUID branchId,
      EtaStatus status,
      UUID vehicleId,
      String plate,
      Instant positionAt,
      UUID stopId,
      String stopName,
      BigDecimal distanceKm,
      int speedKmh,
      Instant eta,
      Instant plannedAt,
      Long delayMinutes) {

    public boolean delayed() {
      return status == EtaStatus.DELAYED;
    }
  }

  private final ShipmentRepository shipments;
  private final ShipmentLegRepository legs;
  private final ShipmentStopRepository stops;
  private final VehiclePositionRepository positions;
  private final VehicleRepository vehicles;
  private final int speedKmh;
  private final Duration threshold;
  private final Clock clock;

  @Autowired
  public TrackingEtaService(
      ShipmentRepository shipments,
      ShipmentLegRepository legs,
      ShipmentStopRepository stops,
      VehiclePositionRepository positions,
      VehicleRepository vehicles,
      @Value("${app.tracking.eta-speed-kmh:70}") int speedKmh,
      @Value("${app.tracking.delay-minutes:60}") int delayMinutes) {
    this(
        shipments,
        legs,
        stops,
        positions,
        vehicles,
        speedKmh,
        Duration.ofMinutes(delayMinutes),
        Clock.systemUTC());
  }

  TrackingEtaService(
      ShipmentRepository shipments,
      ShipmentLegRepository legs,
      ShipmentStopRepository stops,
      VehiclePositionRepository positions,
      VehicleRepository vehicles,
      int speedKmh,
      Duration threshold,
      Clock clock) {
    this.shipments = shipments;
    this.legs = legs;
    this.stops = stops;
    this.positions = positions;
    this.vehicles = vehicles;
    this.speedKmh = Math.max(1, speedKmh);
    this.threshold = threshold;
    this.clock = clock;
  }

  public int delayThresholdMinutes() {
    return (int) threshold.toMinutes();
  }

  @Transactional(readOnly = true)
  public Eta forShipment(Shipment shipment) {
    Instant now = clock.instant();
    List<ShipmentLeg> shipmentLegs = legs.findByShipmentIdOrderBySequenceNo(shipment.getId());
    if (shipment.getStatus() != ShipmentStatus.LOADED
        && shipment.getStatus() != ShipmentStatus.IN_TRANSIT) {
      return empty(shipment, EtaStatus.NOT_ON_ROAD, null, null);
    }
    UUID vehicleId = currentVehicle(shipmentLegs, now);
    String plate = vehicleId == null ? null : plate(vehicleId);
    VehiclePosition position =
        vehicleId == null
            ? null
            : positions.findFirstByVehicleIdOrderByRecordedAtDesc(vehicleId).orElse(null);
    if (position == null || position.getLatitude() == null || position.getLongitude() == null) {
      return empty(shipment, EtaStatus.NO_POSITION, vehicleId, plate);
    }
    List<ShipmentStop> all = stops.findByShipmentIdOrderBySequenceNo(shipment.getId());
    ShipmentStop target = nextStop(all);
    if (target == null) {
      return empty(shipment, EtaStatus.NO_TARGET, vehicleId, plate);
    }
    double km =
        haversineKm(
                position.getLatitude().doubleValue(),
                position.getLongitude().doubleValue(),
                target.getLatitude().doubleValue(),
                target.getLongitude().doubleValue())
            * ROAD_FACTOR;
    Instant eta = estimate(position.getRecordedAt(), km, speedKmh, now);
    Instant planned = plannedAt(shipment, all, target);
    Long delay = planned == null ? null : Duration.between(planned, eta).toMinutes();
    EtaStatus status;
    if (planned == null) {
      status = EtaStatus.NO_PLAN;
    } else {
      status =
          Duration.ofMinutes(delay).compareTo(threshold) > 0
              ? EtaStatus.DELAYED
              : EtaStatus.ON_TIME;
    }
    return new Eta(
        shipment.getId(),
        shipment.getNumber(),
        shipment.getBranchId(),
        status,
        vehicleId,
        plate,
        position.getRecordedAt(),
        target.getId(),
        target.getName() != null ? target.getName() : target.getCity(),
        BigDecimal.valueOf(km).setScale(1, RoundingMode.HALF_UP),
        speedKmh,
        eta,
        planned,
        delay);
  }

  /** Verilen araçlarla yolda olan seferlerden gecikenler (uyarı merkezi). */
  @Transactional(readOnly = true)
  public List<Eta> delayed(Collection<UUID> vehicleIds) {
    if (vehicleIds.isEmpty()) {
      return List.of();
    }
    Set<UUID> shipmentIds = new LinkedHashSet<>();
    legs.onRoadLegs(vehicleIds).forEach(leg -> shipmentIds.add(leg.getShipmentId()));
    List<Eta> result = new ArrayList<>();
    for (Shipment shipment : shipments.findAllById(shipmentIds)) {
      Eta eta = forShipment(shipment);
      if (eta.delayed() && vehicleIds.contains(eta.vehicleId())) {
        result.add(eta);
      }
    }
    result.sort(Comparator.comparing(Eta::delayMinutes).reversed());
    return result;
  }

  /** Şu an (ya da en son) çalışan araçlı etap; yoksa ilk araçlı etap. */
  static UUID currentVehicle(List<ShipmentLeg> legs, Instant now) {
    UUID current = null;
    for (ShipmentLeg leg : legs) {
      if (leg.getVehicleId() == null) {
        continue;
      }
      if (current == null || leg.getPlannedStart() == null || !leg.getPlannedStart().isAfter(now)) {
        current = leg.getVehicleId();
      }
    }
    return current;
  }

  /** İlk bekleyen durak; koordinatı yoksa {@code null} (atlanan ya da tamamlanan geçilir). */
  static ShipmentStop nextStop(List<ShipmentStop> stops) {
    for (ShipmentStop stop : stops) {
      if (stop.getStatus() == StopStatus.PENDING) {
        return stop.getLatitude() == null || stop.getLongitude() == null ? null : stop;
      }
    }
    return null;
  }

  /** Durağın planı; son teslim durağında plan yoksa seferin planlanan teslimi. */
  static Instant plannedAt(Shipment shipment, List<ShipmentStop> all, ShipmentStop target) {
    if (target.getPlannedAt() != null) {
      return target.getPlannedAt();
    }
    ShipmentStop lastDelivery =
        all.stream()
            .filter(stop -> stop.getKind() == StopKind.DELIVERY)
            .reduce((first, second) -> second)
            .orElse(null);
    return Objects.equals(lastDelivery, target) ? shipment.getPlannedDelivery() : null;
  }

  static Instant estimate(Instant positionAt, double km, int speedKmh, Instant now) {
    long seconds = Math.round(km / speedKmh * 3600);
    Instant fromPosition = positionAt.plusSeconds(seconds);
    return fromPosition.isBefore(now) ? now : fromPosition;
  }

  static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
    double dLat = Math.toRadians(lat2 - lat1);
    double dLon = Math.toRadians(lon2 - lon1);
    double a =
        Math.sin(dLat / 2) * Math.sin(dLat / 2)
            + Math.cos(Math.toRadians(lat1))
                * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2)
                * Math.sin(dLon / 2);
    return 2 * EARTH_KM * Math.asin(Math.min(1, Math.sqrt(a)));
  }

  private Eta empty(Shipment shipment, EtaStatus status, UUID vehicleId, String plate) {
    return new Eta(
        shipment.getId(),
        shipment.getNumber(),
        shipment.getBranchId(),
        status,
        vehicleId,
        plate,
        null,
        null,
        null,
        null,
        speedKmh,
        null,
        shipment.getPlannedDelivery(),
        null);
  }

  private String plate(UUID vehicleId) {
    return vehicles.findById(vehicleId).map(Vehicle::getPlate).orElse(null);
  }
}
