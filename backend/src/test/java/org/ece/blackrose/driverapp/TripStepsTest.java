package org.ece.blackrose.driverapp;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.driverapp.domain.DriverEvent.Kind;
import org.ece.blackrose.driverapp.service.TripSteps;
import org.ece.blackrose.driverapp.service.TripSteps.Phase;
import org.ece.blackrose.driverapp.service.TripSteps.StepEvent;
import org.ece.blackrose.driverapp.service.TripSteps.View;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.junit.jupiter.api.Test;

class TripStepsTest {

  private static final Instant T0 = Instant.parse("2026-12-19T08:00:00Z");
  private final List<StepEvent> events = new ArrayList<>();

  private StepEvent add(Kind kind, int minute) {
    StepEvent event = new StepEvent(UUID.randomUUID(), kind, null, T0.plusSeconds(minute * 60L));
    events.add(event);
    return event;
  }

  private View at(ShipmentStatus status, boolean pickupPending, int minute) {
    return TripSteps.view(status, events, pickupPending, T0.plusSeconds(minute * 60L));
  }

  @Test
  void stepsFollowTheFixedOrder() {
    assertThat(at(ShipmentStatus.PLANNED, true, 0).allowed()).containsExactly(Kind.ARRIVED_PICKUP);
    add(Kind.ARRIVED_PICKUP, 0);
    assertThat(at(ShipmentStatus.PLANNED, true, 1).allowed()).containsExactly(Kind.LOADED);
    add(Kind.LOADED, 1);
    assertThat(at(ShipmentStatus.LOADED, false, 2).allowed())
        .containsExactly(Kind.ARRIVED_DELIVERY);
    assertThat(at(ShipmentStatus.LOADED, true, 2).allowed())
        .containsExactly(Kind.ARRIVED_PICKUP, Kind.ARRIVED_DELIVERY);
    add(Kind.ARRIVED_DELIVERY, 2);
    assertThat(at(ShipmentStatus.IN_TRANSIT, false, 3).allowed()).containsExactly(Kind.DELIVERED);
    add(Kind.DELIVERED, 3);
    assertThat(at(ShipmentStatus.DELIVERED, false, 4).allowed()).containsExactly(Kind.FINISHED);
    add(Kind.FINISHED, 4);
    View done = at(ShipmentStatus.DELIVERED, false, 5);
    assertThat(done.phase()).isEqualTo(Phase.FINISHED);
    assertThat(done.allowed()).isEmpty();
  }

  @Test
  void officeProgressIsRespectedWithoutDriverEvents() {
    assertThat(at(ShipmentStatus.IN_TRANSIT, false, 0).allowed())
        .containsExactly(Kind.ARRIVED_DELIVERY);
    assertThat(at(ShipmentStatus.DELIVERED, false, 0).allowed()).containsExactly(Kind.FINISHED);
    assertThat(at(ShipmentStatus.CLOSED, false, 0).allowed()).isEmpty();
  }

  @Test
  void lastArrivalIsUndoableForTenMinutesAndCorrectionRestoresPreviousPhase() {
    add(Kind.ARRIVED_PICKUP, 0);
    add(Kind.LOADED, 1);
    StepEvent arrival = add(Kind.ARRIVED_DELIVERY, 2);
    View fresh = at(ShipmentStatus.LOADED, false, 11);
    assertThat(fresh.undoEventId()).isEqualTo(arrival.id());
    assertThat(fresh.undoUntil()).isEqualTo(T0.plusSeconds(12 * 60L));
    assertThat(at(ShipmentStatus.LOADED, false, 12).undoEventId()).isNull();

    events.add(
        new StepEvent(UUID.randomUUID(), Kind.CORRECTION, arrival.id(), T0.plusSeconds(600)));
    View back = at(ShipmentStatus.LOADED, false, 11);
    assertThat(back.phase()).isEqualTo(Phase.LOADED);
    assertThat(back.allowed()).containsExactly(Kind.ARRIVED_DELIVERY);
    // Yükleme tamamlandı sevkiyat durumunu değiştirdiği için şoför geri alamaz.
    assertThat(back.undoEventId()).isNull();
  }

  @Test
  void deliveredAndLoadedAreNeverUndoableByDriver() {
    add(Kind.ARRIVED_PICKUP, 0);
    add(Kind.LOADED, 1);
    assertThat(at(ShipmentStatus.LOADED, false, 2).undoEventId()).isNull();
    add(Kind.ARRIVED_DELIVERY, 2);
    add(Kind.DELIVERED, 3);
    assertThat(at(ShipmentStatus.DELIVERED, false, 4).undoEventId()).isNull();
  }
}
