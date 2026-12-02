package org.ece.blackrose.personnel.installment;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.personnel.deduction.DeductionDtos.StandingDeductionResponse;
import org.ece.blackrose.personnel.installment.InstallmentMath.State;

/** Taksitli avans planı ve maaş ödemesi mahsup önerisi uçlarının istek/yanıtları (K9). */
public final class InstallmentDtos {

  private InstallmentDtos() {}

  private static final String PERIOD = "^\\d{4}-(0[1-9]|1[0-2])$";

  /**
   * Kalan (mahsup edilmemiş) tutarın planı: başlangıç dönemi ve taksit sayısı; {@code amounts}
   * verilirse sayısı {@code count}'a, toplamı kalan tutara eşit olmalıdır, verilmezse eşit bölünür.
   */
  @Schema(name = "InstallmentPlanRequest")
  public record InstallmentPlanRequest(
      @NotNull @Pattern(regexp = PERIOD) String startPeriod,
      @NotNull @Min(1) @Max(60) Integer count,
      @Size(max = 60) List<BigDecimal> amounts) {}

  /** Erken kapama: kalan tutarın tamamı verilen dönemde vadeli (boş = bu ay). */
  @Schema(name = "InstallmentCloseRequest")
  public record InstallmentCloseRequest(@Pattern(regexp = PERIOD) String period) {}

  @Schema(name = "InstallmentResponse")
  public record InstallmentResponse(
      int seqNo,
      String period,
      BigDecimal amount,
      BigDecimal covered,
      State state,
      boolean settled) {}

  /** Mali izni olmayana tutarlar boş döner. */
  @Schema(name = "InstallmentPlanResponse")
  public record InstallmentPlanResponse(
      UUID advanceId,
      String requestNo,
      BigDecimal amount,
      String currency,
      BigDecimal used,
      BigDecimal open,
      List<InstallmentResponse> installments) {}

  /**
   * Avans mahsup önerisi: planlı avansta yalnız vadesi gelen taksit ({@code suggested}), plansız
   * avansta öneri boştur (açık tutar elle girilir).
   */
  @Schema(name = "AdvanceOffsetHint")
  public record AdvanceOffsetHint(
      UUID advanceId,
      String requestNo,
      String currency,
      BigDecimal amount,
      BigDecimal open,
      boolean planned,
      BigDecimal suggested,
      String nextPeriod) {}

  @Schema(name = "PayrollOffsetHintsResponse")
  public record PayrollOffsetHintsResponse(
      String period,
      List<AdvanceOffsetHint> advances,
      List<StandingDeductionResponse> standingDeductions) {}
}
