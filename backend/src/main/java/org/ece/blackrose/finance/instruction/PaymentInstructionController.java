package org.ece.blackrose.finance.instruction;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.instruction.PaymentInstructionService.InstructionBatch;
import org.ece.blackrose.reporting.service.ExportBranding;
import org.ece.blackrose.reporting.service.TableDownload;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * DA 13.4 ödeme talimat listesi: ön izleme (IBAN maskeli) ve dosya ({@code format=xlsx|csv}, {@code
 * layout} varsayılan {@code NEUTRAL}). Talimat izniyle aynı: {@code FINANCE_APPROVE}.
 */
@RestController
@RequestMapping("/api/v1/finance/payment-instructions")
public class PaymentInstructionController {

  private static final String APPROVE = "hasAuthority('FINANCE_APPROVE')";

  private final PaymentInstructionService service;
  private final ExportBranding branding;
  private final Map<String, PaymentInstructionFormat> formats;

  public PaymentInstructionController(
      PaymentInstructionService service,
      ExportBranding branding,
      List<PaymentInstructionFormat> formats) {
    this.service = service;
    this.branding = branding;
    this.formats =
        formats.stream()
            .collect(Collectors.toMap(PaymentInstructionFormat::id, Function.identity()));
  }

  @GetMapping
  @PreAuthorize(APPROVE)
  InstructionBatch preview(
      @RequestParam UUID bankAccountId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    return service.preview(bankAccountId, from, to);
  }

  @GetMapping("/export")
  @PreAuthorize(APPROVE)
  ResponseEntity<byte[]> export(
      @RequestParam UUID bankAccountId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "xlsx") String format,
      @RequestParam(defaultValue = NeutralPaymentInstructionFormat.ID) String layout) {
    String normalized = format.trim().toLowerCase(Locale.ROOT);
    if (!normalized.equals("xlsx") && !normalized.equals("csv")) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "EXPORT_FORMAT_INVALID", "Biçim xlsx ya da csv olmalıdır.");
    }
    PaymentInstructionFormat writer = formats.get(layout.trim().toUpperCase(Locale.ROOT));
    if (writer == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "INSTRUCTION_LAYOUT_INVALID", "Talimat biçimi tanınmıyor.");
    }
    InstructionBatch batch = service.forExport(bankAccountId, from, to);
    return TableDownload.respond(
        branding.brand(
            writer.table(batch),
            batch.companyId(),
            ExportBranding.summary("Başlangıç", from, "Bitiş", to)),
        normalized,
        "odeme-talimati");
  }
}
