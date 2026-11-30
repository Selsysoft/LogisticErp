package org.ece.blackrose.fleet.score;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.fleet.score.ScoreTypes.ScoreComponent;

/**
 * Performans puanının saf hesabı (P10-B6). Her bileşen 0–100 alt puan üretir; verisi olmayan
 * bileşenin alt puanı boştur ve ağırlığı veri olan bileşenlere oranla dağıtılır. Toplam puan
 * ağırlıklı ortalamadır; hiçbir bileşende veri yoksa (ya da ağırlıkların toplamı sıfırsa) puan
 * boştur. Eşikler firma ayarıdır ({@link ScoreThresholds}, D-27).
 */
public final class PerformanceScoreCalculator {

  static final String NO_DATA = "veri yok";

  private static final BigDecimal HUNDRED = new BigDecimal("100");
  private static final BigDecimal TEN_THOUSAND = new BigDecimal("10000");
  private static final int SCALE = 1;

  private PerformanceScoreCalculator() {}

  /** Bir bileşenin ham değeri (gösterim metni) ve alt puanı; alt puan boşsa veri yoktur. */
  @Schema(name = "ScoreCalculatorPart")
  public record Part(ScoreComponent component, String raw, BigDecimal subScore) {
    public Part {
      if (subScore != null && raw == null) {
        throw new IllegalArgumentException("Verisi olan bileşenin ham değeri yazılır.");
      }
    }
  }

  /** Döküm satırı: ayardaki ağırlık ve veri olmayanlar çıkarıldıktan sonraki etkin ağırlık (%). */
  @Schema(name = "ScoreCalculatorLine")
  public record Line(
      ScoreComponent component,
      String raw,
      BigDecimal subScore,
      int weight,
      BigDecimal effectiveWeight) {}

  @Schema(name = "ScoreCalculatorResult")
  public record Result(BigDecimal score, List<Line> lines) {}

  public static Result combine(List<Part> parts, Map<ScoreComponent, Integer> weights) {
    int total = 0;
    for (Part part : parts) {
      if (part.subScore() != null) {
        total += weights.getOrDefault(part.component(), 0);
      }
    }
    List<Line> lines = new ArrayList<>();
    BigDecimal sum = BigDecimal.ZERO;
    for (Part part : parts) {
      int weight = weights.getOrDefault(part.component(), 0);
      BigDecimal effective = BigDecimal.ZERO;
      if (part.subScore() != null && total > 0) {
        effective =
            BigDecimal.valueOf(weight)
                .multiply(HUNDRED)
                .divide(BigDecimal.valueOf(total), SCALE, RoundingMode.HALF_UP);
        sum = sum.add(part.subScore().multiply(BigDecimal.valueOf(weight)));
      }
      lines.add(
          new Line(
              part.component(),
              part.subScore() == null ? NO_DATA : part.raw(),
              part.subScore(),
              weight,
              effective));
    }
    BigDecimal score =
        total == 0 ? null : sum.divide(BigDecimal.valueOf(total), SCALE, RoundingMode.HALF_UP);
    return new Result(score, List.copyOf(lines));
  }

  // --- sürücü

  /**
   * Sürücü puanı: dönemde hiç seferi olmayan sürücü ölçülemez (belge/olay bileşenleri "sorunsuz"
   * görünür ama etkinlik yoktur); döküm gösterilir, toplam puan boştur — öneride en sona düşer.
   */
  public static Result driver(List<Part> parts, Map<ScoreComponent, Integer> weights, int trips) {
    Result result = combine(parts, weights);
    return trips == 0 ? new Result(null, result.lines()) : result;
  }

  /** Zamanında teslim yüzdesi; ölçülebilir teslim yoksa veri yok. */
  public static BigDecimal onTime(int measured, int onTime) {
    return measured == 0 ? null : percent(onTime, measured);
  }

