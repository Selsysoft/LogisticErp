package org.ece.blackrose.finance.web;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.common.web.NullableInSchema;
import org.ece.blackrose.finance.domain.AccountFxConversion;
import org.ece.blackrose.finance.domain.AccountFxConversion.Status;

/** Cari döviz çevirme uçlarının gövdeleri (P9-B7). */
public final class AccountFxConversionDtos {

  private AccountFxConversionDtos() {}

  /**
   * {@code amount} eski dövizdeki çevrilecek tutar (bakiyeyi aşamaz); {@code rate} 1 eski döviz =
   * {@code rate} yeni döviz. {@code tlRate}: çapraz çevirmede (yeni döviz TRY değilken) eski
   * dövizin TL kuru; boşsa günlük kur.
   */
  @Schema(name = "AccountFxConversionRequest")
  public record ConversionRequest(
      @NotNull UUID branchId,
      @NotNull LocalDate date,
      @NotNull @Pattern(regexp = "^[A-Za-z]{3}$") String fromCurrency,
      @NotNull @Pattern(regexp = "^[A-Za-z]{3}$") String toCurrency,
      @NotNull
          @Positive
          @Digits(integer = 15, fraction = 4)
          @JsonFormat(shape = JsonFormat.Shape.STRING)
          @Schema(type = "string", format = "decimal", example = "1000.00")
          BigDecimal amount,
      @NotNull
          @Positive
          @Digits(integer = 13, fraction = 6)
          @JsonFormat(shape = JsonFormat.Shape.STRING)
          @Schema(type = "string", format = "decimal", example = "34.000000")
          BigDecimal rate,
      @NullableInSchema
          @Positive
          @Digits(integer = 13, fraction = 6)
          @JsonFormat(shape = JsonFormat.Shape.STRING)
          @Schema(type = "string", format = "decimal", example = "36.000000")
          BigDecimal tlRate,
      @NullableInSchema @Size(max = 500) String description) {}

  /** İptal (ters kayıt); tarih boşsa bugün. */
  @Schema(name = "AccountFxConversionReverseRequest")
  public record ReverseRequest(
      @NullableInSchema LocalDate date, @NullableInSchema @Size(max = 500) String reason) {}

  @Schema(name = "AccountFxConversionResponse")
  public record ConversionResponse(
      UUID id,
      UUID accountId,
      UUID companyId,
      UUID branchId,
      LocalDate date,
      Money from,
      Money to,
      @JsonFormat(shape = JsonFormat.Shape.STRING)
          @Schema(type = "string", format = "decimal", example = "34.000000")
          BigDecimal rate,
      @NullableInSchema String description,
      Status status,
      @NullableInSchema LocalDate reversedOn,
      @NullableInSchema String reverseReason,
      String createdBy,
      Instant createdAt) {

    public static ConversionResponse of(AccountFxConversion c) {
      return new ConversionResponse(
          c.getId(),
          c.getAccountId(),
          c.getCompanyId(),
          c.getBranchId(),
          c.getConversionDate(),
          c.getFrom(),
          c.getTo(),
          c.getRate(),
          c.getDescription(),
          c.getStatus(),
          c.getReversedOn(),
          c.getReverseReason(),
          c.getCreatedBy(),
          c.getCreatedAt());
    }
  }
}
