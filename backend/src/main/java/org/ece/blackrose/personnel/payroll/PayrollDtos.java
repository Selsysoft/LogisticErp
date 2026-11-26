package org.ece.blackrose.personnel.payroll;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.personnel.payroll.PayrollTypes.AccrualStatus;
import org.ece.blackrose.personnel.payroll.PayrollTypes.PartStatus;
import org.ece.blackrose.personnel.payroll.PayrollTypes.PayrollStatus;
import org.ece.blackrose.personnel.payroll.PayrollTypes.SalaryPart;
import org.ece.blackrose.personnel.payroll.PayrollTypes.SalaryPaymentStatus;

/**
 * Maaş hesapla, tahakkuk ve ödeme uçlarının istek ve yanıtları (P8-B2). Ekranda {@code OFFICIAL}
 * "Ana ödeme", {@code CASH} "Ek ödeme" adıyla gösterilir.
 */
public final class PayrollDtos {

  private PayrollDtos() {}

  /** Bir istekte en çok bu kadar personel hesaplanır. */
  public static final int ACCRUE_LIMIT = 500;

  static final String PERIOD_PATTERN = "^\\d{4}-(0[1-9]|1[0-2])$";

  /** "Maaş hesapla": dönem ve personeller. */
  @Schema(name = "PayrollAccrueRequest")
  public record AccrueRequest(
      @NotNull @Pattern(regexp = PERIOD_PATTERN) String period,
      @NotEmpty @Size(max = ACCRUE_LIMIT) List<@NotNull UUID> personnelIds) {}

  /** O ay için tutar değişimi: ters kayıt + yeni satır. */
  @Schema(name = "SalaryAccrualChangeRequest")
  public record AccrualChangeRequest(
      @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 2) BigDecimal amount) {}

  @Schema(name = "SalaryAccrualResponse")
  public record AccrualResponse(
      UUID id,
      UUID personnelId,
      String period,
      SalaryPart part,
      BigDecimal amount,
      String currency,
      AccrualStatus status) {}

  /** Avans mahsubu: yalnız Ek ödemeden; yeni defter satırı yazmaz. */
  @Schema(name = "SalaryAdvanceOffsetRequest")
  public record AdvanceOffset(
      @NotNull UUID advanceId,
      @NotNull @Positive @Digits(integer = 15, fraction = 2) BigDecimal amount) {}

  /** Prim (isteğe bağlı): ödemede yazılır, cari ALACAK. */
  @Schema(name = "SalaryBonusRequest")
  public record Bonus(
      @NotNull @Positive @Digits(integer = 15, fraction = 2) BigDecimal amount,
      UUID shipmentId,
      @Size(max = 200) String note) {}

  /**
   * Parça ödemesi. Kesinti (onaylı ücretsiz izinlerden) sunucuda hesaplanır. {@code exchangeRate}:
   * kasa/banka parçanın para biriminden farklıysa 1 birim hesap parası = kaç TL (çapraz kur).
   * {@code confirmWarnings}: aynı personel + dönem + sefer için ikinci prim uyarısını onaylar.
   */
  /** Ödemenin geri alınması: tarih (settlement'lı ödemede iptal tarihi kuralı) ve gerekçe. */
  @Schema(name = "SalaryPaymentReverseRequest")
  public record PaymentReverseRequest(@NotNull LocalDate date, @Size(max = 500) String reason) {}

  @Schema(name = "SalaryPaymentRequest")
  public record PaymentRequest(
      @NotNull UUID personnelId,
      @NotNull @Pattern(regexp = PERIOD_PATTERN) String period,
      @NotNull SalaryPart part,
      UUID fundAccountId,
      @NotNull LocalDate date,
      @Positive @Digits(integer = 13, fraction = 6) BigDecimal exchangeRate,
      @Size(max = 50) List<@NotNull @Valid AdvanceOffset> advances,
      @PositiveOrZero @Digits(integer = 15, fraction = 2) BigDecimal debtOffset,
      @Valid Bonus bonus,
      @Size(max = 500) String note,
      Boolean confirmWarnings) {}

  /**
   * Kaydedilen ödeme. {@code deduction} eldenden düşen kesinti, {@code carry} sonraki aya devreden
   * borç; {@code paidAmount} parçanın para biriminde ödenen net (0 ise settlement yok).
   */
  @Schema(name = "SalaryPaymentResponse")
  public record PaymentResponse(
      UUID id,
      UUID accrualId,
      UUID personnelId,
      String period,
      SalaryPart part,
      BigDecimal accrued,
      int leaveDays,
      BigDecimal deduction,
      BigDecimal carry,
      BigDecimal advanceOffset,
      BigDecimal debtOffset,
      BigDecimal bonus,
      BigDecimal paidAmount,
      String currency,
      UUID fundAccountId,
      UUID settlementId,
      LocalDate paymentDate,
      SalaryPaymentStatus status) {}

  /**
   * Bordro listesi satırı. Ödenmemiş Ek ödemede {@code deduction}/{@code carry} önizlemedir. {@code
   * remaining}: ödenmemiş parçalar (resmi + elden − kesinti). {@code openAdvance}: mahsup edilmemiş
   * avans; {@code openDebt}: önceki aylardan devreden borç.
   */
  @Schema(name = "PayrollRowResponse")
  public record PayrollRow(
      UUID personnelId,
      String fullName,
      String position,
      UUID branchId,
      boolean driver,
      String period,
      String currency,
      UUID officialAccrualId,
      UUID cashAccrualId,
      BigDecimal official,
      BigDecimal cash,
      int leaveDays,
      BigDecimal deduction,
      BigDecimal carry,
      BigDecimal advanceOffset,
      BigDecimal debtOffset,
      BigDecimal bonus,
      BigDecimal paid,
      BigDecimal remaining,
      BigDecimal openAdvance,
      BigDecimal openDebt,
      PartStatus officialStatus,
      PartStatus cashStatus,
      PayrollStatus status) {}
}
