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
 * boştur.
 */
public final class PerformanceScoreCalculator {

  /** Altı ayda tam puan için sefer sayısı (ayda ~5 sefer). */
  static final int TRIP_TARGET = 30;

  /** Belge sorunu başına düşülen puan. */
  static final int DOCUMENT_PENALTY = 25;

  /** Ceza/hasar olayı başına düşülen puan. */
  static final int INCIDENT_PENALTY = 20;

  /** Bu yaşta ve üstünde araç yaşı alt puanı sıfırdır. */
  static final int AGE_ZERO_YEARS = 15;

  /** Ortalamanın üstündeki her %1 tüketim 2,5 puan düşürür (%40 fazla = 0). */
  static final BigDecimal FUEL_PENALTY = new BigDecimal("250");

  /** Bu TL/km onarım giderinde ve üstünde alt puan sıfırdır. */
  static final BigDecimal REPAIR_ZERO_TL_PER_KM = new BigDecimal("3");

  static final String NO_DATA = "veri yok";

  private static final BigDecimal HUNDRED = new BigDecimal("100");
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

  /** Sefer sayısı; {@link #TRIP_TARGET} ve üstü tam puan. Sefersiz sürücü sıfır alır. */
  public static BigDecimal tripCount(int trips) {
    return clamp(percent(trips, TRIP_TARGET));
  }

  /** Uzun yol/uluslararası seferlerin payı; sefer yoksa veri yok. */
  public static BigDecimal longHaul(int trips, int longHaul) {
    return trips == 0 ? null : percent(longHaul, trips);
  }

  /** 100 − ret yüzdesi; karara bağlanmış masraf yoksa veri yok. */
  public static BigDecimal expenseRejection(int decided, int rejected) {
    return decided == 0 ? null : HUNDRED.subtract(percent(rejected, decided));
  }

  /** Süresi geçmiş ya da eksik zorunlu belge başına {@link #DOCUMENT_PENALTY} puan düşer. */
  public static BigDecimal documents(int issues) {
    return clamp(BigDecimal.valueOf(100L - (long) DOCUMENT_PENALTY * issues));
  }

  /** Dönemdeki ceza/hasar olayı başına {@link #INCIDENT_PENALTY} puan düşer. */
  public static BigDecimal incidents(int count) {
    return clamp(BigDecimal.valueOf(100L - (long) INCIDENT_PENALTY * count));
  }

  // --- araç

  /** Model yılından yaş; 0 yaş tam puan, {@link #AGE_ZERO_YEARS} yaş sıfır. */
  public static BigDecimal age(Integer modelYear, int currentYear) {
    if (modelYear == null) {
      return null;
    }
    int years = Math.max(0, currentYear - modelYear);
    return clamp(HUNDRED.subtract(percent(years, AGE_ZERO_YEARS)));
  }

  /** Elle değerlendirme 1–5: 1 = 0, 5 = 100. */
  public static BigDecimal condition(Integer rating) {
    return rating == null ? null : BigDecimal.valueOf((rating - 1) * 25L).setScale(SCALE);
  }

  /** Aynı türdeki araçların ortalamasına göre fazla tüketim cezalandırılır; azı tam puan. */
  public static BigDecimal fuelDeviation(BigDecimal litersPer100Km, BigDecimal average) {
    if (litersPer100Km == null || average == null || average.signum() == 0) {
      return null;
    }
    BigDecimal deviation =
        litersPer100Km
            .subtract(average)
            .divide(average, 6, RoundingMode.HALF_UP)
            .max(BigDecimal.ZERO);
    return clamp(HUNDRED.subtract(deviation.multiply(FUEL_PENALTY)));
  }

  /** Onarım/bakım/lastik gideri (TL) ÷ seferlerdeki km; km yoksa veri yok. */
  public static BigDecimal repairCost(BigDecimal tl, BigDecimal km) {
    if (km == null || km.signum() <= 0) {
      return null;
    }
    BigDecimal perKm = tl.divide(km, 6, RoundingMode.HALF_UP);
    return clamp(
        HUNDRED.subtract(
            perKm.multiply(HUNDRED).divide(REPAIR_ZERO_TL_PER_KM, 6, RoundingMode.HALF_UP)));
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
