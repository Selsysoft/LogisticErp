package org.ece.blackrose.integration.tracking;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

/** DA-21c tahmini varış hesabının saf parçaları. */
class TrackingEtaServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");

  @Test
  void istanbulAnkaraKusUcusuYaklasik350Km() {
    double km = TrackingEtaService.haversineKm(41.0082, 28.9784, 39.9334, 32.8597);
    assertThat(km).isBetween(345.0, 355.0);
    assertThat(TrackingEtaService.haversineKm(40, 30, 40, 30)).isZero();
  }

  @Test
  void tahminKonumAnindanHesaplanirAmaSimdidenOnceOlmaz() {
    // 140 km / 70 km/sa = 2 sa; konum 30 dk önce → tahmin şimdi + 1,5 sa.
    Instant fresh = TrackingEtaService.estimate(NOW.minusSeconds(1800), 140, 70, NOW);
    assertThat(fresh).isEqualTo(NOW.plusSeconds(5400));
    // Konum 5 sa eski ve yol 2 sa: tahmin geçmişe düşmez.
    Instant stale = TrackingEtaService.estimate(NOW.minusSeconds(5 * 3600), 140, 70, NOW);
    assertThat(stale).isEqualTo(NOW);
  }
}
