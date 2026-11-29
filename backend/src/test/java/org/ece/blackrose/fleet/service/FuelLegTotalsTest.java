package org.ece.blackrose.fleet.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.fleet.service.FuelAllocationService.LegFuel;
import org.ece.blackrose.fleet.service.FuelAllocationService.Share;
import org.ece.blackrose.fleet.service.FuelAllocationService.Tank;
import org.ece.blackrose.fleet.service.VehicleExpenseTripLink.LegOdometer;
import org.junit.jupiter.api.Test;

/** P9-B9 · depo paylarının etap başına toplanması (sefer dışı pay hiçbir etaba yazılmaz). */
class FuelLegTotalsTest {

  private static LegOdometer leg(UUID id) {
    return new LegOdometer(
        id,
        UUID.randomUUID(),
        "S-1",
        UUID.randomUUID(),
        null,
        Instant.now(),
        BigDecimal.ZERO,
        BigDecimal.TEN);
  }

  private static Tank tank(Share... shares) {
    return new Tank(
        UUID.randomUUID(),
        LocalDate.of(2026, 1, 1),
        LocalDate.of(2026, 1, 5),
        BigDecimal.ZERO,
        new BigDecimal("1000"),
        new BigDecimal("300"),
        new BigDecimal("9000"),
        List.of(shares));
  }

  @Test
  void sumsSharesPerLegAcrossTanksAndSkipsNonTripShare() {
    UUID a = UUID.randomUUID();
    UUID b = UUID.randomUUID();
    Map<UUID, LegFuel> totals =
        FuelAllocationService.legTotals(
            List.of(
                tank(
                    new Share(leg(a), new BigDecimal("400"), new BigDecimal("120"), BigDecimal.ONE),
                    new Share(leg(b), new BigDecimal("500"), new BigDecimal("150"), BigDecimal.ONE),
                    new Share(null, new BigDecimal("100"), new BigDecimal("30"), BigDecimal.ONE)),
                tank(
                    new Share(
                        leg(a), new BigDecimal("100"), new BigDecimal("40"), BigDecimal.ONE))));
    assertThat(totals).hasSize(2);
    assertThat(totals.get(a).liters()).isEqualByComparingTo("160");
    assertThat(totals.get(a).km()).isEqualByComparingTo("500");
    assertThat(totals.get(b).liters()).isEqualByComparingTo("150");
  }

  @Test
  void emptyTanksGiveNoLegs() {
    assertThat(FuelAllocationService.legTotals(List.of())).isEmpty();
  }
}
