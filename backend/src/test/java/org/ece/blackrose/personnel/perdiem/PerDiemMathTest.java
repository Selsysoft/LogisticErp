package org.ece.blackrose.personnel.perdiem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.personnel.perdiem.PerDiemMath.DateRange;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.TariffKind;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.TariffScope;
import org.junit.jupiter.api.Test;

class PerDiemMathTest {

  private static final LocalDate D1 = LocalDate.of(2026, 11, 1);

  @Test
  void gunSayisiTakvimGunuKapsayiciVeEtaplarBirlesir() {
    assertThat(PerDiemMath.days(List.of(new DateRange(D1, D1.plusDays(4))))).isEqualTo(5);
    // Çakışan etaplar aynı günü iki kez saymaz; aynı gün yükleme-teslim 1 gün.
    assertThat(
            PerDiemMath.days(
                List.of(
                    new DateRange(D1, D1.plusDays(2)),
                    new DateRange(D1.plusDays(2), D1.plusDays(3)),
                    new DateRange(D1.plusDays(10), D1.plusDays(10)))))
        .isEqualTo(5);
    // Eksik ya da ters tarih sayılmaz.
    assertThat(
            PerDiemMath.days(
                List.of(
                    new DateRange(null, D1),
                    new DateRange(D1, null),
                    new DateRange(D1.plusDays(3), D1))))
        .isZero();
    assertThat(PerDiemMath.days(List.of())).isZero();
  }

  @Test
  void kapsamCikisVarisUlkesiFarkliysaYurtDisi() {
    assertThat(PerDiemMath.scope("TR", "DE")).isEqualTo(TariffScope.ABROAD);
    assertThat(PerDiemMath.scope("tr", "TR")).isEqualTo(TariffScope.DOMESTIC);
    assertThat(PerDiemMath.scope(null, "DE")).isEqualTo(TariffScope.DOMESTIC);
    assertThat(PerDiemMath.scope("TR", " ")).isEqualTo(TariffScope.DOMESTIC);
  }

  @Test
  void oneriGunBasiCarpilirSeferBasiSabit() {
    assertThat(PerDiemMath.suggested(TariffKind.DAILY, new BigDecimal("50"), 5))
        .isEqualByComparingTo("250");
    assertThat(PerDiemMath.suggested(TariffKind.TRIP, new BigDecimal("1000"), 5))
        .isEqualByComparingTo("1000");
    assertThat(PerDiemMath.suggested(TariffKind.DAILY, new BigDecimal("50"), 0)).isNull();
    assertThat(PerDiemMath.suggested(TariffKind.TRIP, new BigDecimal("1000"), 0)).isNull();
  }

  @Test
  void varsayilanParaBirimi() {
    assertThat(PerDiemMath.defaultCurrency(TariffScope.ABROAD)).isEqualTo("USD");
    assertThat(PerDiemMath.defaultCurrency(TariffScope.DOMESTIC)).isEqualTo("TRY");
  }

  @Test
  void caprazKurAyniParadaGerekmezFarkliParadaZorunlu() {
    assertThat(PerDiemMath.convert(new BigDecimal("250"), "USD", "USD", null))
        .isEqualByComparingTo("250");
    assertThat(PerDiemMath.convert(new BigDecimal("250"), "USD", "TRY", new BigDecimal("40.1234")))
        .isEqualByComparingTo("10030.85");
    assertThatThrownBy(() -> PerDiemMath.convert(new BigDecimal("250"), "USD", "TRY", null))
        .isInstanceOf(BusinessException.class)
        .extracting("code")
        .isEqualTo("PER_DIEM_CROSS_RATE_REQUIRED");
  }
}
