package org.ece.blackrose.common.changelog;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class FieldSnapshotTest {

  @Test
  void formatsValuesLikeShipmentChangeLog() {
    assertThat(FieldSnapshot.format(null)).isNull();
    assertThat(FieldSnapshot.format("  ")).isNull();
    assertThat(FieldSnapshot.format(new BigDecimal("12.500"))).isEqualTo("12.5");
    assertThat(FieldSnapshot.format(LocalDate.of(2026, 11, 26))).isEqualTo("2026-11-26");
    assertThat(FieldSnapshot.format("x".repeat(1500))).hasSize(1000);
  }

  @Test
  void keepsSensitivityPerField() {
    FieldSnapshot snapshot =
        FieldSnapshot.create().put("a", 1).personal("b", "gizli").financial("c", BigDecimal.TEN);
    assertThat(snapshot.entries().get("a").sensitivity()).isEqualTo(Sensitivity.NORMAL);
    assertThat(snapshot.entries().get("b").sensitivity()).isEqualTo(Sensitivity.PERSONAL);
    assertThat(snapshot.entries().get("c").sensitivity()).isEqualTo(Sensitivity.FINANCIAL);
    assertThat(snapshot.entries().get("c").text()).isEqualTo("10");
  }
}
