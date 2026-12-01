package org.ece.blackrose.finance.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.web.NullableInSchema;
import org.ece.blackrose.finance.domain.ApprovalTypes.RiskScope;

/** Risk limiti (P3 K7, DA 11.7/11.33) yanıtları. */
public final class RiskLimitDtos {

  private RiskLimitDtos() {}

  /**
   * Tek kapsamın denetimi (limit para biriminde). {@code currentBalance} carinin alacak yönündeki
   * bakiyesi (borç − alacak); {@code projected} = bakiye + işlem tutarı; {@code excess} aşım (yoksa
   * 0). Kur bulunamadıysa bakiye, öngörü ve aşım boştur. {@code FINANCIAL_VIEW} yoksa tutarlar boş.
   */
  @Schema(name = "RiskLimitCheckResponse")
  public record RiskLimitCheck(
      RiskScope scope,
      @NullableInSchema UUID companyId,
      @NullableInSchema BigDecimal limit,
      @NullableInSchema BigDecimal currentBalance,
      @NullableInSchema BigDecimal projected,
      @NullableInSchema BigDecimal excess,
      boolean exceeded) {

    RiskLimitCheck masked() {
      return new RiskLimitCheck(scope, companyId, null, null, null, null, exceeded);
    }
  }

  /**
   * Carinin risk özeti. {@code limited}: kartta (toplam) ya da şirkette limit var. {@code
   * exceeded}: kapsamlardan biri aşıldı. {@code rateMissing}: bir para biriminin kuru yok; hesap
   * "bilinmiyor" sayılır, uyarı/onay tetiklemez ({@code missingCurrencies}). {@code approvalId}:
   * işlemde açılan onay kaydı (onay kutusunda {@code RISK_LIMIT}). {@code FINANCIAL_VIEW} yoksa
   * tutarlar boş.
   */
  @Schema(name = "RiskLimitSummaryResponse")
  public record RiskLimitSummary(
      UUID accountId,
      @NullableInSchema UUID companyId,
      String currency,
      @NullableInSchema BigDecimal amount,
      boolean limited,
      boolean exceeded,
      boolean rateMissing,
      List<String> missingCurrencies,
      List<RiskLimitCheck> checks,
      @NullableInSchema UUID approvalId) {

    public RiskLimitSummary withApproval(UUID id) {
      return new RiskLimitSummary(
          accountId,
          companyId,
          currency,
          amount,
          limited,
          exceeded,
          rateMissing,
          missingCurrencies,
          checks,
          id);
    }

    /** Mali alanlar boş; aşım ve kapsam bilgisi kalır. */
    public RiskLimitSummary masked() {
      return new RiskLimitSummary(
          accountId,
          companyId,
          currency,
          null,
          limited,
          exceeded,
          rateMissing,
          missingCurrencies,
          checks.stream().map(RiskLimitCheck::masked).toList(),
          approvalId);
    }
  }
}
