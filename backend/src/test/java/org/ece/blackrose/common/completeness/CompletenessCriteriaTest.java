package org.ece.blackrose.common.completeness;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.ece.blackrose.common.completeness.CompletenessTypes.Severity;
import org.ece.blackrose.common.completeness.CompletenessTypes.Status;
import org.ece.blackrose.common.completeness.CompletenessTypes.Subject;
import org.junit.jupiter.api.Test;

/** P5-B5: kural kaydı ve liste süzgecinin ürettiği sabit SQL parçaları. */
class CompletenessCriteriaTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 11, 22);
  private static final CompletenessRule POD = CompletenessRules.byCode("POD_MISSING").orElseThrow();
  private static final CompletenessRule KM = CompletenessRules.byCode("KM_MISSING").orElseThrow();
  private static final CompletenessRule FIXED =
      CompletenessRules.byCode("FIXED_DRIVER_MISSING").orElseThrow();

  @Test
  void registryHasUniqueCodesPerSubjectAliasAndNoUserInput() {
    Set<String> codes = new HashSet<>();
    for (CompletenessRule rule : CompletenessRules.ALL) {
      assertThat(codes.add(rule.code())).as(rule.code()).isTrue();
      assertThat(rule.code()).matches("^[A-Z0-9_]{1,60}$");
      assertThat(rule.label()).isNotBlank();
      assertThat(rule.defaultEnabled()).isTrue();
      // Koşul yalnız kendi takma adını ve cr_ önekli iç takma adları kullanır; tek parametre bugün.
      assertThat(rule.condition()).contains(rule.subject().alias() + ".");
      assertThat(rule.condition().replace(":" + CompletenessRule.TODAY_PARAM, ""))
          .doesNotContain(":");
      assertThat(rule.sql()).startsWith("((" + rule.subject().base() + ") and (");
    }
    for (Subject subject : Subject.values()) {
      assertThat(CompletenessRules.of(subject)).as(subject.name()).isNotEmpty();
      assertThat(subject.table()).isNotBlank();
      assertThat(subject.nameExpression()).contains(subject.alias() + ".");
    }
    assertThat(Subject.VEHICLE.branchOptional()).isTrue();
    assertThat(Subject.SHIPMENT.branchColumn()).isEqualTo("s.branch_id");
    assertThat(CompletenessRules.byCode(null)).isEmpty();
    assertThat(CompletenessRules.byCode("NOPE")).isEmpty();
    assertThat(CompletenessRules.byCode("VEHICLE_DOCUMENT_MISSING").orElseThrow().severity())
        .isEqualTo(Severity.CRITICAL);
    assertThat(FIXED.usesToday()).isTrue();
    assertThat(POD.usesToday()).isFalse();
  }

  @Test
  void noneHasNoClausesAndFalseAnyMissing() {
    CompletenessCriteria none = CompletenessCriteria.none();
    assertThat(none.statusClause()).isNull();
    assertThat(none.codesClause()).isNull();
    assertThat(none.anyMissing()).isEqualTo("(false)");
    assertThat(none.codeFacetConditions()).isEmpty();
    assertThat(none.labels()).isEmpty();
    assertThat(new CompletenessCriteria(null, null, null, null).enabled()).isEmpty();
  }

  @Test
  void statusAndCodeClausesComeFromEnabledRulesOnly() {
    CompletenessCriteria missing =
        new CompletenessCriteria(List.of(POD, KM), Status.MISSING, Set.of("POD_MISSING"), TODAY);
    assertThat(missing.statusClause()).isEqualTo("(" + POD.sql() + " or " + KM.sql() + ")");
    assertThat(missing.codesClause()).isEqualTo("(" + POD.sql() + ")");
    assertThat(missing.statusFacetConditions())
        .containsEntry("MISSING", missing.anyMissing())
        .containsEntry("COMPLETE", "not " + missing.anyMissing());
    assertThat(missing.codeFacetConditions().keySet()).containsExactly("POD_MISSING", "KM_MISSING");
    assertThat(missing.labels()).containsEntry("POD_MISSING", "Teslim belgesi yok");

    CompletenessCriteria complete =
        new CompletenessCriteria(List.of(KM), Status.COMPLETE, Set.of("POD_MISSING"), TODAY);
    assertThat(complete.statusClause()).isEqualTo("not (" + KM.sql() + ")");
    // Kapalı kural seçilirse hiçbir kayıt tutmaz.
    assertThat(complete.codesClause()).isEqualTo("(false)");
    assertThatThrownBy(() -> complete.codes().add("X"))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void paramsOnlyWhenTodayIsUsed() {
    CompletenessCriteria criteria =
        new CompletenessCriteria(List.of(FIXED), Status.MISSING, Set.of(), TODAY);
    assertThat(criteria.params(criteria.statusClause()))
        .containsEntry(CompletenessRule.TODAY_PARAM, TODAY);
    assertThat(criteria.params(POD.sql())).isEmpty();
    assertThat(criteria.params(null)).isEmpty();
  }
}
