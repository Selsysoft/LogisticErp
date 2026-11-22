package org.ece.blackrose.common.completeness;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.ece.blackrose.common.completeness.CompletenessTypes.Status;

/**
 * Liste sorgusuna eklenen eksik süzgeci (P5-B5): etkin kurallar, "Durum" (eksik var / tam) ve
 * "Eksik türü" seçimi. Üretilen SQL yalnız kural kaydındaki sabit koşullardan kurulur; tarih
 * gereken koşul {@link CompletenessRule#TODAY_PARAM} bağlı parametresini kullanır ({@link
 * #params(String)}).
 */
@Schema(name = "CompletenessCriteria")
public record CompletenessCriteria(
    List<CompletenessRule> enabled, Status status, Set<String> codes, LocalDate today) {

  public CompletenessCriteria {
    enabled = enabled == null ? List.of() : List.copyOf(enabled);
    codes = codes == null ? Set.of() : Set.copyOf(codes);
  }

  /** Süzgeç yok, kural yok (eksik hesaplanmaz). */
  public static CompletenessCriteria none() {
    return new CompletenessCriteria(List.of(), null, Set.of(), null);
  }

  /** Etkin kurallardan herhangi biri tutuyor mu; kural yoksa {@code false}. */
  public String anyMissing() {
    return or(enabled);
  }

  /** "Durum" süzgecinin koşulu; süzgeç yoksa {@code null}. */
  public String statusClause() {
    if (status == null) {
      return null;
    }
    return status == Status.MISSING ? anyMissing() : "not " + anyMissing();
  }

  /** "Eksik türü" süzgecinin koşulu (seçili kodlardan biri, kapalı kural tutmaz); yoksa null. */
  public String codesClause() {
    if (codes.isEmpty()) {
      return null;
    }
    return or(enabled.stream().filter(rule -> codes.contains(rule.code())).toList());
  }

  /** "Durum" süzgeç adedi koşulları: değer → koşul. */
  public Map<String, String> statusFacetConditions() {
    Map<String, String> conditions = new LinkedHashMap<>();
    conditions.put(Status.MISSING.name(), anyMissing());
    conditions.put(Status.COMPLETE.name(), "not " + anyMissing());
    return conditions;
  }

  /** "Eksik türü" süzgeç adedi koşulları: etkin kural kodu → koşul (kayıt sırasıyla). */
  public Map<String, String> codeFacetConditions() {
    Map<String, String> conditions = new LinkedHashMap<>();
    enabled.forEach(rule -> conditions.put(rule.code(), rule.sql()));
    return conditions;
  }

  /** Kural kodu → Türkçe ad. */
  public Map<String, String> labels() {
    return enabled.stream()
        .collect(
            Collectors.toMap(
                CompletenessRule::code, CompletenessRule::label, (a, b) -> a, LinkedHashMap::new));
  }

  /** Verilen SQL parçasının gerektirdiği bağlı parametreler (yalnız kullanılan). */
  public Map<String, Object> params(String sql) {
    Map<String, Object> params = new LinkedHashMap<>();
    if (sql != null && sql.contains(":" + CompletenessRule.TODAY_PARAM)) {
      params.put(CompletenessRule.TODAY_PARAM, today);
    }
    return params;
  }

  private static String or(List<CompletenessRule> rules) {
    if (rules.isEmpty()) {
      return "(false)";
    }
    List<String> parts = new ArrayList<>();
    rules.forEach(rule -> parts.add(rule.sql()));
    return "(" + String.join(" or ", parts) + ")";
  }
}
