package org.ece.blackrose.fleet.score;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/**
 * Performans puanı eşikleri (D-27, V88 {@code performance_score_threshold}); firma ayarıdır.
 *
 * @param tripTarget altı ayda tam puan için sefer sayısı
 * @param longHaulKm bu km ve üstündeki sefer uzun yol sayılır (ülke değişimi de sayılır)
 * @param documentPenalty süresi geçmiş ya da eksik zorunlu belge başına düşülen puan
 * @param incidentPenalty ceza/hasar olayı başına düşülen puan
 * @param ageZeroYears bu yaşta ve üstünde araç yaşı alt puanı sıfırdır
 * @param fuelZeroPercent tür ortalamasının bu yüzde üstündeki tüketimde yakıt alt puanı sıfırdır
 * @param repairZeroTlPerKm bu TL/km onarım giderinde ve üstünde alt puan sıfırdır
 */
@Schema(name = "ScoreThresholdValues")
public record ScoreThresholds(
    int tripTarget,
    int longHaulKm,
    int documentPenalty,
    int incidentPenalty,
    int ageZeroYears,
    int fuelZeroPercent,
    BigDecimal repairZeroTlPerKm) {

  /** Göçteki varsayılanlar (V85'teki eski sabitler). */
  public static final ScoreThresholds DEFAULTS =
      new ScoreThresholds(30, 500, 25, 20, 15, 40, new BigDecimal("3"));
}
