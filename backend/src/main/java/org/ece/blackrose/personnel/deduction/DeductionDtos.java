package org.ece.blackrose.personnel.deduction;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.personnel.deduction.DeductionTypes.DeductionKind;
import org.ece.blackrose.personnel.deduction.DeductionTypes.DeductionStatus;
import org.ece.blackrose.personnel.deduction.DeductionTypes.StandingKind;

/** Sürücü kesintisi (haciz/icra) ve sürekli kesinti bilgisi uçlarının istek/yanıtları (K9). */
public final class DeductionDtos {

  private DeductionDtos() {}

  private static final String PERIOD = "^\\d{4}-(0[1-9]|1[0-2])$";

  /**
   * Kesinti; {@code fundAccountId} verilirse tutar o hesaptan ödenir (tek settlement), verilmezse
   * yalnız sürücü carisine borç yazılır.
   */
  @Schema(name = "DriverDeductionRequest")
  public record DriverDeductionRequest(
      @NotNull DeductionKind kind,
      @NotNull @Valid Money money,
      @NotNull LocalDate date,
      @NotBlank @Size(max = 400) String description,
      @Size(max = 100) String fileNo,
      UUID fundAccountId,
      @Positive BigDecimal exchangeRate) {}

  @Schema(name = "DriverDeductionReverseRequest")
  public record DriverDeductionReverseRequest(
      @NotNull LocalDate date, @Size(max = 500) String reason) {}

  /** Mali izni olmayana tutar boş döner. */
  @Schema(name = "DriverDeductionResponse")
  public record DriverDeductionResponse(
      UUID id,
      UUID driverId,
      DeductionKind kind,
      BigDecimal amount,
      String currency,
      LocalDate date,
      String description,
      String fileNo,
      UUID fundAccountId,
      UUID settlementId,
      DeductionStatus status,
      LocalDate reversedOn,
      String reverseReason,
      String createdBy,
      Instant createdAt) {}

  @Schema(name = "StandingDeductionRequest")
  public record StandingDeductionRequest(
      @NotNull StandingKind kind,
      @Positive BigDecimal monthlyAmount,
      @Pattern(regexp = "^[A-Z]{3}$") String currency,
      @Size(max = 100) String fileNo,
      @Size(max = 500) String description,
      @Pattern(regexp = PERIOD) String startPeriod,
      @Pattern(regexp = PERIOD) String endPeriod,
      Boolean active) {}

  /** Yalnız bilgi; mali izni olmayana aylık tutar boş döner. */
  @Schema(name = "StandingDeductionResponse")
  public record StandingDeductionResponse(
      UUID id,
      UUID personnelId,
      StandingKind kind,
      BigDecimal monthlyAmount,
      String currency,
      String fileNo,
      String description,
      String startPeriod,
      String endPeriod,
      boolean active,
      String updatedBy,
      Instant updatedAt) {}
}
