package org.ece.blackrose.fleet.score;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.fleet.score.PerformanceScoreCalculator.Line;
import org.ece.blackrose.fleet.score.PerformanceScoreCalculator.Part;
import org.ece.blackrose.fleet.score.PerformanceScoreCalculator.Result;
import org.ece.blackrose.fleet.score.ScoreTypes.ScoreComponent;
import org.junit.jupiter.api.Test;

class PerformanceScoreCalculatorTest {

  private static final ScoreThresholds T = ScoreThresholds.DEFAULTS;

  private static BigDecimal d(String value) {
    return new BigDecimal(value);
  }

  @Test
  void driverSubScoresFollowTheKnownFormulas() {
    assertThat(PerformanceScoreCalculator.onTime(10, 8)).isEqualByComparingTo("80");
    assertThat(PerformanceScoreCalculator.onTime(0, 0)).isNull();
    assertThat(PerformanceScoreCalculator.tripCount(15, T)).isEqualByComparingTo("50");
    assertThat(PerformanceScoreCalculator.tripCount(45, T)).isEqualByComparingTo("100");
    assertThat(PerformanceScoreCalculator.tripCount(0, T)).isEqualByComparingTo("0");
    assertThat(PerformanceScoreCalculator.longHaul(4, 1)).isEqualByComparingTo("25");
    assertThat(PerformanceScoreCalculator.longHaul(0, 0)).isNull();
    assertThat(PerformanceScoreCalculator.expenseRejection(5, 1)).isEqualByComparingTo("80");
    assertThat(PerformanceScoreCalculator.expenseRejection(0, 0)).isNull();
    assertThat(PerformanceScoreCalculator.documents(0, T)).isEqualByComparingTo("100");
    assertThat(PerformanceScoreCalculator.documents(2, T)).isEqualByComparingTo("50");
    assertThat(PerformanceScoreCalculator.documents(9, T)).isEqualByComparingTo("0");
    assertThat(PerformanceScoreCalculator.incidents(1, T)).isEqualByComparingTo("80");
    assertThat(PerformanceScoreCalculator.incidents(7, T)).isEqualByComparingTo("0");
  }

  @Test
  void vehicleSubScoresFollowTheKnownFormulas() {
    assertThat(PerformanceScoreCalculator.age(2026, 2026, T)).isEqualByComparingTo("100");
    assertThat(PerformanceScoreCalculator.age(2020, 2026, T)).isEqualByComparingTo("60");
    assertThat(PerformanceScoreCalculator.age(1990, 2026, T)).isEqualByComparingTo("0");
    assertThat(PerformanceScoreCalculator.age(2030, 2026, T)).isEqualByComparingTo("100");
    assertThat(PerformanceScoreCalculator.age(null, 2026, T)).isNull();
    assertThat(PerformanceScoreCalculator.condition(4)).isEqualByComparingTo("75");
    assertThat(PerformanceScoreCalculator.condition(1)).isEqualByComparingTo("0");
    assertThat(PerformanceScoreCalculator.condition(null)).isNull();
    // %20 fazla tüketim: 100 - 0,2 x 250 = 50; ortalamanın altı tam puan.
    assertThat(PerformanceScoreCalculator.fuelDeviation(d("36"), d("30"), T))
        .isEqualByComparingTo("50");
    assertThat(PerformanceScoreCalculator.fuelDeviation(d("25"), d("30"), T))
        .isEqualByComparingTo("100");
    assertThat(PerformanceScoreCalculator.fuelDeviation(d("90"), d("30"), T))
        .isEqualByComparingTo("0");
    assertThat(PerformanceScoreCalculator.fuelDeviation(null, d("30"), T)).isNull();
    assertThat(PerformanceScoreCalculator.fuelDeviation(d("30"), null, T)).isNull();
    assertThat(PerformanceScoreCalculator.fuelDeviation(d("30"), BigDecimal.ZERO, T)).isNull();
    // 1,5 TL/km: 100 - 1,5 x 100/3 = 50.
    assertThat(PerformanceScoreCalculator.repairCost(d("1500"), d("1000"), T))
        .isEqualByComparingTo("50");
    assertThat(PerformanceScoreCalculator.repairCost(d("9000"), d("1000"), T))
        .isEqualByComparingTo("0");
    assertThat(PerformanceScoreCalculator.repairCost(BigDecimal.ZERO, d("1000"), T))
        .isEqualByComparingTo("100");
    assertThat(PerformanceScoreCalculator.repairCost(d("100"), BigDecimal.ZERO, T)).isNull();
    assertThat(PerformanceScoreCalculator.repairCost(d("100"), null, T)).isNull();
  }

