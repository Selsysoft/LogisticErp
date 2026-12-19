package org.ece.blackrose.driverapp.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.driverapp.domain.DriverEvent;
import org.ece.blackrose.driverapp.domain.DriverEvent.Kind;
import org.ece.blackrose.driverapp.repository.DriverAppRepositories.DriverEventRepository;
import org.ece.blackrose.driverapp.service.TripSteps.StepEvent;
import org.ece.blackrose.driverapp.service.TripSteps.View;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentStop;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopStatus;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentStopRepository;
import org.ece.blackrose.shipment.service.ShipmentStopService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Sefer adımlarının sunucu kuralları (sofor.md SFR-011, SFR-012, SFR-F03): sıra kontrolü, durak
 * varış/tamamlanma yan etkileri ve 10 dakikalık geri alma. Kurallar {@link TripSteps}'te saftır.
 */
@Service
public class TripStepService {

  private final DriverEventRepository events;
  private final ShipmentRepository shipments;
  private final ShipmentStopRepository stops;
  private final ShipmentStopService stopService;

  public TripStepService(
      DriverEventRepository events,
      ShipmentRepository shipments,
      ShipmentStopRepository stops,
      ShipmentStopService stopService) {
    this.events = events;
    this.shipments = shipments;
    this.stops = stops;
    this.stopService = stopService;
  }

  /** Sevkiyat satır kilidiyle okunur: eşzamanlı iki adım sırayı bozamaz. */
  public Shipment lock(UUID shipmentId) {
    return shipments
        .findForUpdate(shipmentId)
        .orElseThrow(
            () ->
                new BusinessException(HttpStatus.NOT_FOUND, "TRIP_NOT_FOUND", "Sefer bulunamadı."));
  }

  public View view(Shipment shipment) {
    List<ShipmentStop> all = stops.findByShipmentIdOrderBySequenceNo(shipment.getId());
    boolean pickupPending =
        all.stream()
            .anyMatch(s -> s.getKind() == StopKind.PICKUP && s.getStatus() == StopStatus.PENDING);
    List<StepEvent> history =
        events.findByShipmentIdOrderByCreatedAtAsc(shipment.getId()).stream()
            .map(
                e ->
                    new StepEvent(e.getId(), e.getKind(), e.getCorrectsEventId(), e.getCreatedAt()))
            .toList();
    return TripSteps.view(shipment.getStatus(), history, pickupPending, Instant.now());
  }

  /** Kapanmış seferde şoför yazamaz (sofor.md SFR-013). */
  public void requireOpen(Shipment shipment) {
    if (TripSteps.isClosed(shipment.getStatus())) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "TRIP_CLOSED", "Sefer kapatıldı; yeni kayıt girilemez.");
    }
  }

  /** Sıradaki adım değilse 409 {@code STEP_OUT_OF_ORDER}. Sıra dışı olaylar (mola vb.) serbest. */
  public void requireAllowed(Shipment shipment, Kind kind) {
    requireOpen(shipment);
    if (!TripSteps.STEP_KINDS.contains(kind)) {
      return;
    }
    View view = view(shipment);
    if (!view.allowed().contains(kind)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "STEP_OUT_OF_ORDER",
          "Bu adım şu an yapılamaz; sıradaki adım: "
              + (view.allowed().isEmpty() ? "yok" : view.allowed().get(0)));
    }
  }

  /**
   * Adımın durak etkisi: varış adımı sıradaki bekleyen durağı ulaşıldı yapar; yükleme tamamlandı
   * ulaşılmış yükleme durağını, teslim de ulaşılmış teslim durağını tamamlar. Durağı olmayan
   * seferde yalnız olay yazılır.
   */
  public void applyStop(UUID shipmentId, DriverEvent event, Instant at) {
    Optional<ShipmentStop> target =
        switch (event.getKind()) {
          case ARRIVED_PICKUP -> first(shipmentId, StopKind.PICKUP, StopStatus.PENDING);
          case ARRIVED_DELIVERY -> first(shipmentId, StopKind.DELIVERY, StopStatus.PENDING);
          case LOADED -> first(shipmentId, StopKind.PICKUP, StopStatus.ARRIVED);
          case DELIVERED -> first(shipmentId, StopKind.DELIVERY, StopStatus.ARRIVED);
          default -> Optional.empty();
        };
    target.ifPresent(
        stop -> {
          StopStatus next =
              event.getKind() == Kind.ARRIVED_PICKUP || event.getKind() == Kind.ARRIVED_DELIVERY
                  ? StopStatus.ARRIVED
                  : StopStatus.COMPLETED;
          stopService.changeStatus(stop.getId(), next, at);
          event.attachStop(stop.getId());
        });
  }

  /**
   * Son adımı geri alır: düzeltme olayı yazılır, varış adımının durağı bekliyor durumuna döner.
   *
   * @return geri alınan olay
   */
  public DriverEvent undo(Shipment shipment, UUID driverId) {
    requireOpen(shipment);
    View view = view(shipment);
    if (view.undoEventId() == null) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "UNDO_NOT_ALLOWED",
          "Geri alınacak adım yok ya da süresi doldu; düzeltme için ofise yazın.");
    }
    DriverEvent original = events.findById(view.undoEventId()).orElseThrow();
    DriverEvent correction =
        new DriverEvent(
            shipment.getId(), driverId, Kind.CORRECTION, Instant.now(), null, null, null);
    correction.corrects(original.getId());
    events.save(correction);
    if (original.getStopId() != null) {
      stopService.revertArrival(original.getStopId());
    }
    return original;
  }

  private Optional<ShipmentStop> first(UUID shipmentId, StopKind kind, StopStatus status) {
    return stops.findByShipmentIdOrderBySequenceNo(shipmentId).stream()
        .filter(s -> s.getKind() == kind && s.getStatus() == status)
        .findFirst();
  }
}
