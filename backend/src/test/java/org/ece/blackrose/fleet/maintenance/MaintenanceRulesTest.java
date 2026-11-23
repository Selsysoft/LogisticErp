package org.ece.blackrose.fleet.maintenance;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.MaintenanceState;
import org.junit.jupiter.api.Test;

class MaintenanceRulesTest {

  private static final LocalDate DAY = LocalDate.of(2026, 3, 10);

  private static BigDecimal km(String value) {
    return new BigDecimal(value);
  }

  @Test
  void garantiBossaServisTarihindenBirYil() {
    assertThat(MaintenanceRules.warrantyOrDefault(null, DAY)).isEqualTo(LocalDate.of(2027, 3, 10));
    assertThat(MaintenanceRules.warrantyOrDefault(LocalDate.of(2028, 1, 1), DAY))
        .isEqualTo(LocalDate.of(2028, 1, 1));
  }

  @Test
  void sonrakiBakimOncekiPlanlananAraliktanYoksaGerceklesenAraliktan() {
    // Önceki kaydın planı (100.000 → 110.000) varsa o aralık.
    assertThat(MaintenanceRules.suggestNextKm(km("110500"), km("100000"), km("110000")))
        .isEqualByComparingTo("120500");
    // Plan yoksa iki bakım arası gerçekleşen km.
    assertThat(MaintenanceRules.suggestNextKm(km("110500"), km("100000"), null))
        .isEqualByComparingTo("121000");
    // Önceki bakım yoksa ya da aralık sıfırsa öneri yok.
    assertThat(MaintenanceRules.suggestNextKm(km("110500"), null, null)).isNull();
    assertThat(MaintenanceRules.suggestNextKm(km("100000"), km("100000"), null)).isNull();
  }

  @Test
  void bakimDurumuKmVeGunEsikleri() {
    assertThat(MaintenanceRules.state(null, null, km("5"), DAY)).isEqualTo(MaintenanceState.NONE);
    assertThat(MaintenanceRules.state(km("120000"), null, km("118000"), DAY))
        .isEqualTo(MaintenanceState.OK);
    assertThat(MaintenanceRules.state(km("120000"), null, km("119000"), DAY))
        .isEqualTo(MaintenanceState.DUE_SOON);
    assertThat(MaintenanceRules.state(km("120000"), null, km("120000"), DAY))
        .isEqualTo(MaintenanceState.OVERDUE);
    assertThat(MaintenanceRules.state(km("120000"), null, null, DAY))
        .isEqualTo(MaintenanceState.OK);
    assertThat(MaintenanceRules.state(null, DAY.plusDays(16), null, DAY))
        .isEqualTo(MaintenanceState.OK);
    assertThat(MaintenanceRules.state(null, DAY.plusDays(15), null, DAY))
        .isEqualTo(MaintenanceState.DUE_SOON);
    assertThat(MaintenanceRules.state(null, DAY.minusDays(1), null, DAY))
        .isEqualTo(MaintenanceState.OVERDUE);
  }

  @Test
  void lastikKmSokmeYoksaGuncelKmdenEksiYok() {
    assertThat(MaintenanceRules.tyreKm(km("100000"), km("105000"), km("200000")))
        .isEqualByComparingTo("5000");
    assertThat(MaintenanceRules.tyreKm(km("100000"), null, km("103000")))
        .isEqualByComparingTo("3000");
    assertThat(MaintenanceRules.tyreKm(km("100000"), null, km("90000"))).isEqualByComparingTo("0");
    assertThat(MaintenanceRules.tyreKm(km("100000"), null, null)).isEqualByComparingTo("0");
  }

  @Test
  void durusSuresiDakika() {
    Instant start = Instant.parse("2026-03-10T08:00:00Z");
    assertThat(MaintenanceRules.minutes(start, start.plusSeconds(5400), start)).isEqualTo(90);
    assertThat(MaintenanceRules.minutes(start, null, start.plusSeconds(600))).isEqualTo(10);
    assertThat(MaintenanceRules.minutes(start, null, start.minusSeconds(60))).isZero();
  }
}
