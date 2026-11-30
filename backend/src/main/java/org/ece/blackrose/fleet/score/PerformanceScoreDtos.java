package org.ece.blackrose.fleet.score;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.fleet.score.ScoreTypes.ScoreComponent;
import org.ece.blackrose.fleet.score.ScoreTypes.ScoreSubject;

/** Performans puanı sözleşmesi (P10-B6). */
public final class PerformanceScoreDtos {

  private PerformanceScoreDtos() {}

  /**
   * Bileşen dökümü satırı: ham değer (gösterim metni; verisi yoksa "veri yok"), alt puan (0–100,
   * veri yoksa boş), ayardaki ağırlık ve veri olmayanlar çıkarıldıktan sonraki etkin ağırlık (%).
   */
  @Schema(name = "ScoreComponentResponse")
  public record ComponentResponse(
      ScoreComponent component,
      String label,
      String rawValue,
      BigDecimal subScore,
      int weight,
      BigDecimal effectiveWeight,
      boolean noData) {}

  /** Puan ve dökümü; dönem son 6 aydır. Puan her istekte güncel veriyle hesaplanır. */
  @Schema(name = "PerformanceScoreResponse")
  public record ScoreResponse(
      ScoreSubject subjectType,
      UUID subjectId,
      String name,
      BigDecimal score,
      LocalDate periodFrom,
      LocalDate periodTo,
      List<ComponentResponse> components) {}

  @Schema(name = "ScoreWeightResponse")
  public record WeightResponse(
      ScoreComponent component, ScoreSubject subjectType, String label, int weight) {}

  @Schema(name = "ScoreWeightItem")
  public record WeightItem(@NotNull ScoreComponent component, @Min(0) @Max(100) int weight) {}

  /** Verilen bileşenlerin ağırlığı yazılır; verilmeyenler korunur. */
  @Schema(name = "SaveScoreWeightsRequest")
  public record SaveWeightsRequest(@NotEmpty List<@Valid @NotNull WeightItem> weights) {}

  @Schema(name = "ScoreRecalculationResponse")
  public record RecalculationResponse(int drivers, int vehicles) {}

  /** Araç kartı fiziki durum değerlendirmesi (1–5) ve tarihi; ikisi boşsa değerlendirme silinir. */
  @Schema(name = "VehicleConditionRequest")
  public record ConditionRequest(@Min(1) @Max(5) Integer rating, LocalDate ratedOn) {}

  @Schema(name = "VehicleConditionResponse")
  public record ConditionResponse(UUID vehicleId, Integer rating, LocalDate ratedOn) {}
}
