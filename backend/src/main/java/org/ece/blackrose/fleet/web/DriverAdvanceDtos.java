package org.ece.blackrose.fleet.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceAction;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceChannel;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceKind;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceStatus;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.DriverPaymentKind;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.DriverPaymentStatus;

/** Avans talebi, sürücüye ödeme ve eşik ayarı uçlarının istek/yanıtları (P4b-B2a). */
public final class DriverAdvanceDtos {

  private DriverAdvanceDtos() {}

  /**
   * Sürücünün kendi talebi. Kanal sunucuda {@code DRIVER_WEB}; {@code clientId} isteğe bağlı çift
   * gönderim anahtarı (aynı anahtar ilk talebi döner).
   */
  public record MyAdvanceCreateRequest(
      @NotNull AdvanceKind kind,
      UUID shipmentId,
      @NotNull @Valid Money money,
      @Size(max = 500) String reason,
      @Size(max = 100) String clientId) {}

  /** Ofisin sürücü adına kaydı; kanal yalnız {@code PHONE} ya da {@code OFFICE}. */
  public record OfficeAdvanceCreateRequest(
      @NotNull AdvanceKind kind,
      UUID shipmentId,
      @NotNull @Valid Money money,
      @Size(max = 500) String reason,
      @NotNull AdvanceChannel channel) {}

  public record AdvanceRejectRequest(@NotBlank @Size(max = 500) String reason) {}

  public record AdvancePayRequest(
      @NotNull UUID fundAccountId,
      @NotNull LocalDate date,
      @Size(max = 500) String note,
      @Positive BigDecimal exchangeRate) {}

  /** Ofis yanıtı: ödeme bilgisi (fon değil settlement), kişiler ve zamanlar dahil. */
  public record AdvanceRequestResponse(
      UUID id,
      String requestNo,
      UUID driverId,
      String driverCode,
      String driverName,
      UUID companyId,
      UUID branchId,
      String branchName,
      AdvanceKind kind,
      UUID shipmentId,
      String shipmentNumber,
      BigDecimal amount,
      String currency,
      String reason,
      AdvanceStatus status,
      String rejectReason,
      AdvanceChannel channel,
      Instant requestedAt,
      String requestedByName,
      Instant forwardedAt,
      String forwardedByName,
      Instant decidedAt,
      String decidedByName,
      Instant paidAt,
      String paidByName,
      String paymentNote,
      UUID settlementId) {}

  /** Sürücü yanıtı: fon, ödeyen ve finans notu yok; ret nedeni var. */
  public record MyAdvanceRequestResponse(
      UUID id,
      String requestNo,
      AdvanceKind kind,
      UUID shipmentId,
      String shipmentNumber,
      BigDecimal amount,
      String currency,
      String reason,
      AdvanceStatus status,
      String rejectReason,
      AdvanceChannel channel,
      Instant requestedAt,
      Instant decidedAt,
      Instant paidAt) {}

  /**
   * Para birimi başına sürücü carisi bakiyesi; artı = sürücünün borcu (açık avans). {@code
   * tlAmount}: finans cari ekranıyla aynı "TL karşılığı" (işlem günü kurlarıyla; bugünkü kurla
   * değerleme değildir, SFR-024).
   */
  public record DriverBalanceLine(String currency, BigDecimal amount, BigDecimal tlAmount) {}

  public record DriverAccountSummaryResponse(
      List<DriverBalanceLine> balances,
      int openRequests,
      List<MyAdvanceRequestResponse> recentRequests) {}

  /** Şoföre gösterilen avans geçmişi satırı (işlemi yapanın adı yok). */
  public record MyAdvanceEventResponse(
      AdvanceAction action, AdvanceStatus toStatus, String note, Instant at) {}

  public record AdvanceEventResponse(
      AdvanceAction action,
      AdvanceStatus fromStatus,
      AdvanceStatus toStatus,
      String note,
      String userName,
      Instant at) {}

  @Schema(name = "DriverAdvanceFacet")
  public record AdvanceFacet(String field, List<AdvanceFacetValue> values, boolean truncated) {}

  @Schema(name = "DriverAdvanceFacetValue")
  public record AdvanceFacetValue(String value, String label, long count) {}

  /** Doğrudan ödeme eşiği; boş eşik = her doğrudan ödeme finans onayı ister. */
  public record AdvanceSettingResponse(
      UUID companyId, String companyName, BigDecimal autoLimit, String currency) {}

  public record AdvanceSettingRequest(
      @PositiveOrZero BigDecimal autoLimit, @Pattern(regexp = "^[A-Z]{3}$") String currency) {}

  /** Sürücüye basit ödeme (K-3): aynı tutarda tahakkuk yazılır. */
  public record DriverPaymentRequest(
      @NotNull DriverPaymentKind kind,
      @NotNull @Valid Money money,
      @NotNull UUID fundAccountId,
      @NotNull LocalDate date,
      @Size(max = 500) String note,
      @Positive BigDecimal exchangeRate) {}

  public record DriverPaymentResponse(
      UUID id,
      UUID driverId,
      DriverPaymentKind kind,
      BigDecimal amount,
      String currency,
      LocalDate date,
      String note,
      DriverPaymentStatus status,
      UUID settlementId) {}
}
