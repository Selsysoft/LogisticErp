package org.ece.blackrose.personnel.perdiem;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.PerDiemStatus;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.TariffKind;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.TariffScope;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;

/** Harcırah tarifesi, sefer önerisi, onay ve ödeme uçlarının istek ve yanıtları (P8-B3). */
public final class PerDiemDtos {

  private PerDiemDtos() {}

  static final String CURRENCY_PATTERN = "^[A-Z]{3}$";

  /**
   * Tarife girişi/değişimi. {@code companyId} boşsa kiracının varsayılan şirketi; {@code currency}
   * boşsa yurt dışında USD, yurt içinde TRY.
   */
  @Schema(name = "PerDiemTariffRequest")
  public record TariffRequest(
      UUID companyId,
      @NotNull TariffKind kind,
      @NotNull TariffScope scope,
      @NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal amount,
      @Pattern(regexp = CURRENCY_PATTERN) String currency,
      @NotNull LocalDate validFrom,
      LocalDate validTo,
      @Size(max = 500) String note) {}

  @Schema(name = "PerDiemTariffResponse")
  public record TariffResponse(
      UUID id,
      UUID companyId,
      TariffKind kind,
      TariffScope scope,
      BigDecimal amount,
      String currency,
      LocalDate validFrom,
      LocalDate validTo,
      String note) {}

  /** Sürücü başına öneri; hak ediş onaylıysa {@code perDiemId} ve onaylı tutar doludur. */
  @Schema(name = "PerDiemSuggestion")
  public record SuggestionRow(
      UUID driverId,
      String driverName,
      int days,
      UUID tariffId,
      TariffKind kind,
      BigDecimal tariffAmount,
      BigDecimal suggestedAmount,
      String currency,
      UUID perDiemId,
      PerDiemStatus status,
      BigDecimal approvedAmount) {}

  /** Seferin harcırah önerisi; {@code delivered} = onaylanabilir (teslim ve sonrası). */
  @Schema(name = "ShipmentPerDiemResponse")
  public record ShipmentPerDiemResponse(
      UUID shipmentId,
      String shipmentNumber,
      ShipmentStatus shipmentStatus,
      boolean delivered,
      TariffScope scope,
      List<SuggestionRow> drivers) {}

  /**
   * Onay: {@code amount} boşsa öneri; elle düzeltilmiş tutar verilebilir. {@code exchangeRate}
   * dövizli hak edişte TL kuru (boşsa günlük elle kur ya da TCMB).
   */
  @Schema(name = "PerDiemApproveRequest")
  public record ApproveRequest(
      @NotNull UUID driverId,
      @Positive @Digits(integer = 15, fraction = 2) BigDecimal amount,
      @Pattern(regexp = CURRENCY_PATTERN) String currency,
      LocalDate date,
      @Positive @Digits(integer = 13, fraction = 6) BigDecimal exchangeRate,
      @Size(max = 500) String note) {}

  /**
   * Ödeme: hesap parası hak edişinkinden farklıysa {@code crossRate} (1 birim hak ediş parası = kaç
   * birim hesap parası) zorunlu. Sefer avansı mahsubu ({@code advanceRequestId} + {@code
   * offsetAmount}) yalnız eşleşme kaydıdır; kalan sıfırsa hesap gerekmez.
   */
  @Schema(name = "PerDiemPayRequest")
  public record PayRequest(
      UUID fundAccountId,
      @NotNull LocalDate date,
      @Positive @Digits(integer = 13, fraction = 6) BigDecimal crossRate,
      UUID advanceRequestId,
      @Positive @Digits(integer = 15, fraction = 2) BigDecimal offsetAmount,
      @Size(max = 500) String note) {}

  @Schema(name = "PerDiemReverseRequest")
  public record ReverseRequest(@NotNull LocalDate date, @Size(max = 500) String reason) {}

  @Schema(name = "PerDiemResponse")
  public record PerDiemResponse(
      UUID id,
      UUID shipmentId,
      String shipmentNumber,
      UUID driverId,
      String driverName,
      UUID branchId,
      TariffScope scope,
      TariffKind kind,
      int days,
      BigDecimal suggestedAmount,
      BigDecimal amount,
      String currency,
      LocalDate approvalDate,
      PerDiemStatus status,
      String note,
      LocalDate paymentDate,
      BigDecimal paidAmount,
      String paidCurrency,
      BigDecimal crossRate,
      UUID settlementId,
      UUID advanceRequestId,
      BigDecimal offsetAmount) {}
}
