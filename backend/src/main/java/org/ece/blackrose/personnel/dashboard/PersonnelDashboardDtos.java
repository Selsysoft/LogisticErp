package org.ece.blackrose.personnel.dashboard;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Personel panosu yanıtı (P11-B3, 9.24). */
public final class PersonnelDashboardDtos {

  private PersonnelDashboardDtos() {}

  /** Para birimi başına toplam. */
  @Schema(name = "PersonnelDashboardMoney")
  public record MoneyTotal(String currency, BigDecimal amount) {}

  /** Son kayıtlı maaş ödemesi. */
  @Schema(name = "PersonnelDashboardLastPayment")
  public record LastPayment(
      String personnelName, LocalDate paymentDate, BigDecimal amount, String currency) {}

  /**
   * Sayılar yalnız görünür iş yerlerinin personelidir. {@code active} durumu ACTIVE olanlar; {@code
   * onLeave} bugün onaylı izni olan aktif sürücüler; {@code onTrip} yüklü/yolda seferde etabı olan
   * aktif sürücüler; {@code available} = aktif − (izinde ∪ seferde). Mali alanlar ({@code
   * openAdvance}, {@code openDebt}, {@code lastPayment}) PAYROLL_VIEW yoksa null; izin varsa ve
   * veri yoksa boş liste / null son ödeme.
   */
  @Schema(name = "PersonnelDashboardResponse")
  public record PersonnelDashboardResponse(
      LocalDate asOf,
      long active,
      long left,
      long onLeave,
      long onTrip,
      long available,
      List<MoneyTotal> openAdvance,
      List<MoneyTotal> openDebt,
      LastPayment lastPayment) {}
}
