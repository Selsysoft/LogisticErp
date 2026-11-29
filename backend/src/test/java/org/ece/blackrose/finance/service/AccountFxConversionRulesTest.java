package org.ece.blackrose.finance.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.junit.jupiter.api.Test;

class AccountFxConversionRulesTest {

  @Test
  void hedef_tutar_iki_haneye_yuvarlanir() {
    assertThat(
            AccountFxConversionService.targetAmount(new BigDecimal("1000"), new BigDecimal("34")))
        .isEqualByComparingTo("34000.00");
    assertThat(
            AccountFxConversionService.targetAmount(
                new BigDecimal("10.005"), new BigDecimal("1.5")))
        .isEqualByComparingTo("15.01");
  }

  @Test
  void borc_bakiyesi_alacakla_kapanir() {
    assertThat(AccountFxConversionService.closingDirection(new BigDecimal("5")))
        .isEqualTo(Direction.CREDIT);
    assertThat(AccountFxConversionService.closingDirection(new BigDecimal("-5")))
        .isEqualTo(Direction.DEBIT);
  }

  @Test
  void karsi_bacak_kuru_tl_karsiligindan() {
    assertThat(
            AccountFxConversionService.counterRate(new BigDecimal("7200"), new BigDecimal("220")))
        .isEqualByComparingTo("32.727273");
  }
}
