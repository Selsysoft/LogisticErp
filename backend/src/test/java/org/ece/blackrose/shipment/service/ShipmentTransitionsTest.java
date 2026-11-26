package org.ece.blackrose.shipment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.shipment.domain.ShipmentTypes.EditLevel;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StepAction;
import org.ece.blackrose.shipment.service.ShipmentTransitions.Facts;
import org.ece.blackrose.shipment.web.ShipmentDtos.NextStep;
import org.junit.jupiter.api.Test;

/** DA-1 1.1/1.2: durum geçişlerinin tek kural tablosu ve duruma göre düzenleme düzeyi. */
class ShipmentTransitionsTest {

  private static final Facts NONE = new Facts(false, false, false, false);
  private static final Facts READY = new Facts(true, true, false, false);

  @Test
  void quotedShipmentOffersPlanningAsPrimaryStepWithReasonWhenLegsAreUnassigned() {
    List<NextStep> steps = ShipmentTransitions.nextSteps(ShipmentStatus.QUOTED, NONE);

    NextStep plan = step(steps, ShipmentStatus.PLANNED);
    assertThat(plan.primary()).isTrue();
    assertThat(plan.allowed()).isFalse();
    assertThat(plan.reasonCode()).isEqualTo("LEGS_NOT_ASSIGNED");
    assertThat(plan.reason()).isNotBlank();
    assertThat(plan.action()).isEqualTo(StepAction.STATUS);
    NextStep cancel = step(steps, ShipmentStatus.CANCELLED);
    assertThat(cancel.primary()).isFalse();
    assertThat(cancel.allowed()).isTrue();
    assertThat(cancel.reason()).isNull();
  }

  @Test
  void inTransitShipmentCanBeCancelledUnlessSubcontractCostIsPosted() {
    NextStep cancel =
        step(
            ShipmentTransitions.nextSteps(ShipmentStatus.IN_TRANSIT, READY),
            ShipmentStatus.CANCELLED);
    assertThat(cancel.allowed()).isTrue();

    NextStep blocked =
        step(
            ShipmentTransitions.nextSteps(
                ShipmentStatus.IN_TRANSIT, new Facts(true, true, true, false)),
            ShipmentStatus.CANCELLED);
    assertThat(blocked.allowed()).isFalse();
    assertThat(blocked.reasonCode()).isEqualTo("COST_POSTED");
  }

  @Test
  void onlyOnRoadCancelIsRefusedWhileAccountLinkedCostIsOpen() {
    Facts open = new Facts(true, true, false, true);
    NextStep blocked =
        step(
            ShipmentTransitions.nextSteps(ShipmentStatus.IN_TRANSIT, open),
            ShipmentStatus.CANCELLED);
    assertThat(blocked.allowed()).isFalse();
    assertThat(blocked.reasonCode()).isEqualTo("OPEN_COSTS_EXIST");
    // Planlı seferin açık (taşeron planı) gideri iptali engellemez; gider cariye hiç yazılmaz.
    assertThat(
            step(
                    ShipmentTransitions.nextSteps(ShipmentStatus.PLANNED, open),
                    ShipmentStatus.CANCELLED)
                .allowed())
        .isTrue();
  }

  @Test
  void deliveryNeedsProofOfDelivery() {
    NextStep deliver =
        step(
            ShipmentTransitions.nextSteps(
                ShipmentStatus.IN_TRANSIT, new Facts(true, false, false, false)),
            ShipmentStatus.DELIVERED);
    assertThat(deliver.primary()).isTrue();
    assertThat(deliver.allowed()).isFalse();
    assertThat(deliver.reasonCode()).isEqualTo("POD_REQUIRED");
  }

  @Test
  void invoiceAndCloseAreOperationStepsAndTerminalStatusesHaveNone() {
    NextStep invoice = ShipmentTransitions.nextSteps(ShipmentStatus.DELIVERED, READY).get(0);
    assertThat(invoice.target()).isEqualTo(ShipmentStatus.INVOICED);
    assertThat(invoice.action()).isEqualTo(StepAction.INVOICE);
    NextStep close = ShipmentTransitions.nextSteps(ShipmentStatus.INVOICED, READY).get(0);
    assertThat(close.action()).isEqualTo(StepAction.CLOSE);
    assertThat(ShipmentTransitions.nextSteps(ShipmentStatus.CLOSED, READY)).isEmpty();
    assertThat(ShipmentTransitions.nextSteps(ShipmentStatus.CANCELLED, READY)).isEmpty();
  }

