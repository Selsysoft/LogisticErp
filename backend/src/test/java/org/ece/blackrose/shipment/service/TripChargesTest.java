package org.ece.blackrose.shipment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentStop;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ChargeKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopKind;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentStopRepository;
import org.junit.jupiter.api.Test;

/** P9-B2: ek alacak hesabı (bekleme saat × ücret, durak masrafı, durak sınırı). */
class TripChargesTest {

  private static Shipment shipment(String hours, String rate) {
    Shipment shipment = mock(Shipment.class);
    when(shipment.getId()).thenReturn(UUID.randomUUID());
    when(shipment.getNumber()).thenReturn("SV-2026-000001");
    when(shipment.getCurrency()).thenReturn("TRY");
    when(shipment.getWaitingHours()).thenReturn(hours == null ? null : new BigDecimal(hours));
    when(shipment.getWaitingHourlyRate()).thenReturn(rate == null ? null : new BigDecimal(rate));
    return shipment;
  }

  private static ShipmentStop stop(UUID shipmentId, String name) {
    ShipmentStop stop = new ShipmentStop(shipmentId, 1);
    stop.apply(
        StopKind.DELIVERY,
        new ShipmentStop.Place(null, null, name, null, null, null, null, null, null, null),
        null,
        null,
        List.of());
    return stop;
  }

  @Test
  void beklemeSaatCarpiUcretIkiHaneyeYuvarlanir() {
    assertThat(TripCharges.waitingAmount(shipment("5", "400"))).isEqualByComparingTo("2000");
    assertThat(TripCharges.waitingAmount(shipment("1.25", "33.333"))).isEqualByComparingTo("41.67");
    assertThat(TripCharges.waitingAmount(shipment(null, null))).isNull();
    assertThat(TripCharges.waitingAmount(shipment("2", null))).isNull();
  }

  @Test
  void kalemlerBeklemeVeDurakMasrafi() {
    Shipment trip = shipment("5", "400");
    ShipmentStop charged = stop(trip.getId(), "Ankara Depo");
    TripCharges.applyCharge(charged, "TRY", new BigDecimal("150"), null, "  Hamaliye ");
    ShipmentStop blank = stop(trip.getId(), "Konya");
    TripCharges.applyCharge(blank, "TRY", new BigDecimal("50"), "TRY", "  ");
    ShipmentStop none = stop(trip.getId(), "Sivas");

    List<TripCharges.Charge> charges = TripCharges.of(trip, List.of(charged, blank, none));
    assertThat(charges)
        .extracting(TripCharges.Charge::kind)
        .containsExactly(ChargeKind.WAITING, ChargeKind.STOP_CHARGE, ChargeKind.STOP_CHARGE);
    assertThat(charges.get(0).description()).isEqualTo("Bekleme · SV-2026-000001 · 5 saat");
    assertThat(charges.get(1).description()).endsWith("Ankara Depo · Hamaliye");
    assertThat(charges.get(1).stopId()).isEqualTo(charged.getId());
    assertThat(charges.get(2).description()).endsWith("Konya");
    assertThat(blank.getChargeDescription()).isNull();
    assertThat(TripCharges.total(charges)).isEqualByComparingTo("2200");
    assertThat(TripCharges.stopTotal(charges)).isEqualByComparingTo("200");

    // Tutar boş: masraf (açıklama dahil) temizlenir.
    TripCharges.applyCharge(charged, "TRY", null, "TRY", "Hamaliye");
    assertThat(charged.getCharge()).isNull();
    assertThat(charged.getChargeDescription()).isNull();
  }

  @Test
  void uzunAciklamaKesilirFarkliParaBirimiReddedilir() {
    Shipment trip = shipment(null, null);
    ShipmentStop stop = stop(trip.getId(), "Depo");
    TripCharges.applyCharge(stop, "TRY", BigDecimal.TEN, null, "x".repeat(600));
    assertThat(TripCharges.of(trip, List.of(stop)).get(0).description()).hasSize(500);
    assertThat(stop.getCharge()).isEqualTo(new Money(BigDecimal.TEN, "TRY"));
    assertThatThrownBy(() -> TripCharges.applyCharge(stop, "TRY", BigDecimal.ONE, "EUR", null))
        .isInstanceOf(BusinessException.class)
        .hasFieldOrPropertyWithValue("code", "STOP_CHARGE_CURRENCY_MISMATCH");
  }

  @Test
  void enCokUcDurak() {
    TripCharges.requireStopLimit(TripCharges.MAX_STOPS);
    assertThatThrownBy(() -> TripCharges.requireStopLimit(4))
        .isInstanceOf(BusinessException.class)
        .hasFieldOrPropertyWithValue("code", "STOP_LIMIT_EXCEEDED");
  }

  @Test
  void topluOkumaDurakSuzgeci() {
    ShipmentStopRepository repository = mock(ShipmentStopRepository.class);
    TripCharges charges = new TripCharges(repository);
    assertThat(charges.of(List.of())).isEmpty();
    Shipment first = shipment("2", "100");
    Shipment second = shipment(null, null);
    ShipmentStop stop = stop(second.getId(), "Depo");
    TripCharges.applyCharge(stop, "TRY", BigDecimal.TEN, null, null);
    when(repository.findByShipmentIdInOrderBySequenceNo(List.of(first.getId(), second.getId())))
        .thenReturn(List.of(stop));
    when(repository.findByShipmentIdOrderBySequenceNo(first.getId())).thenReturn(List.of());
    Map<UUID, List<TripCharges.Charge>> result = charges.of(List.of(first, second));
    assertThat(TripCharges.total(result.get(first.getId()))).isEqualByComparingTo("200");
    assertThat(TripCharges.total(result.get(second.getId()))).isEqualByComparingTo("10");
    assertThat(charges.of(first)).hasSize(1);
  }
}