  /** Sefer sayısı; eşikteki sefer hedefi ve üstü tam puan. Sefersiz sürücü sıfır alır. */
  public static BigDecimal tripCount(int trips, ScoreThresholds thresholds) {
    return clamp(percent(trips, thresholds.tripTarget()));
  }

  /** Uzun yol/uluslararası seferlerin payı; sefer yoksa veri yok. */
  public static BigDecimal longHaul(int trips, int longHaul) {
    return trips == 0 ? null : percent(longHaul, trips);
  }

  /** 100 − ret yüzdesi; karara bağlanmış masraf yoksa veri yok. */
  public static BigDecimal expenseRejection(int decided, int rejected) {
    return decided == 0 ? null : HUNDRED.subtract(percent(rejected, decided));
  }

  /** Süresi geçmiş ya da eksik zorunlu belge başına eşikteki belge cezası düşer. */
  public static BigDecimal documents(int issues, ScoreThresholds thresholds) {
    return clamp(BigDecimal.valueOf(100L - (long) thresholds.documentPenalty() * issues));
  }

  /** Dönemdeki ceza/hasar olayı başına eşikteki olay cezası düşer. */
  public static BigDecimal incidents(int count, ScoreThresholds thresholds) {
    return clamp(BigDecimal.valueOf(100L - (long) thresholds.incidentPenalty() * count));
  }

  // --- araç

  /** Model yılından yaş; 0 yaş tam puan, eşikteki yaş ve üstü sıfır. */
  public static BigDecimal age(Integer modelYear, int currentYear, ScoreThresholds thresholds) {
    if (modelYear == null) {
      return null;
    }
    int years = Math.max(0, currentYear - modelYear);
    return clamp(HUNDRED.subtract(percent(years, thresholds.ageZeroYears())));
  }

  /** Elle değerlendirme 1–5: 1 = 0, 5 = 100. */
  public static BigDecimal condition(Integer rating) {
    return rating == null ? null : BigDecimal.valueOf((rating - 1) * 25L).setScale(SCALE);
  }

  /**
   * Aynı türdeki araçların ortalamasına göre fazla tüketim cezalandırılır; azı tam puan. Eşikteki
   * yüzde kadar fazla tüketim sıfırdır (varsayılan %40: her %1 fazla 2,5 puan).
   */
  public static BigDecimal fuelDeviation(
      BigDecimal litersPer100Km, BigDecimal average, ScoreThresholds thresholds) {
    if (litersPer100Km == null || average == null || average.signum() == 0) {
      return null;
    }
    BigDecimal deviation =
        litersPer100Km
            .subtract(average)
            .divide(average, 6, RoundingMode.HALF_UP)
            .max(BigDecimal.ZERO);
    BigDecimal penalty =
        deviation
            .multiply(TEN_THOUSAND)
            .divide(BigDecimal.valueOf(thresholds.fuelZeroPercent()), 6, RoundingMode.HALF_UP);
    return clamp(HUNDRED.subtract(penalty));
  }

  /** Onarım/bakım/lastik gideri (TL) ÷ seferlerdeki km; km yoksa veri yok. */
  public static BigDecimal repairCost(BigDecimal tl, BigDecimal km, ScoreThresholds thresholds) {
    if (km == null || km.signum() <= 0) {
      return null;
    }
    BigDecimal perKm = tl.divide(km, 6, RoundingMode.HALF_UP);
    return clamp(
        HUNDRED.subtract(
            perKm
                .multiply(HUNDRED)
                .divide(thresholds.repairZeroTlPerKm(), 6, RoundingMode.HALF_UP)));
  }

  private static BigDecimal percent(long part, long whole) {
    return BigDecimal.valueOf(part)
        .multiply(HUNDRED)
        .divide(BigDecimal.valueOf(whole), SCALE, RoundingMode.HALF_UP);
  }

  private static BigDecimal clamp(BigDecimal value) {
    return value.max(BigDecimal.ZERO).min(HUNDRED).setScale(SCALE, RoundingMode.HALF_UP);
  }
}
