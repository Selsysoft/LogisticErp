package org.ece.blackrose.shipment.service;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentStop;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ChangeEntity;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentStopRepository;
import org.ece.blackrose.shipment.web.ShipmentDtos.StopChargeRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.WaitingRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bekleme ve durak masrafı girişi (P9-B2). Fatura kesilene kadar (faturalanmış, kapanmış ya da
 * iptal edilmiş seferde 422 {@code CHARGE_NOT_EDITABLE}) her durumda değişir: bekleme çoğu zaman
 * teslimden sonra bilinir. İş yeri kapsamı sefer kilidinde; değişiklik günlüğüne yalnız mali
 * olmayan değer (saat, masraf açıklaması) yazılır: günlük {@code FINANCIAL_VIEW}'siz de okunur.
 * Cari ya da kasa hareketi yazılmaz: tutar faturayla cariye geçer.
 */
@Service
public class TripChargeService {

  private static final Set<ShipmentStatus> LOCKED =
      EnumSet.of(ShipmentStatus.INVOICED, ShipmentStatus.CLOSED, ShipmentStatus.CANCELLED);

  private final ShipmentService shipments;
  private final ShipmentStopRepository stops;
  private final ShipmentChangeLogService changeLog;
  private final ShipmentViews views;

  public TripChargeService(
      ShipmentService shipments,
      ShipmentStopRepository stops,
      ShipmentChangeLogService changeLog,
      ShipmentViews views) {
    this.shipments = shipments;
    this.stops = stops;
    this.changeLog = changeLog;
    this.views = views;
  }

  @Transactional
  public Shipment changeWaiting(UUID shipmentId, WaitingRequest request) {
    BigDecimal hours = request.hours();
    BigDecimal rate = request.hourlyRate();
    if ((hours == null) != (rate == null)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "WAITING_INCOMPLETE",
          "Bekleme saati ve saat ücreti birlikte girilir.");
    }
    Shipment shipment = shipments.lock(shipmentId);
    requireEditable(shipment);
    if (hours != null && waitingPriced(shipment)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "WAITING_ALREADY_PRICED",
          "Bekleme ücreti tarifeyle navlun fiyatına girdi; ayrıca bekleme kalemi girilemez.");
    }
    BigDecimal before = shipment.getWaitingHours();
    shipment.changeWaiting(hours, rate);
    changeLog.record(
        shipment.getId(),
        ChangeEntity.SHIPMENT,
        shipment.getId(),
        "waitingHours",
        before,
        hours,
        null);
    return shipment;
  }

  @Transactional
  public ShipmentStop changeCharge(UUID stopId, StopChargeRequest request) {
    ShipmentStop stop =
        stops
            .findById(stopId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "STOP_NOT_FOUND", "Durak bulunamadı."));
    Shipment shipment = shipments.lock(stop.getShipmentId());
    requireEditable(shipment);
    String before = chargeText(stop);
    TripCharges.applyCharge(
        stop, shipment.getCurrency(), request.amount(), request.currency(), request.description());
    changeLog.record(
        shipment.getId(),
        ChangeEntity.STOP,
        stop.getId(),
        "charge",
        before,
        chargeText(stop),
        null);
    return stop;
  }

  /**
   * Bekleme tarife/sözleşme saat ücretiyle navlun fiyatına girmiş mi (WAITING bileşeni). Öyleyse
   * saat × ücret kalemi aynı beklemeyi ikinci kez alacağa yazar; tek kaynak fiyattır.
   */
  private boolean waitingPriced(Shipment shipment) {
    if (shipment.getBreakdown() == null) {
      return false;
    }
    var components = views.readBreakdown(shipment.getBreakdown()).components();
    return components != null
        && components.stream()
            .anyMatch(
                component ->
                    "WAITING".equals(component.code())
                        && component.amount() != null
                        && component.amount().signum() > 0);
  }

  private static void requireEditable(Shipment shipment) {
    if (LOCKED.contains(shipment.getStatus())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "CHARGE_NOT_EDITABLE",
          "Faturalanmış, kapanmış ya da iptal edilmiş seferde bekleme ve durak masrafı değişmez.");
    }
  }

  /** Tutar yazılmaz; masraf varsa açıklaması (yoksa "Masraf"). */
  private static String chargeText(ShipmentStop stop) {
    if (stop.getCharge() == null) {
      return null;
    }
    return stop.getChargeDescription() == null ? "Masraf" : stop.getChargeDescription();
  }
}
