package org.ece.blackrose.shipment.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.shipment.domain.ShipmentStop;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopStatus;
import org.ece.blackrose.shipment.web.ShipmentDtos.RouteSummary;
import org.junit.jupiter.api.Test;

class RouteSummaryTest {

  private static final UUID SHIPMENT = UUID.randomUUID();

  @Test
  void skippedStopIsNeitherPendingNorCompletedAndArrivedIsPending() {
    List<ShipmentStop> stops =
        List.of(
            stop(1, StopKind.PICKUP, StopStatus.COMPLETED),
            stop(2, StopKind.DELIVERY, StopStatus.SKIPPED),
            stop(3, StopKind.DELIVERY, StopStatus.ARRIVED),
            stop(4, StopKind.DELIVERY, StopStatus.COMPLETED));
    assertThat(ShipmentViews.routeSummary(stops)).isEqualTo(new RouteSummary(4, 2, 1, 3, 1));
    assertThat(ShipmentViews.routeSummary(List.of())).isEqualTo(new RouteSummary(0, 0, 0, 0, 0));
  }

  @Test
  void completingWithoutArrivalStampsBothTimes() {
    ShipmentStop stop = stop(1, StopKind.PICKUP, StopStatus.PENDING);
    Instant at = Instant.parse("2026-11-20T10:00:00Z");
    stop.changeStatus(StopStatus.COMPLETED, at);
    assertThat(stop.getArrivedAt()).isEqualTo(at);
    assertThat(stop.getCompletedAt()).isEqualTo(at);
  }

  private static ShipmentStop stop(int sequence, StopKind kind, StopStatus status) {
    ShipmentStop stop = new ShipmentStop(SHIPMENT, sequence);
    stop.apply(
        kind,
        new ShipmentStop.Place(
            null, null, "Durak " + sequence, null, "İl", null, null, null, null, null),
        null,
        null,
        List.of());
    if (status != StopStatus.PENDING) {
      stop.changeStatus(status, Instant.now());
    }
    return stop;
  }
}
