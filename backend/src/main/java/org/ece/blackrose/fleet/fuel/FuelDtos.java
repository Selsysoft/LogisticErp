package org.ece.blackrose.fleet.fuel;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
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

/** Yakıt istasyonu ve yakıt ekstresi (P7-B1) istek/yanıtları. */
public final class FuelDtos {

  private FuelDtos() {}

  /** İstasyon kartı; {@code active} boşsa etkin. İskonto oranı yalnız bilgidir. */
  @Schema(name = "SaveFuelStationRequest")
  public record SaveFuelStationRequest(
      @NotBlank @Size(max = 150) String name,
      @Size(max = 60) String brand,
      @Size(max = 60) String city,
      @Size(max = 60) String district,
      /** Bağlı tedarikçi carisi (veresiye ve ekstre için gerekir). */
      UUID accountId,
      @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2)
          BigDecimal discountRate,
      @Size(max = 500) String agreementNote,
      Boolean active,
      /** DA-20b P5b: ülke (ISO iki harf); boşsa TR. */
      @Pattern(regexp = "[A-Za-z]{2}") String country) {

    public SaveFuelStationRequest(
        String name,
        String brand,
        String city,
        String district,
        UUID accountId,
        BigDecimal discountRate,
        String agreementNote,
        Boolean active) {
      this(name, brand, city, district, accountId, discountRate, agreementNote, active, null);
    }
  }

  @Schema(name = "FuelStationResponse")
  public record FuelStationResponse(
      UUID id,
      String name,
      String brand,
      String city,
      String district,
      UUID accountId,
      String accountName,
      BigDecimal discountRate,
      String agreementNote,
      boolean active,
      String country) {}

  /**
   * Ekstre satırı: plaka araca bağlanır; tutar iskonto düşülmüş ödenecek tutardır (ekstre para
   * biriminde).
   */
  @Schema(name = "FuelStatementLineRequest")
  public record FuelStatementLineRequest(
      @NotBlank @Size(max = 20) String plate,
      @NotNull LocalDate date,
      @NotNull @Positive @Digits(integer = 8, fraction = 3) BigDecimal liters,
      @NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal amount,
      @PositiveOrZero @Digits(integer = 11, fraction = 1) BigDecimal odometerKm,
      @Size(max = 50) String receiptNo,
      /** Depo dolmadı; boşsa tam dolum. */
      Boolean partialFill) {}

  /**
   * Yakıt ekstresi: istasyon + dönem + satırlar. Satır tarihleri dönem içinde olmalı; istasyon
   * carisine dönem sonu tarihiyle tek toplam borç yazılır. Para birimi boşsa TRY.
   */
  @Schema(name = "SaveFuelStatementRequest")
  public record SaveFuelStatementRequest(
      @NotNull UUID stationId,
      @NotNull UUID branchId,
      @NotNull LocalDate periodFrom,
      @NotNull LocalDate periodTo,
      @Pattern(regexp = "[A-Z]{3}") String currency,
      @Size(max = 500) String description,
      @NotEmpty @Size(max = 500) List<@NotNull @Valid FuelStatementLineRequest> lines) {}

  /**
   * Önizleme satırı: {@code error} doluysa satır kaydedilemez (araç bulunamadı, dönem dışı); {@code
   * duplicate} aynı satır/fiş daha önce ya da bu ekstrede girilmiş demektir.
   */
  @Schema(name = "FuelStatementLinePreviewResponse")
  public record FuelStatementLinePreviewResponse(
      int lineNo,
      String plate,
      UUID vehicleId,
      LocalDate date,
      BigDecimal liters,
      BigDecimal amount,
      String error,
      boolean duplicate,
      List<String> warnings) {}

  @Schema(name = "FuelStatementPreviewResponse")
  public record FuelStatementPreviewResponse(
      boolean valid,
      BigDecimal totalAmount,
      String currency,
      BigDecimal totalLiters,
      List<FuelStatementLinePreviewResponse> lines) {}

  /** Ekstre listesi satırı; tutar FINANCIAL_VIEW yoksa boş. */
  @Schema(name = "FuelStatementSummaryResponse")
  public record FuelStatementSummaryResponse(
      UUID id,
      UUID stationId,
      String stationName,
      UUID branchId,
      LocalDate periodFrom,
      LocalDate periodTo,
      BigDecimal totalAmount,
      String currency,
      BigDecimal totalLiters,
      int lineCount,
      String description) {}

  @Schema(name = "FuelStatementResponse")
  public record FuelStatementResponse(
      UUID id,
      UUID stationId,
      UUID accountId,
      UUID branchId,
      LocalDate periodFrom,
      LocalDate periodTo,
      BigDecimal totalAmount,
      String currency,
      BigDecimal totalLiters,
      int lineCount,
      List<UUID> expenseIds,
      /** Engellemeyen uyarılar ("Satır n: ..."): depo kapasitesi, geriye giden km. */
      List<String> warnings) {}
}
