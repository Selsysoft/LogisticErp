package org.ece.blackrose.personnel.installment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.personnel.installment.InstallmentMath.InstallmentRow;
import org.ece.blackrose.personnel.installment.InstallmentMath.State;
import org.junit.jupiter.api.Test;

class InstallmentMathTest {

  private static final YearMonth JAN = YearMonth.of(2026, 1);

  @Test
  void esitBolmeKurusFarkiniSonTaksiteKoyar() {
    assertThat(InstallmentMath.split(new BigDecimal("5000"), 3))
        .containsExactly(
            new BigDecimal("1666.66"), new BigDecimal("1666.66"), new BigDecimal("1666.68"));
    assertThat(InstallmentMath.split(new BigDecimal("800"), 1))
        .containsExactly(new BigDecimal("800.00"));
  }

  @Test
  void cokKucukTutarTaksitSayisindanAzKurustaReddedilir() {
    assertThatThrownBy(() -> InstallmentMath.split(new BigDecimal("0.02"), 3))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("taksit");
  }

  @Test
  void elleTutarlarToplamaEsitOlmali() {
    assertThat(
            InstallmentMath.amounts(
                new BigDecimal("3000"), 2, List.of(new BigDecimal("1000"), new BigDecimal("2000"))))
        .containsExactly(new BigDecimal("1000"), new BigDecimal("2000"));
    assertThatThrownBy(
            () ->
                InstallmentMath.amounts(new BigDecimal("3000"), 2, List.of(new BigDecimal("1000"))))
        .isInstanceOf(BusinessException.class)
        .extracting("code")
        .isEqualTo("INSTALLMENT_COUNT_MISMATCH");
    assertThatThrownBy(
            () ->
                InstallmentMath.amounts(
                    new BigDecimal("3000"),
                    2,
                    List.of(new BigDecimal("1000"), new BigDecimal("1000"))))
        .extracting("code")
        .isEqualTo("INSTALLMENT_TOTAL_MISMATCH");
    assertThatThrownBy(
            () ->
                InstallmentMath.amounts(
                    new BigDecimal("3000"), 2, List.of(new BigDecimal("3000"), BigDecimal.ZERO)))
        .extracting("code")
        .isEqualTo("INSTALLMENT_AMOUNT_INVALID");
  }

  @Test
  void vadesiGelenTutarMahsupDusulerekHesaplanir() {
    List<InstallmentRow> rows =
        List.of(
            new InstallmentRow(JAN, new BigDecimal("1000")),
            new InstallmentRow(JAN.plusMonths(1), new BigDecimal("1000")),
            new InstallmentRow(JAN.plusMonths(2), new BigDecimal("1000")));
    assertThat(InstallmentMath.due(rows, JAN.minusMonths(1), BigDecimal.ZERO))
        .isEqualByComparingTo("0");
    assertThat(InstallmentMath.due(rows, JAN, BigDecimal.ZERO)).isEqualByComparingTo("1000");
    assertThat(InstallmentMath.due(rows, JAN.plusMonths(1), new BigDecimal("400")))
        .isEqualByComparingTo("1600");
    assertThat(InstallmentMath.due(rows, JAN, new BigDecimal("1500"))).isEqualByComparingTo("0");
  }

  @Test
  void taksitDurumuMahsupBirikimineGoreSiraylaKapanir() {
    List<InstallmentRow> rows =
        List.of(
            new InstallmentRow(JAN, new BigDecimal("1000")),
            new InstallmentRow(JAN.plusMonths(1), new BigDecimal("1000")),
            new InstallmentRow(JAN.plusMonths(2), new BigDecimal("1000")));
    assertThat(InstallmentMath.states(rows, new BigDecimal("1500")))
        .containsExactly(State.PAID, State.PARTIAL, State.OPEN);
    assertThat(InstallmentMath.covered(rows, new BigDecimal("1500")))
        .containsExactly(new BigDecimal("1000"), new BigDecimal("500"), BigDecimal.ZERO);
  }

  @Test
  void donemMetniDogrulanir() {
    assertThat(InstallmentMath.period("2026-03")).isEqualTo(YearMonth.of(2026, 3));
    assertThatThrownBy(() -> InstallmentMath.period("2026-3"))
        .extracting("code")
        .isEqualTo("PERIOD_INVALID");
    assertThatThrownBy(() -> InstallmentMath.period(null))
        .extracting("code")
        .isEqualTo("PERIOD_INVALID");
  }
}
