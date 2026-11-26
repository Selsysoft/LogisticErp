package org.ece.blackrose.personnel.salary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

class SalaryDefinitionServiceTest {

  private static final LocalDate JAN = LocalDate.of(2026, 1, 1);
  private static final LocalDate MAR = LocalDate.of(2026, 3, 1);

  @Test
  void overlapTreatsNullEndAsOpen() {
    assertThat(SalaryDefinitionService.overlaps(JAN, null, MAR, null)).isTrue();
    assertThat(SalaryDefinitionService.overlaps(JAN, MAR.minusDays(1), MAR, null)).isFalse();
    assertThat(SalaryDefinitionService.overlaps(MAR, null, JAN, MAR.minusDays(1))).isFalse();
    assertThat(SalaryDefinitionService.overlaps(JAN, MAR, MAR, null)).isTrue();
    assertThat(SalaryDefinitionService.overlaps(MAR, MAR, JAN, MAR)).isTrue();
  }

  @Test
  void auditDetailsMaskAmounts() {
    SalaryDefinition def =
        new SalaryDefinition(
            UUID.randomUUID(),
            UUID.randomUUID(),
            new BigDecimal("31234.56"),
            new BigDecimal("9876.54"),
            "TRY",
            JAN,
            null);
    String details = SalaryDefinitionService.auditDetails(def);
    assertThat(details)
        .contains("official: ***")
        .contains("cash: ***")
        .contains("validFrom=2026-01-01")
        .contains("validTo=-")
        .doesNotContain("31234")
        .doesNotContain("9876");
    def.closeAt(MAR);
    assertThat(SalaryDefinitionService.auditDetails(def)).contains("validTo=2026-03-01");
  }

  @Test
  void orderByUsesWhitelist() {
    assertThat(SalaryDefinitionService.orderBy(Sort.unsorted())).isEqualTo("p.full_name asc");
    assertThat(SalaryDefinitionService.orderBy(null)).isEqualTo("p.full_name asc");
    assertThat(SalaryDefinitionService.orderBy(Sort.by(Sort.Order.desc("validFrom"))))
        .isEqualTo("s.valid_from desc");
    assertThatThrownBy(() -> SalaryDefinitionService.orderBy(Sort.by("officialNet")))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("sıralanamaz");
  }
}
