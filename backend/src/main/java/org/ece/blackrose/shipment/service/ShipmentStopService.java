package org.ece.blackrose.shipment.service;

import java.time.Instant;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentStop;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ChangeEntity;
import org.ece.blackrose.shipment.domain.ShipmentTypes.EditLevel;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopStatus;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentStopRepository;
import org.ece.blackrose.shipment.web.ShipmentDtos.StopRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sefer durakları (DA-1 1.17, P4-B2a). Ekleme, düzenleme, sıralama ve silme (yumuşak) yalnız tam
 * düzenlenebilir seferde (teklif/planlı; aksi 422 {@code FIELD_NOT_EDITABLE}); tamamlanan ya da
 * atlanan durak düzenlenmez, silinmez, yeri değişmez; ondan önceki açık durak da silinmez (422
 * {@code STOP_COMPLETED}). Her yapısal değişiklikten sonra çıkış/varış duraklardan yeniden
 * türetilir. Durak durumu planlı, yüklenmiş ve yoldaki seferde güncellenir; seferin teslim koşulu
 * (tek teslim kanıtı) değişmez. P9-B2: seferde en çok üç durak (422 {@code STOP_LIMIT_EXCEEDED});
 * istekteki durak masrafı formla birlikte yazılır.
 */
@Service
public class ShipmentStopService {

  private static final Set<ShipmentStatus> STATUS_OPEN =
      EnumSet.of(ShipmentStatus.PLANNED, ShipmentStatus.LOADED, ShipmentStatus.IN_TRANSIT);

  private static final Map<StopStatus, Set<StopStatus>> NEXT =
      Map.of(
          StopStatus.PENDING,
          EnumSet.of(StopStatus.ARRIVED, StopStatus.COMPLETED, StopStatus.SKIPPED),
          StopStatus.ARRIVED,
          EnumSet.of(StopStatus.COMPLETED, StopStatus.SKIPPED));

  private final ShipmentService shipments;
  private final ShipmentStopRepository stops;
  private final ShipmentRouteSupport routes;
  private final ShipmentChangeLogService changeLog;
  private final AuditService audit;

  public ShipmentStopService(
      ShipmentService shipments,
      ShipmentStopRepository stops,
      ShipmentRouteSupport routes,
      ShipmentChangeLogService changeLog,
      AuditService audit) {
    this.shipments = shipments;
    this.stops = stops;
    this.routes = routes;
    this.changeLog = changeLog;
    this.audit = audit;
  }

  @Transactional(readOnly = true)
  public List<ShipmentStop> list(UUID shipmentId) {
    shipments.get(shipmentId);
    return stops.findByShipmentIdOrderBySequenceNo(shipmentId);
  }

  @Transactional
  public ShipmentStop add(UUID shipmentId, StopRequest request) {
    Shipment shipment = shipments.lock(shipmentId);
    requireStructural(shipment);
    List<ShipmentStop> current = stops.findByShipmentIdOrderBySequenceNo(shipmentId);
    ShipmentStop stop = new ShipmentStop(shipmentId, current.size() + 1);
    routes.fill(stop, request);
    applyCharge(stop, shipment, request);
    TripCharges.requireStopLimit(current.size() + 1);
    stops.save(stop);
    log(stop, "added", null, label(stop));
    routes.rederive(shipment, null);
    return stop;
  }

  @Transactional
  public ShipmentStop update(UUID stopId, StopRequest request) {
    ShipmentStop stop = find(stopId);
    Shipment shipment = shipments.lock(stop.getShipmentId());
    requireStructural(shipment);
    requireOpen(stop);
    String before = label(stop);
    routes.fill(stop, request);
    // Mali alanı görmeyen kullanıcının formu masrafı boş gönderir (maskeli): mevcut masraf korunur.
    if (FinancialMask.visible()) {
      applyCharge(stop, shipment, request);
    }
    log(stop, "updated", before, label(stop));
    routes.rederive(shipment, null);
    return stop;
  }

  @Transactional
  public void delete(UUID stopId) {
    ShipmentStop stop = find(stopId);
    Shipment shipment = shipments.lock(stop.getShipmentId());
    requireStructural(shipment);
    requireOpen(stop);
    // Biten durak yerinde kalır (reorder ile aynı kural): ondan önceki açık durak silinirse sıra
    // kayardı.
    for (ShipmentStop other : stops.findByShipmentIdOrderBySequenceNo(shipment.getId())) {
      if (other.getStatus().isFinal() && other.getSequenceNo() > stop.getSequenceNo()) {
        throw completed(other);
      }
    }
    log(stop, "removed", label(stop), null);
    stop.markDeleted();
    stops.flush();
    int sequence = 1;
    for (ShipmentStop rest : stops.findByShipmentIdOrderBySequenceNo(shipment.getId())) {
      rest.moveTo(sequence++);
    }
    audit.record(AuditEvent.SHIPMENT_STOP_DELETED, shipment.getNumber(), stop.getName());
    routes.rederive(shipment, null);
  }

