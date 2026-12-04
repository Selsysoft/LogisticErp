package org.ece.blackrose.personnel.salary;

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

/**
 * Maaş tanımı uçlarının istek ve yanıtları (P8-B1). Ekranda {@code officialNet} "Ana ödeme", {@code
 * cashNet} "Ek ödeme" adıyla gösterilir. Yalnız PAYROLL_VIEW ile okunur.
 */
public final class SalaryDtos {

  private SalaryDtos() {}

  /** Bulk satırı en çok bu kadar. */
  public static final int BULK_LIMIT = 500;

  /**
   * Tanım girişi. {@code validTo} boş = açık uç (güncel); açık uçlu yeni kayıt önceki etkin kaydı
   * yeni başlangıçtan bir gün önce kapatır. {@code currency} boşsa TRY.
   */
  @Schema(name = "SalaryDefinitionRequest")
  public record SalaryDefinitionRequest(
      @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 2) BigDecimal officialNet,
      @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 2) BigDecimal cashNet,
      @Pattern(regexp = "^[A-Z]{3}$") String currency,
      @NotNull LocalDate validFrom,
      LocalDate validTo,
      /**
       * DA-20b P3: MONTHLY (boş = aylık; resmi + elden) ya da TRIP_FEE (sefer ücreti her şey dahil;
       * {@code tripFee} zorunlu, elden 0).
       */
      SalaryDefinition.PayModel payModel,
      @Positive @Digits(integer = 15, fraction = 2) BigDecimal tripFee,
      /** DA-23: sefer ücretinin parası (boşsa maaş parası); resmi maaş {@code currency}. */
      @Pattern(regexp = "^[A-Z]{3}$") String tripFeeCurrency) {

    public SalaryDefinitionRequest(
        BigDecimal officialNet,
        BigDecimal cashNet,
        String currency,
        LocalDate validFrom,
        LocalDate validTo) {
      this(officialNet, cashNet, currency, validFrom, validTo, null, null, null);
    }
  }

  /** Toplu giriş satırı. */
  @Schema(name = "SalaryBulkRow")
  public record SalaryBulkRow(
      @NotNull UUID personnelId,
      @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 2) BigDecimal officialNet,
      @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 2) BigDecimal cashNet,
      @Pattern(regexp = "^[A-Z]{3}$") String currency,
      @NotNull LocalDate validFrom,
      LocalDate validTo,
      /** DA-20b P3: boş = MONTHLY. */
      SalaryDefinition.PayModel payModel,
      @Positive @Digits(integer = 15, fraction = 2) BigDecimal tripFee,
      @Pattern(regexp = "^[A-Z]{3}$") String tripFeeCurrency) {

    SalaryDefinitionRequest request() {
      return new SalaryDefinitionRequest(
          officialNet, cashNet, currency, validFrom, validTo, payModel, tripFee, tripFeeCurrency);
    }
  }

  /** Tablo girişi: tüm satırlar tek işlemde; bir satır hatalıysa hiçbiri yazılmaz. */
  @Schema(name = "SalaryBulkRequest")
  public record SalaryBulkRequest(
      @NotEmpty @Size(max = BULK_LIMIT) List<@Valid @NotNull SalaryBulkRow> rows) {}

  /**
   * Kaydedilen tanım. {@code openDebt}: personel carisinin açık borcu (sürücü borcu + mahsup
   * edilmemiş avans, TL); Ek ödemeden düşülecek tutarın bilgisi, yoksa 0.
   */
  @Schema(name = "SalaryDefinitionResponse")
  public record SalaryDefinitionResponse(
      UUID id,
      UUID personnelId,
      UUID companyId,
      BigDecimal officialNet,
      BigDecimal cashNet,
      String currency,
      LocalDate validFrom,
      LocalDate validTo,
      BigDecimal openDebt,
      SalaryDefinition.PayModel payModel,
      BigDecimal tripFee,
      String tripFeeCurrency) {}

  @Schema(name = "SalaryBulkResponse")
  public record SalaryBulkResponse(int saved, List<SalaryDefinitionResponse> rows) {}

  /** Liste satırı: personel ve {@code asOf} gününde geçerli tanım (yoksa tanım alanları boş). */
  @Schema(name = "SalaryDefinitionRowResponse")
  public record SalaryDefinitionRowResponse(
      UUID personnelId,
      String fullName,
      String position,
      UUID companyId,
      String companyName,
      UUID branchId,
      String branchName,
      boolean driver,
      UUID definitionId,
      BigDecimal officialNet,
      BigDecimal cashNet,
      String currency,
      LocalDate validFrom,
      LocalDate validTo,
      SalaryDefinition.PayModel payModel,
      BigDecimal tripFee,
      String tripFeeCurrency) {}

  @Schema(name = "SalaryDefinitionFacetValue")
  public record SalaryFacetValue(String value, String label, long count) {}

  @Schema(name = "SalaryDefinitionFacet")
  public record SalaryFacet(String field, List<SalaryFacetValue> values, boolean truncated) {}
}
