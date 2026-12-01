package org.ece.blackrose.finance.web;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.util.UUID;
import org.ece.blackrose.finance.service.RiskLimitService;
import org.ece.blackrose.finance.web.RiskLimitDtos.RiskLimitSummary;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Risk limiti bilgi ucu (P3 K7, DA 11.7/11.33): yeni sefer formu ve fatura ekranı, carinin
 * limitini, bakiyesini ve eklenecek tutarla öngörüsünü görür. Finans görüntüleme ya da sefer
 * açma/fatura yetkisi; tutarlar {@code FINANCIAL_VIEW} yoksa boş. Onay/ret birleşik onay
 * kutusundadır ({@code /approvals/RISK_LIMIT/{id}/approve|reject}, {@code FINANCE_APPROVE}).
 */
@RestController
@RequestMapping("/api/v1/finance")
public class RiskLimitController {

  private static final String VIEW =
      "hasAnyAuthority('FINANCE_VIEW', 'SHIPMENT_DISPATCH', 'SHIPMENT_INVOICE')";

  private final RiskLimitService risks;

  public RiskLimitController(RiskLimitService risks) {
    this.risks = risks;
  }

  @GetMapping("/accounts/{id}/risk")
  @PreAuthorize(VIEW)
  RiskLimitSummary risk(
      @PathVariable UUID id,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) @PositiveOrZero BigDecimal amount,
      @RequestParam(required = false) @Pattern(regexp = "^[A-Z]{3}$") String currency) {
    return risks.summary(id, companyId, amount, currency);
  }
}
