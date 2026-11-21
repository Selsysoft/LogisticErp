package org.ece.blackrose.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ListFiltersTest {

  @Test
  void emptyOrMissingListMeansAllWithPlaceholder() {
    assertThat(ListFilters.all(null)).isTrue();
    assertThat(ListFilters.all(List.of())).isTrue();
    assertThat(ListFilters.all(List.of("a"))).isFalse();
    assertThat(ListFilters.orPlaceholder(null, "x")).containsExactly("x");
    assertThat(ListFilters.orPlaceholder(List.of("a", "b"), "x")).containsExactly("a", "b");
  }

  @Test
  void missingDateBoundsBecomeSentinels() {
    LocalDate day = LocalDate.of(2026, 11, 21);
    assertThat(ListFilters.fromOrMin(null)).isEqualTo(ListFilters.MIN_DATE);
    assertThat(ListFilters.toOrMax(null)).isEqualTo(ListFilters.MAX_DATE);
    assertThat(ListFilters.fromOrMin(day)).isEqualTo(day);
    assertThat(ListFilters.toOrMax(day)).isEqualTo(day);
  }

  @Test
  void likeTermIsLowerCasedTrimmedAndEscaped() {
    assertThat(ListFilters.likeTerm(null)).isEmpty();
    assertThat(ListFilters.likeTerm("  ")).isEmpty();
    assertThat(ListFilters.likeTerm(" ABC ")).isEqualTo("%abc%");
    String backslash = String.valueOf((char) 92);
    assertThat(ListFilters.likeTerm("a%b_c" + backslash))
        .isEqualTo("%a" + backslash + "%b" + backslash + "_c" + backslash + backslash + "%");
  }
}