  @Test
  void manualTransitionUsesSameTableAndRefusesOperationSteps() {
    assertThatCode(
            () ->
                ShipmentTransitions.requireManual(
                    ShipmentStatus.LOADED, ShipmentStatus.IN_TRANSIT, READY))
        .doesNotThrowAnyException();
    assertThatThrownBy(
            () ->
                ShipmentTransitions.requireManual(
                    ShipmentStatus.DELIVERED, ShipmentStatus.INVOICED, READY))
        .isInstanceOf(BusinessException.class)
        .extracting("code")
        .isEqualTo("SHIPMENT_INVALID_TRANSITION");
    assertThatThrownBy(
            () ->
                ShipmentTransitions.requireManual(
                    ShipmentStatus.QUOTED, ShipmentStatus.PLANNED, NONE))
        .extracting("code")
        .isEqualTo("LEGS_NOT_ASSIGNED");
    assertThatThrownBy(
            () ->
                ShipmentTransitions.requireManual(
                    ShipmentStatus.IN_TRANSIT,
                    ShipmentStatus.DELIVERED,
                    new Facts(true, false, false, false)))
        .extracting("code")
        .isEqualTo("POD_REQUIRED");
  }

  @Test
  void editLevelFollowsStatus() {
    assertThat(ShipmentTransitions.editLevel(ShipmentStatus.QUOTED)).isEqualTo(EditLevel.FULL);
    assertThat(ShipmentTransitions.editLevel(ShipmentStatus.PLANNED)).isEqualTo(EditLevel.FULL);
    assertThat(ShipmentTransitions.editLevel(ShipmentStatus.LOADED))
        .isEqualTo(EditLevel.RESTRICTED);
    assertThat(ShipmentTransitions.editLevel(ShipmentStatus.IN_TRANSIT))
        .isEqualTo(EditLevel.RESTRICTED);
    for (ShipmentStatus status :
        List.of(
            ShipmentStatus.DELIVERED,
            ShipmentStatus.INVOICED,
            ShipmentStatus.CLOSED,
            ShipmentStatus.CANCELLED)) {
      assertThat(ShipmentTransitions.editLevel(status)).isEqualTo(EditLevel.NOTES_ONLY);
    }
  }

  // --- P4-B1a (D-15): kısmi bedelle iptal

  @Test
  void cancelWithCostsIsOfferedFromPlannedToInTransitEvenWithCosts() {
    Facts costly = new Facts(true, false, true, true);
    for (ShipmentStatus status :
        List.of(ShipmentStatus.PLANNED, ShipmentStatus.LOADED, ShipmentStatus.IN_TRANSIT)) {
      List<NextStep> steps = ShipmentTransitions.nextSteps(status, costly);
      NextStep withCosts =
          steps.stream()
              .filter(step -> step.action() == StepAction.CANCEL_WITH_COSTS)
              .findFirst()
              .orElseThrow();
      assertThat(withCosts.target()).isEqualTo(ShipmentStatus.CANCELLED);
      assertThat(withCosts.primary()).isFalse();
      assertThat(withCosts.allowed()).isTrue();
      // Durum ucunun iptal satırı önce gelir (mevcut ekran ilk CANCELLED satırını alır).
      assertThat(step(steps, ShipmentStatus.CANCELLED).action()).isEqualTo(StepAction.STATUS);
      assertThatCode(() -> ShipmentTransitions.requireCancelWithCosts(status))
          .doesNotThrowAnyException();
    }
  }

  @Test
  void cancelWithCostsIsRefusedOnceDeliveredOrInvoiced() {
    for (ShipmentStatus status :
        List.of(
            ShipmentStatus.QUOTED,
            ShipmentStatus.DELIVERED,
            ShipmentStatus.INVOICED,
            ShipmentStatus.CLOSED)) {
      assertThat(ShipmentTransitions.nextSteps(status, READY))
          .noneMatch(step -> step.action() == StepAction.CANCEL_WITH_COSTS);
      assertThatThrownBy(() -> ShipmentTransitions.requireCancelWithCosts(status))
          .isInstanceOf(BusinessException.class)
          .extracting("code")
          .isEqualTo("SHIPMENT_INVALID_TRANSITION");
    }
  }

  @Test
  void closeNoteListsGapsWithoutBlockingAndStaysWithinColumnLimit() {
    assertThat(ShipmentTransitions.closeNote(null)).isNull();
    assertThat(ShipmentTransitions.closeNote(List.of())).isNull();
    assertThat(ShipmentTransitions.closeNote(List.of("Teslim belgesi yok", "Fatura belgesi yok")))
        .isEqualTo("Eksiklerle kapandı: Teslim belgesi yok; Fatura belgesi yok");
    assertThat(ShipmentTransitions.closeNote(List.of("x".repeat(600)))).hasSize(500);
  }

  @Test
  void perDiemOpensOnlyFromDeliveryOnwards() {
    assertThat(ShipmentTransitions.perDiemOpen(ShipmentStatus.DELIVERED)).isTrue();
    assertThat(ShipmentTransitions.perDiemOpen(ShipmentStatus.INVOICED)).isTrue();
    assertThat(ShipmentTransitions.perDiemOpen(ShipmentStatus.CLOSED)).isTrue();
    assertThat(ShipmentTransitions.perDiemOpen(ShipmentStatus.IN_TRANSIT)).isFalse();
    assertThat(ShipmentTransitions.perDiemOpen(ShipmentStatus.CANCELLED)).isFalse();
  }

  private static NextStep step(List<NextStep> steps, ShipmentStatus target) {
    return steps.stream().filter(step -> step.target() == target).findFirst().orElseThrow();
  }
}
