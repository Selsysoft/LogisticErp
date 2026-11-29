package org.ece.blackrose.shipment.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentStop;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ChargeKind;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentStopRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Seferin navlun dışı ek alacakları (P9-B2, DA-1 1.17, R.15): bekleme (saat × saat ücreti) ve
 * duraklarda müşteriye yazılacak masraflar. Hepsi seferin para birimindedir ve KDV hariçtir. Saklı
 * toplam yoktur; her okumada sefer ve duraklardan hesaplanır. Sefer alacağı = navlun net + bu
 * kalemler; faturada (tek seferli ve toplu) her biri ayrı kalem olur, kârlılık gelirine girer.
 */
@Component
public class TripCharges {

  /** Bir seferin en çok durak sayısı (P9-B2). */
  public static final int MAX_STOPS = 3;

  private static final int SCALE = 2;
  private static final int DESCRIPTION_MAX = 500;

  /** Faturaya ayrı kalem olacak ek alacak; {@code stopId} yalnız durak masrafında dolu. */
  public record Charge(ChargeKind kind, UUID stopId, String description, BigDecimal amount) {}

  private final ShipmentStopRepository stops;

  public TripCharges(ShipmentStopRepository stops) {
    this.stops = stops;
  }

  /** Seferin ek alacak kalemleri (bekleme önce, sonra durak sırasıyla). */
  public List<Charge> of(Shipment shipment) {
    return of(shipment, stops.findByShipmentIdOrderBySequenceNo(shipment.getId()));
  }

  /** Seferler için ek alacak kalemleri; kalemi olmayan sefer haritada boş listeyle yer alır. */
  public Map<UUID, List<Charge>> of(Collection<Shipment> shipments) {
    Map<UUID, List<Charge>> result = new HashMap<>();
    if (shipments.isEmpty()) {
      return result;
    }
    Map<UUID, List<ShipmentStop>> byShipment =
        stops
            .findByShipmentIdInOrderBySequenceNo(shipments.stream().map(Shipment::getId).toList())
            .stream()
            .collect(Collectors.groupingBy(ShipmentStop::getShipmentId));
    for (Shipment shipment : shipments) {
      result.put(
          shipment.getId(), of(shipment, byShipment.getOrDefault(shipment.getId(), List.of())));
    }
    return result;
  }

  /** Verilen durak listesiyle seferin ek alacak kalemleri. */
  public static List<Charge> of(Shipment shipment, List<ShipmentStop> stopList) {
    List<Charge> result = new ArrayList<>();
    BigDecimal waiting = waitingAmount(shipment);
    if (waiting != null) {
      result.add(
          new Charge(
              ChargeKind.WAITING,
              null,
              // Ücret açıklamaya yazılmaz: açıklama FINANCIAL_VIEW'siz kullanıcıya da döner; ücret
              // yalnız (maskelenen) tutar alanlarındadır.
              truncate(
                  "Bekleme · "
                      + shipment.getNumber()
                      + " · "
                      + plain(shipment.getWaitingHours())
                      + " saat"),
              waiting));
    }
    for (ShipmentStop stop : stopList) {
      Money charge = stop.getCharge();
      if (charge != null) {
        String text = "Durak masrafı · " + shipment.getNumber() + " · " + stop.getName();
        if (stop.getChargeDescription() != null && !stop.getChargeDescription().isBlank()) {
          text = text + " · " + stop.getChargeDescription().strip();
        }
        result.add(
            new Charge(ChargeKind.STOP_CHARGE, stop.getId(), truncate(text), charge.amount()));
      }
    }
    return result;
  }

  /** Bekleme tutarı = saat × saat ücreti (2 hane); bekleme yoksa boş. */
  public static BigDecimal waitingAmount(Shipment shipment) {
    if (shipment.getWaitingHours() == null || shipment.getWaitingHourlyRate() == null) {
      return null;
    }
    return shipment
        .getWaitingHours()
        .multiply(shipment.getWaitingHourlyRate())
        .setScale(SCALE, RoundingMode.HALF_UP);
  }

  /** Kalemlerin toplamı (seferin para biriminde). */
  public static BigDecimal total(List<Charge> charges) {
    return charges.stream().map(Charge::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  /** Durak masraflarının toplamı. */
  public static BigDecimal stopTotal(List<Charge> charges) {
    return charges.stream()
        .filter(charge -> charge.kind() == ChargeKind.STOP_CHARGE)
        .map(Charge::amount)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  /**
   * Durak masrafını uygular: tutar boşsa temizler; para birimi boşsa seferinki, farklıysa 422
   * {@code STOP_CHARGE_CURRENCY_MISMATCH}.
   */
  public static void applyCharge(
      ShipmentStop stop,
      String shipmentCurrency,
      BigDecimal amount,
      String currency,
      String description) {
    if (amount == null) {
      stop.changeCharge(null, null);
      return;
    }
    String target = currency == null ? shipmentCurrency : currency;
    if (!shipmentCurrency.equals(target)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "STOP_CHARGE_CURRENCY_MISMATCH",
          "Durak masrafı seferin para biriminde (" + shipmentCurrency + ") olmalıdır.");
    }
    String text = description == null || description.isBlank() ? null : description.strip();
    stop.changeCharge(new Money(amount, target), text);
  }

  /** Seferde en çok {@link #MAX_STOPS} durak (422 {@code STOP_LIMIT_EXCEEDED}). */
  public static void requireStopLimit(int count) {
    if (count > MAX_STOPS) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "STOP_LIMIT_EXCEEDED",
          "Seferde en çok " + MAX_STOPS + " durak olabilir.");
    }
  }

  private static String plain(BigDecimal value) {
    return value.stripTrailingZeros().toPlainString();
  }

  private static String truncate(String text) {
    return text.length() > DESCRIPTION_MAX ? text.substring(0, DESCRIPTION_MAX) : text;
  }
}
