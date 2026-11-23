package org.ece.blackrose.fleet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.UUID;
import org.ece.blackrose.fleet.domain.FleetTypes.OperationStatus;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleKind;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleStatus;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleOperationOverride;
import org.ece.blackrose.fleet.service.VehicleTripFactsProvider.TripFacts;
import org.ece.blackrose.fleet.web.FleetDtos.VehicleOperationResponse;
import org.junit.jupiter.api.Test;

/** P6-B10: operasyon durumu türetme önceliği (saf kural). */
class VehicleOperationStatusDeriveTest {

  private static final Instant T0 = Instant.parse("2026-11-20T08:00:00Z");
  private static final Instant T1 = T0.plusSeconds(3600);

  private static Vehicle vehicle(VehicleKind kind, VehicleStatus status) {
    Vehicle v = mock(Vehicle.class);
    when(v.getKind()).thenReturn(kind);
    when(v.getStatus()).thenReturn(status);
    return v;
  }

  private static VehicleOperationOverride manual(OperationStatus status, String note, Instant at) {
    return new VehicleOperationOverride(UUID.randomUUID(), status, note, at);
  }

  private static VehicleOperationResponse derive(
      Vehicle v, TripFacts trip, VehicleOperationOverride manual) {
    return VehicleOperationStatusService.derive(v, trip, manual);
  }

  @Test
  void trailerHasNoStatus() {
    assertThat(derive(vehicle(VehicleKind.TRAILER, VehicleStatus.ACTIVE), null, null)).isNull();
  }

  @Test
  void onRoadWinsAndCarriesExpectedArrival() {
    TripFacts trip = new TripFacts(true, T1, "Ankara", T0, "İzmir");
    VehicleOperationResponse op =
        derive(
            vehicle(VehicleKind.TRUCK, VehicleStatus.MAINTENANCE),
            trip,
            manual(OperationStatus.AT_GARAGE, null, T1));
    assertThat(op.status()).isEqualTo(OperationStatus.LOADED_EN_ROUTE);
    assertThat(op.expectedAt()).isEqualTo(T1);
    assertThat(op.expectedPlace()).isEqualTo("Ankara");
  }

  @Test
  void maintenanceAndOutOfServiceComeFromVehicleStatus() {
    assertThat(derive(vehicle(VehicleKind.TRUCK, VehicleStatus.MAINTENANCE), null, null).status())
        .isEqualTo(OperationStatus.IN_MAINTENANCE);
    assertThat(
            derive(vehicle(VehicleKind.TRUCK, VehicleStatus.OUT_OF_SERVICE), null, null).status())
        .isEqualTo(OperationStatus.OUT_OF_SERVICE);
  }

  @Test
  void manualOverrideBeatsDeliveryOnlyWhenNewer() {
    Vehicle v = vehicle(VehicleKind.TRUCK, VehicleStatus.ACTIVE);
    TripFacts delivered = new TripFacts(false, null, null, T0, "İzmir");

    VehicleOperationResponse returning =
        derive(v, delivered, manual(OperationStatus.EMPTY_RETURN, "Bursa", T1));
    assertThat(returning.status()).isEqualTo(OperationStatus.EMPTY_RETURN);
    assertThat(returning.location()).isEqualTo("Bursa");
    assertThat(returning.since()).isEqualTo(T1);

    VehicleOperationResponse garage =
        derive(v, delivered, manual(OperationStatus.AT_GARAGE, "Gebze", T1));
    assertThat(garage.status()).isEqualTo(OperationStatus.AT_GARAGE);
    assertThat(garage.note()).isEqualTo("Gebze");
    assertThat(garage.location()).isNull();

    // Elle yazım son tesliminden eskiyse teslim kazanır.
    VehicleOperationResponse stale =
        derive(
            v,
            new TripFacts(false, null, null, T1, "İzmir"),
            manual(OperationStatus.EMPTY_RETURN, null, T0));
    assertThat(stale.status()).isEqualTo(OperationStatus.UNLOADED_AVAILABLE);
    assertThat(stale.location()).isEqualTo("İzmir");
    assertThat(stale.since()).isEqualTo(T1);
  }

  @Test
  void manualWithoutAnyTripIsHonoured() {
    VehicleOperationResponse op =
        derive(
            vehicle(VehicleKind.TRACTOR, VehicleStatus.ACTIVE),
            null,
            manual(OperationStatus.AT_GARAGE, null, T0));
    assertThat(op.status()).isEqualTo(OperationStatus.AT_GARAGE);
  }

  @Test
  void noTripsMeansAtGarage() {
    assertThat(derive(vehicle(VehicleKind.VAN, VehicleStatus.ACTIVE), null, null).status())
        .isEqualTo(OperationStatus.AT_GARAGE);
    assertThat(
            derive(
                    vehicle(VehicleKind.VAN, VehicleStatus.ACTIVE),
                    new TripFacts(false, null, null, null, null),
                    null)
                .status())
        .isEqualTo(OperationStatus.AT_GARAGE);
  }
}
