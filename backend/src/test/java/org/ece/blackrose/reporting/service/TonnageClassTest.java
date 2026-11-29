package org.ece.blackrose.reporting.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** P9-B9 · tonaj sınıfı sınırları. */
class TonnageClassTest {

  @Test
  void classifiesByUpperBoundInclusive() {
    assertThat(ShipmentReportService.tonnageClass(null)).isEqualTo("Tonaj yok");
    assertThat(ShipmentReportService.tonnageClass(BigDecimal.ZERO)).isEqualTo("Tonaj yok");
    assertThat(ShipmentReportService.tonnageClass(new BigDecimal("5"))).isEqualTo("0-5 ton");
    assertThat(ShipmentReportService.tonnageClass(new BigDecimal("5.001"))).isEqualTo("5-10 ton");
    assertThat(ShipmentReportService.tonnageClass(BigDecimal.TEN)).isEqualTo("5-10 ton");
    assertThat(ShipmentReportService.tonnageClass(new BigDecimal("20"))).isEqualTo("10-20 ton");
    assertThat(ShipmentReportService.tonnageClass(new BigDecimal("24.5"))).isEqualTo("20+ ton");
  }
}
