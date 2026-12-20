package org.ece.blackrose.driverapp.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import org.ece.blackrose.driverapp.chat.EmergencyLocation.Label;
import org.junit.jupiter.api.Test;

/**
 * Acil konum eşikleri (sofor.md SFR-042): ≤ 200 m ve ≤ 2 dk; dışı "yaklaşık", kuyruk "gecikmeli".
 */
class EmergencyRulesTest {

  private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");

  @Test
  void labelsFollowAccuracyAgeAndQueue() {
    assertThat(EmergencyService.label(BigDecimal.valueOf(200), NOW.minusSeconds(120), NOW, false))
        .isEqualTo(Label.NORMAL);
    assertThat(EmergencyService.label(BigDecimal.valueOf(201), NOW, NOW, false))
        .isEqualTo(Label.APPROXIMATE);
    assertThat(EmergencyService.label(BigDecimal.TEN, NOW.minusSeconds(121), NOW, false))
        .isEqualTo(Label.APPROXIMATE);
    assertThat(EmergencyService.label(null, NOW, NOW, false)).isEqualTo(Label.APPROXIMATE);
    assertThat(EmergencyService.label(BigDecimal.TEN, NOW, NOW, true)).isEqualTo(Label.DELAYED);
  }

  @Test
  void mapLinkPointsToOpenStreetMap() {
    assertThat(EmergencyService.mapLink(new BigDecimal("41.0082"), new BigDecimal("28.9784")))
        .isEqualTo(
            "https://www.openstreetmap.org/?mlat=41.008200&mlon=28.978400#map=16/41.008200/28.978400");
  }
}
