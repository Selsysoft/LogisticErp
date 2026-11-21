package org.ece.blackrose.shipment.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopKind;
import org.ece.blackrose.shipment.service.StopRoutes.Place;
import org.ece.blackrose.shipment.service.StopRoutes.Route;
import org.junit.jupiter.api.Test;

class StopRoutesTest {

  @Test
  void originIsFirstPickupAndDestinationLastDelivery() {
    Route route =
        StopRoutes.derive(
            List.of(
                new Place(StopKind.PICKUP, "Gebze Fabrika", "Kocaeli"),
                new Place(StopKind.PICKUP, "Dilovası", "Kocaeli"),
                new Place(StopKind.DELIVERY, "Ankara Depo", "Ankara"),
                new Place(StopKind.DELIVERY, "Konya Bayi", "Konya")),
            "İstanbul",
            "Sivas");
    assertThat(route).isEqualTo(new Route("Kocaeli", "Konya"));
  }

  @Test
  void placeWithoutCityUsesNameTrimmedToColumnWidth() {
    String longName = "x".repeat(150);
    Route route =
        StopRoutes.derive(
            List.of(
                new Place(StopKind.PICKUP, "Gebze Fabrika", " "),
                new Place(StopKind.DELIVERY, longName, null)),
            "İstanbul",
            "Sivas");
    assertThat(route.origin()).isEqualTo("Gebze Fabrika");
    assertThat(route.destination()).hasSize(100);
  }

  @Test
  void missingKindKeepsCurrentValue() {
    Route onlyDeliveries =
        StopRoutes.derive(
            List.of(new Place(StopKind.DELIVERY, "Ankara Depo", "Ankara")), "İstanbul", "Sivas");
    assertThat(onlyDeliveries).isEqualTo(new Route("İstanbul", "Ankara"));
    assertThat(StopRoutes.derive(List.of(), "İstanbul", "Sivas"))
        .isEqualTo(new Route("İstanbul", "Sivas"));
  }
}