  @Test
  void customThresholdsChangeTheSubScores() {
    ScoreThresholds custom = new ScoreThresholds(10, 300, 50, 10, 30, 80, new BigDecimal("6"));
    assertThat(PerformanceScoreCalculator.tripCount(5, custom)).isEqualByComparingTo("50");
    assertThat(PerformanceScoreCalculator.documents(1, custom)).isEqualByComparingTo("50");
    assertThat(PerformanceScoreCalculator.incidents(1, custom)).isEqualByComparingTo("90");
    assertThat(PerformanceScoreCalculator.age(2020, 2026, custom)).isEqualByComparingTo("80");
    // %20 fazla tüketim, sıfır eşiği %80: 100 - 20 x 100/80 = 75.
    assertThat(PerformanceScoreCalculator.fuelDeviation(d("36"), d("30"), custom))
        .isEqualByComparingTo("75");
    // 1,5 TL/km, sıfır eşiği 6 TL/km: 100 - 25 = 75.
    assertThat(PerformanceScoreCalculator.repairCost(d("1500"), d("1000"), custom))
        .isEqualByComparingTo("75");
  }

  @Test
  void defaultThresholdsMatchTheFormerConstants() {
    assertThat(ScoreThresholds.DEFAULTS)
        .isEqualTo(new ScoreThresholds(30, 500, 25, 20, 15, 40, new BigDecimal("3")));
  }

  @Test
  void missingComponentsAreNeutralAndTheirWeightIsRedistributed() {
    Map<ScoreComponent, Integer> weights = new EnumMap<>(ScoreComponent.class);
    weights.put(ScoreComponent.AGE, 20);
    weights.put(ScoreComponent.CONDITION, 20);
    weights.put(ScoreComponent.FUEL_DEVIATION, 60);
    List<Part> parts =
        List.of(
            new Part(ScoreComponent.AGE, "2020", d("60")),
            new Part(ScoreComponent.CONDITION, "4/5", d("100")),
            new Part(ScoreComponent.FUEL_DEVIATION, null, null));

    Result result = PerformanceScoreCalculator.combine(parts, weights);

    // Yakıt verisi yok: kalan 20 + 20 tam ağırlık sayılır, (60 + 100) / 2 = 80.
    assertThat(result.score()).isEqualByComparingTo("80");
    Line fuel = result.lines().get(2);
    assertThat(fuel.subScore()).isNull();
    assertThat(fuel.effectiveWeight()).isEqualByComparingTo("0");
    assertThat(fuel.raw()).isEqualTo("veri yok");
    assertThat(result.lines().get(0).effectiveWeight()).isEqualByComparingTo("50");
    assertThat(result.lines().get(0).weight()).isEqualTo(20);

    // Ağırlık değişince puan değişir.
    weights.put(ScoreComponent.CONDITION, 60);
    assertThat(PerformanceScoreCalculator.combine(parts, weights).score())
        .isEqualByComparingTo("90");
  }

  @Test
  void noDataOrZeroWeightGivesNoScore() {
    Map<ScoreComponent, Integer> weights = Map.of(ScoreComponent.AGE, 0);
    Result empty =
        PerformanceScoreCalculator.combine(
            List.of(new Part(ScoreComponent.AGE, "2020", d("60"))), weights);
    assertThat(empty.score()).isNull();
    Result none =
        PerformanceScoreCalculator.combine(
            List.of(new Part(ScoreComponent.CONDITION, null, null)), Map.of());
    assertThat(none.score()).isNull();
    assertThat(none.lines().get(0).weight()).isZero();
  }

  @Test
  void driverWithoutTripsHasNoTotalScoreSoItRanksBelowMeasuredDrivers() {
    Map<ScoreComponent, Integer> weights = new EnumMap<>(ScoreComponent.class);
    weights.put(ScoreComponent.ON_TIME, 25);
    weights.put(ScoreComponent.TRIP_COUNT, 10);
    weights.put(ScoreComponent.LONG_HAUL, 10);
    weights.put(ScoreComponent.DRIVER_DOCUMENTS, 15);
    weights.put(ScoreComponent.INCIDENTS, 20);
    // Sefersiz: belge ve olay "sorunsuz" görünse de ölçülebilir etkinlik yok → puan boş.
    Result idle =
        PerformanceScoreCalculator.driver(
            List.of(
                new Part(
                    ScoreComponent.TRIP_COUNT,
                    "0 sefer",
                    PerformanceScoreCalculator.tripCount(0, T)),
                new Part(ScoreComponent.DRIVER_DOCUMENTS, "sorun yok", d("100")),
                new Part(ScoreComponent.INCIDENTS, "0 ceza/hasar", d("100"))),
            weights,
            0);
    assertThat(idle.score()).isNull();
    assertThat(idle.lines()).hasSize(3);
    Result measured =
        PerformanceScoreCalculator.driver(
            List.of(
                new Part(ScoreComponent.ON_TIME, "15/30", d("50")),
                new Part(ScoreComponent.TRIP_COUNT, "30 sefer", d("100")),
                new Part(ScoreComponent.LONG_HAUL, "0/30", d("0")),
                new Part(ScoreComponent.DRIVER_DOCUMENTS, "sorun yok", d("100")),
                new Part(ScoreComponent.INCIDENTS, "0", d("100"))),
            weights,
            30);
    assertThat(measured.score()).isNotNull();
  }

  @Test
  void partRequiresRawWhenItHasData() {
    assertThatThrownBy(() -> new Part(ScoreComponent.AGE, null, d("10")))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
