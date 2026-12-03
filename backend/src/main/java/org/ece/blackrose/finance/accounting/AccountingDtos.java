package org.ece.blackrose.finance.accounting;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Muhasebe aktarımı istek/yanıtları (DA 13.1/13.10). */
public final class AccountingDtos {

  private AccountingDtos() {}

  static final String KIND_PATTERN = "^[A-Z][A-Z0-9_]{1,59}$";

  @Schema(name = "AccountingMappingRequest")
  public record MappingRequest(
      @NotNull UUID companyId,
      @NotBlank @Pattern(regexp = KIND_PATTERN) String sourceKind,
      @NotBlank @Size(max = 30) String accountCode,
      @Size(max = 150) String accountName) {}

  @Schema(name = "AccountingMappingUpdateRequest")
  public record MappingUpdateRequest(
      @NotBlank @Pattern(regexp = KIND_PATTERN) String sourceKind,
      @NotBlank @Size(max = 30) String accountCode,
      @Size(max = 150) String accountName) {}

  @Schema(name = "AccountingMappingResponse")
  public record MappingResponse(
      UUID id, UUID companyId, String sourceKind, String accountCode, String accountName) {

    static MappingResponse of(AccountingAccountMapping m) {
      return new MappingResponse(
          m.getId(), m.getCompanyId(), m.getSourceKind(), m.getAccountCode(), m.getAccountName());
    }
  }

  /**
   * Yevmiye fişi satırı. {@code accountCode} eşleme yoksa null (dosyada "EŞLEME YOK"); her fişte
   * borç toplamı alacak toplamına eşittir.
   */
  @Schema(name = "JournalLine")
  public record JournalLine(
      String voucherNo,
      LocalDate date,
      String sourceKind,
      String accountCode,
      String accountName,
      String description,
      BigDecimal debit,
      BigDecimal credit,
      String documentNo) {}

  /** Dönemin yevmiye fişleri; {@code missingKinds} eşlemesi olmayan türler. */
  @Schema(name = "JournalExport")
  public record Journal(
      UUID companyId,
      LocalDate from,
      LocalDate to,
      List<JournalLine> lines,
      int voucherCount,
      BigDecimal debitTotal,
      BigDecimal creditTotal,
      List<String> missingKinds,
      List<String> warnings) {}

  /** Dosya üretmeden özet (ekranda eşleme eksiklerini göstermek için). */
  @Schema(name = "JournalSummaryResponse")
  public record JournalSummary(
      UUID companyId,
      LocalDate from,
      LocalDate to,
      int voucherCount,
      int lineCount,
      BigDecimal debitTotal,
      BigDecimal creditTotal,
      boolean balanced,
      List<String> missingKinds,
      List<String> warnings) {

    static JournalSummary of(Journal j) {
      return new JournalSummary(
          j.companyId(),
          j.from(),
          j.to(),
          j.voucherCount(),
          j.lines().size(),
          j.debitTotal(),
          j.creditTotal(),
          j.debitTotal().compareTo(j.creditTotal()) == 0,
          j.missingKinds(),
          j.warnings());
    }
  }
}
