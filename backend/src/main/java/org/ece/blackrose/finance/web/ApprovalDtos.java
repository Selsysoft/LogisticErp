package org.ece.blackrose.finance.web;

import io.swagger.v3.oas.annotations.media.Schema;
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
import org.ece.blackrose.common.completeness.CompletenessTypes.MissingItem;
import org.ece.blackrose.finance.domain.ApprovalTypes.ApprovalSource;
import org.ece.blackrose.finance.domain.ApprovalTypes.ApprovalStatus;

/** Birleşik onay kutusu uçlarının (P6-B5) istek ve yanıtları. */
public final class ApprovalDtos {

  private ApprovalDtos() {}

  /**
   * Kutunun satırı: kaynak, ZTO durum adı, iş yeri/şirket, talep eden, onaylayan, ödeyen ve ödeme
   * izi. IBAN yalnız maskeli; {@code missing} ödeme izinin eksikleri (dekont yok). {@code warnings}
   * yalnız ödeme isteğinin yanıtında dolar (P6-B7; borçtan fazla ödeme, eksik fatura), diğer
   * uçlarda boştur.
   */
  @Schema(name = "ApprovalItemResponse")
  public record ApprovalItemResponse(
      ApprovalSource sourceType,
      UUID sourceId,
      String referenceNo,
      ApprovalStatus status,
      UUID companyId,
      String companyName,
      UUID branchId,
      String branchName,
      Instant requestedAt,
      BigDecimal amount,
      String currency,
      String requesterName,
      String subjectName,
      String description,
      String firstApprovedByName,
      String approvedByName,
      Instant approvedAt,
      Instant instructedAt,
      boolean instructionSelf,
      String instructionIbanMasked,
      String instructionHolder,
      String instructionNote,
      String paidByName,
      Instant paidAt,
      UUID settlementId,
      UUID evidenceId,
      boolean hasReceipt,
      List<MissingItem> missing,
      List<FinanceDtos.PaymentWarningResponse> warnings) {

    /** Aynı satır, ödeme uyarılarıyla (P6-B7). */
    public ApprovalItemResponse withWarnings(List<FinanceDtos.PaymentWarningResponse> value) {
      return new ApprovalItemResponse(
          sourceType,
          sourceId,
          referenceNo,
          status,
          companyId,
          companyName,
          branchId,
          branchName,
          requestedAt,
          amount,
          currency,
          requesterName,
          subjectName,
          description,
          firstApprovedByName,
          approvedByName,
          approvedAt,
          instructedAt,
          instructionSelf,
          instructionIbanMasked,
          instructionHolder,
          instructionNote,
          paidByName,
          paidAt,
          settlementId,
          evidenceId,
          hasReceipt,
          missing,
          value);
    }
  }

  @Schema(name = "ApprovalFacetResponse")
  public record ApprovalFacetResponse(
      String field, List<ApprovalFacetValueResponse> values, boolean truncated) {}

  @Schema(name = "ApprovalFacetValueResponse")
  public record ApprovalFacetValueResponse(String value, String label, long count) {}

  /** Onay notu; masrafta kapalı/iptal seferde {@code withoutTrip} sefersiz yazar. */
  @Schema(name = "ApprovalDecisionRequest")
  public record ApprovalDecisionRequest(@Size(max = 500) String note, Boolean withoutTrip) {}

  @Schema(name = "ApprovalRejectRequest")
  public record ApprovalRejectRequest(@NotBlank @Size(max = 500) String reason) {}

  /** Talimat: alıcı IBAN (ve hesap sahibi) ya da "kendim gireceğim" ({@code self}). */
  @Schema(name = "ApprovalInstructionRequest")
  public record ApprovalInstructionRequest(
      @Size(max = 42) String iban,
      @Size(max = 200) String holder,
      @Size(max = 500) String note,
      Boolean self) {}

  /** Ödeme: kasa/banka hesabı (yöntem hesabın türünden), tarih, döviz kuru, not. */
  @Schema(name = "ApprovalPayRequest")
  public record ApprovalPayRequest(
      @NotNull UUID fundAccountId,
      @NotNull LocalDate date,
      @Positive BigDecimal exchangeRate,
      @Size(max = 500) String note) {}

  /** Firma ayarı: onaysız doğrudan ödeme eşiği (boş = yok) ve ikinci onay düzeyi. */
  @Schema(name = "ApprovalSettingRequest")
  public record ApprovalSettingRequest(
      @PositiveOrZero BigDecimal autoLimit,
      @Pattern(regexp = "^[A-Z]{3}$") String currency,
      Boolean secondApproval) {}

  @Schema(name = "ApprovalSettingResponse")
  public record ApprovalSettingResponse(
      UUID companyId,
      String companyName,
      BigDecimal autoLimit,
      String currency,
      boolean secondApproval) {}
}
