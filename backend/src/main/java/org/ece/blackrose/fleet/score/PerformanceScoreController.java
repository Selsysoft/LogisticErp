package org.ece.blackrose.fleet.score;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.ConditionRequest;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.ConditionResponse;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.RecalculationResponse;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.SaveThresholdsRequest;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.SaveWeightsRequest;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.ScoreResponse;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.ThresholdsResponse;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.WeightResponse;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Sürücü ve araç performans puanı, ağırlık ve eşik ayarı, araç fiziki durumu (P10-B6, D-27). */
@RestController
@RequestMapping("/api/v1/fleet")
public class PerformanceScoreController {

  private static final String VIEW = "hasAuthority('FLEET_VIEW')";
  private static final String EDIT = "hasAuthority('FLEET_EDIT')";

  /** Kiracı geneli ayar ve toplu hesaplama LIMITED kullanıcıya kapalı (R-SEC ORTA-3). */
  private static final String SETTINGS = "FLEET_SETTINGS";

  private final PerformanceScoreService scores;
  private final BranchScopeService scope;

  public PerformanceScoreController(PerformanceScoreService scores, BranchScopeService scope) {
    this.scores = scores;
    this.scope = scope;
  }

  @GetMapping("/drivers/{id}/score")
  @PreAuthorize(VIEW)
  ScoreResponse driverScore(@PathVariable UUID id) {
    return scores.driverScore(id);
  }

  @GetMapping("/vehicles/{id}/score")
  @PreAuthorize(VIEW)
  ScoreResponse vehicleScore(@PathVariable UUID id) {
    return scores.vehicleScore(id);
  }

  @PutMapping("/vehicles/{id}/condition")
  @PreAuthorize(EDIT)
  ConditionResponse rateCondition(
      @PathVariable UUID id, @Valid @RequestBody ConditionRequest request) {
    return scores.rateCondition(id, request);
  }

  @GetMapping("/performance-score/weights")
  @PreAuthorize(VIEW)
  List<WeightResponse> weights() {
    return scores.weights();
  }

  /** Firma ayarı: yönetici (filo düzenleme) izni; kayıttan sonra puanlar yeniden hesaplanır. */
  @PutMapping("/performance-score/weights")
  @PreAuthorize(EDIT)
  List<WeightResponse> saveWeights(@Valid @RequestBody SaveWeightsRequest request) {
    scope.requireAll(SETTINGS);
    return scores.saveWeights(request);
  }

  @GetMapping("/performance-score/thresholds")
  @PreAuthorize(VIEW)
  ThresholdsResponse thresholds() {
    return scores.thresholds();
  }

  /**
   * Firma ayarı (D-27): yazma izni ağırlıktakiyle aynı; kayıttan sonra puanlar yeniden hesaplanır.
   */
  @PutMapping("/performance-score/thresholds")
  @PreAuthorize(EDIT)
  ThresholdsResponse saveThresholds(@Valid @RequestBody SaveThresholdsRequest request) {
    scope.requireAll(SETTINGS);
    return scores.saveThresholds(request);
  }

  @PostMapping("/performance-score/recalculate")
  @PreAuthorize(EDIT)
  RecalculationResponse recalculate() {
    scope.requireAll(SETTINGS);
    return scores.recalculateAll();
  }
}
