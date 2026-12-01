package org.ece.blackrose.finance.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.web.NullableInSchema;
import org.ece.blackrose.finance.domain.AccountReconciliation.Status;

/** Cari mutabakat formu (P3 K8, DA 11.11) istek ve yanıtları. */
public final class AccountReconciliationDtos {

  private AccountReconciliationDtos() {}

  /** Oluşturma: şirket zorunlu; tarih boşsa bugün; para birimi boşsa hareketi olan tüm birimler. */
  @Schema(name = "CreateAccountReconciliationRequest")
  public record CreateRequest(
      @NotNull UUID companyId,
      LocalDate asOfDate,
      @Pattern(regexp = "^[A-Z]{3}$") String currency) {}

  /** Gönderim: e-posta boşsa carinin e-postası. */
  @Schema(name = "SendAccountReconciliationRequest")
  public record SendRequest(@Size(max = 254) String email) {}

  /** Yanıt işareti: {@code AGREED} ya da {@code DISAGREED}; ikincisinde not zorunlu. */
  @Schema(name = "AnswerAccountReconciliationRequest")
  public record AnswerRequest(@NotNull Status status, @Size(max = 1000) String note) {}

  /**
   * Mutabakat satırı. {@code balance} borç (+) / alacak (−) bakiyesi, {@code FINANCIAL_VIEW} yoksa
   * boş. {@code balanceSide}: DEBIT (cari bize borçlu), CREDIT (biz cariye borçluyuz), ZERO.
   */
  @Schema(name = "AccountReconciliationResponse")
  public record Response(
      UUID id,
      UUID accountId,
      String accountCode,
      String accountName,
      UUID companyId,
      String companyTitle,
      LocalDate asOfDate,
      String currency,
      @NullableInSchema BigDecimal balance,
      @NullableInSchema String balanceSide,
      Status status,
      @NullableInSchema Instant sentAt,
      @NullableInSchema String sentTo,
      @NullableInSchema String responseNote,
      @NullableInSchema Instant respondedAt,
      @NullableInSchema UUID respondedBy,
      String createdBy,
      Instant createdAt) {}
}
