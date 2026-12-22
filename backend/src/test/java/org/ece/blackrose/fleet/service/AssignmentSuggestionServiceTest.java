package org.ece.blackrose.fleet.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.ece.blackrose.fleet.domain.FleetTypes.OperationStatus;
import org.ece.blackrose.fleet.web.FleetDtos.VehicleOperationResponse;
import org.junit.jupiter.api.Test;

class AssignmentSuggestionServiceTest {

  @Test
  void cikisSehriEslesenAracOnceSiralanir() {
    VehicleOperationResponse mersin =
        new VehicleOperationResponse(
            OperationStatus.UNLOADED_AVAILABLE, "MERSİN (MİGROS)", null, null, null, null);
    VehicleOperationResponse bursa =
        new VehicleOperationResponse(
            OperationStatus.UNLOADED_AVAILABLE, "Bursa", null, null, null, null);
    VehicleOperationResponse yoldaMersin =
        new VehicleOperationResponse(
            OperationStatus.LOADED_EN_ROUTE, null, null, null, null, "Mersin");

    assertThat(AssignmentSuggestionService.originRank("Mersin", mersin)).isEqualTo(0);
    assertThat(AssignmentSuggestionService.originRank("mersin", yoldaMersin)).isEqualTo(0);
    assertThat(AssignmentSuggestionService.originRank("Mersin", bursa)).isEqualTo(1);
    assertThat(AssignmentSuggestionService.originRank(null, mersin)).isEqualTo(1);
    assertThat(AssignmentSuggestionService.originRank("   ", mersin)).isEqualTo(1);
  }
}