  /**
   * Yeni sıra seferin tüm etkin duraklarını bir kez içermeli (400 {@code STOP_ORDER_INVALID});
   * tamamlanan/atlanan durak yerinde kalır.
   */
  @Transactional
  public List<ShipmentStop> reorder(UUID shipmentId, List<UUID> order) {
    Shipment shipment = shipments.lock(shipmentId);
    requireStructural(shipment);
    List<ShipmentStop> current = stops.findByShipmentIdOrderBySequenceNo(shipmentId);
    Set<UUID> ids = new HashSet<>(order);
    Set<UUID> existing = new HashSet<>(current.stream().map(ShipmentStop::getId).toList());
    if (ids.size() != order.size() || !ids.equals(existing)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "STOP_ORDER_INVALID",
          "Yeni sıra seferin tüm duraklarını birer kez içermelidir.");
    }
    Map<UUID, ShipmentStop> byId =
        current.stream()
            .collect(java.util.stream.Collectors.toMap(ShipmentStop::getId, stop -> stop));
    for (int i = 0; i < order.size(); i++) {
      ShipmentStop stop = byId.get(order.get(i));
      if (stop.getStatus().isFinal() && stop.getSequenceNo() != i + 1) {
        throw completed(stop);
      }
    }
    for (int i = 0; i < order.size(); i++) {
      ShipmentStop stop = byId.get(order.get(i));
      log(stop, "sequenceNo", stop.getSequenceNo(), i + 1);
      stop.moveTo(i + 1);
    }
    routes.rederive(shipment, null);
    return stops.findByShipmentIdOrderBySequenceNo(shipmentId);
  }

  /**
   * Durak durumu: PENDING → ARRIVED/COMPLETED/SKIPPED, ARRIVED → COMPLETED/SKIPPED (aksi 422 {@code
   * STOP_STATUS_INVALID}); yalnız planlı, yüklenmiş ve yoldaki seferde (422 {@code
   * STOP_STATUS_NOT_ALLOWED}).
   */
  @Transactional
  public ShipmentStop changeStatus(UUID stopId, StopStatus target, Instant at) {
    ShipmentStop stop = find(stopId);
    Shipment shipment = shipments.lock(stop.getShipmentId());
    if (!STATUS_OPEN.contains(shipment.getStatus())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "STOP_STATUS_NOT_ALLOWED",
          "Durak durumu yalnız planlı, yüklenmiş ya da yoldaki seferde güncellenir.");
    }
    if (!NEXT.getOrDefault(stop.getStatus(), Set.of()).contains(target)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "STOP_STATUS_INVALID",
          "Durak " + stop.getStatus() + " durumundan " + target + " durumuna geçemez.");
    }
    log(stop, "status", stop.getStatus(), target);
    stop.changeStatus(target, at == null ? Instant.now() : at);
    return stop;
  }

  /**
   * Şoförün geri aldığı varış (sofor.md SFR-012): yalnız ulaşılmış durak bekliyor durumuna döner;
   * başka durumdaki durak değişmez (ofis bu arada ilerletmiş olabilir).
   */
  @Transactional
  public void revertArrival(UUID stopId) {
    ShipmentStop stop = find(stopId);
    if (stop.getStatus() != StopStatus.ARRIVED) {
      return;
    }
    log(stop, "status", stop.getStatus(), StopStatus.PENDING);
    stop.revertArrival();
  }

  private static void applyCharge(ShipmentStop stop, Shipment shipment, StopRequest request) {
    TripCharges.applyCharge(
        stop,
        shipment.getCurrency(),
        request.chargeAmount(),
        request.chargeCurrency(),
        request.chargeDescription());
  }

  private ShipmentStop find(UUID stopId) {
    return stops
        .findById(stopId)
        .orElseThrow(
            () ->
                new BusinessException(HttpStatus.NOT_FOUND, "STOP_NOT_FOUND", "Durak bulunamadı."));
  }

  private static void requireStructural(Shipment shipment) {
    if (ShipmentTransitions.editLevel(shipment.getStatus()) != EditLevel.FULL) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "FIELD_NOT_EDITABLE",
          "Seferin bu durumunda değiştirilemeyen alan: stops",
          List.of("field=stops"));
    }
  }

  private static void requireOpen(ShipmentStop stop) {
    if (stop.getStatus().isFinal()) {
      throw completed(stop);
    }
  }

  private static BusinessException completed(ShipmentStop stop) {
    return new BusinessException(
        HttpStatus.UNPROCESSABLE_ENTITY,
        "STOP_COMPLETED",
        "Tamamlanan ya da atlanan durak değiştirilemez: " + stop.getName());
  }

  private void log(ShipmentStop stop, String field, Object before, Object after) {
    changeLog.record(
        stop.getShipmentId(), ChangeEntity.STOP, stop.getId(), field, before, after, null);
  }

  private static String label(ShipmentStop stop) {
    String place =
        stop.getCity() == null ? stop.getName() : stop.getName() + " / " + stop.getCity();
    return stop.getSequenceNo() + ". " + stop.getKind() + " " + place;
  }
}
