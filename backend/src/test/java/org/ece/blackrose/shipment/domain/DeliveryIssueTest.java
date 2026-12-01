package org.ece.blackrose.shipment.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.ece.blackrose.shipment.domain.ShipmentTypes.DeliveryIssue;
import org.ece.blackrose.shipment.web.ShipmentDtos.SavePodRequest;
import org.junit.jupiter.api.Test;

/**
 * P3 K6: teslim sorunu eksik miktar ve hasar işaretinden türetilir; sürücü kaydı bilgiyi silmez.
 */
class DeliveryIssueTest {

  @Test
  void issueIsDerivedFromMissingQuantityAndDamageFlag() {
    assertThat(DeliveryIssue.of(null, false)).isEqualTo(DeliveryIssue.NONE);
    assertThat(DeliveryIssue.of(BigDecimal.ZERO, false)).isEqualTo(DeliveryIssue.NONE);
    assertThat(DeliveryIssue.of(new BigDecimal("0.001"), false)).isEqualTo(DeliveryIssue.SHORT);
    assertThat(DeliveryIssue.of(null, true)).isEqualTo(DeliveryIssue.DAMAGED);
    assertThat(DeliveryIssue.of(BigDecimal.ONE, true)).isEqualTo(DeliveryIssue.SHORT_AND_DAMAGED);
  }

  @Test
  void driverStyleRequestKeepsOfficeEnteredIssue() {
    ProofOfDelivery pod = new ProofOfDelivery(UUID.randomUUID());
    Instant at = Instant.parse("2026-12-01T10:00:00Z");
    pod.update(
        new SavePodRequest(
            "Ofis",
            at,
            null,
            null,
            null,
            new BigDecimal("8"),
            new BigDecimal("2"),
            new BigDecimal("900"),
            true,
            "  ezik  "));
    assertThat(pod.getDeliveryIssue()).isEqualTo(DeliveryIssue.SHORT_AND_DAMAGED);
    assertThat(pod.getDamageNote()).isEqualTo("ezik");

    pod.update(new SavePodRequest("Sürücü", at, null, null, "not"));

    assertThat(pod.getRecipientName()).isEqualTo("Sürücü");
    assertThat(pod.getDeliveredQuantity()).isEqualByComparingTo("8");
    assertThat(pod.getMissingQuantity()).isEqualByComparingTo("2");
    assertThat(pod.getDeliveredWeightKg()).isEqualByComparingTo("900");
    assertThat(pod.isDamaged()).isTrue();

    pod.update(new SavePodRequest("Ofis", at, null, null, null, null, null, null, false, " "));
    assertThat(pod.getDeliveryIssue()).isEqualTo(DeliveryIssue.NONE);
    assertThat(pod.getDamageNote()).isNull();
    assertThat(pod.getMissingQuantity()).isNull();
  }
}
