package org.ece.blackrose.finance.accounting;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.accounting.AccountingDtos.Journal;
import org.ece.blackrose.finance.accounting.AccountingDtos.JournalSummary;
import org.ece.blackrose.finance.accounting.AccountingDtos.MappingRequest;
import org.ece.blackrose.finance.accounting.AccountingDtos.MappingResponse;
import org.ece.blackrose.finance.accounting.AccountingDtos.MappingUpdateRequest;
import org.ece.blackrose.reporting.service.ExportBranding;
import org.ece.blackrose.reporting.service.TableDownload;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Muhasebe aktarımı (DA 13.1 + 13.10): hesap eşlemesi CRUD ve nötr yevmiye fişi (özet + dosya).
 * Hepsi {@code FINANCE_MANAGE}. Dosyada eşlemesi eksik türler {@code X-Missing-Mappings} başlığında
 * da döner.
 */
@RestController
@RequestMapping("/api/v1/finance/accounting")
public class AccountingController {

  static final String MISSING_HEADER = "X-Missing-Mappings";
  private static final String MANAGE = "hasAuthority('FINANCE_MANAGE')";

  private final AccountingMappingService mappings;
  private final JournalService journals;
  private final ExportBranding branding;
  private final Map<String, JournalExportFormat> formats;

  public AccountingController(
      AccountingMappingService mappings,
      JournalService journals,
      ExportBranding branding,
      List<JournalExportFormat> formats) {
    this.mappings = mappings;
    this.journals = journals;
    this.branding = branding;
    this.formats =
        formats.stream().collect(Collectors.toMap(JournalExportFormat::id, Function.identity()));
  }

  @GetMapping("/mappings")
  @PreAuthorize(MANAGE)
  List<MappingResponse> list(@RequestParam UUID companyId) {
    return mappings.list(companyId);
  }

  @PostMapping("/mappings")
  @PreAuthorize(MANAGE)
  @ResponseStatus(HttpStatus.CREATED)
  MappingResponse create(@Valid @RequestBody MappingRequest request) {
    return mappings.create(request);
  }

  @PutMapping("/mappings/{id}")
  @PreAuthorize(MANAGE)
  MappingResponse update(@PathVariable UUID id, @Valid @RequestBody MappingUpdateRequest request) {
    return mappings.update(id, request);
  }

  @DeleteMapping("/mappings/{id}")
  @PreAuthorize(MANAGE)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void delete(@PathVariable UUID id) {
    mappings.delete(id);
  }

  @GetMapping("/journal/summary")
  @PreAuthorize(MANAGE)
  JournalSummary summary(
      @RequestParam UUID companyId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    return JournalSummary.of(journals.build(companyId, from, to));
  }

  @GetMapping("/journal/export")
  @PreAuthorize(MANAGE)
  ResponseEntity<byte[]> export(
      @RequestParam UUID companyId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "xlsx") String format,
      @RequestParam(defaultValue = JournalExportFormat.Neutral.ID) String program) {
    String normalized = format.trim().toLowerCase(Locale.ROOT);
    if (!normalized.equals("xlsx") && !normalized.equals("csv")) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "EXPORT_FORMAT_INVALID", "Biçim xlsx ya da csv olmalıdır.");
    }
    JournalExportFormat writer = formats.get(program.trim().toUpperCase(Locale.ROOT));
    if (writer == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "JOURNAL_PROGRAM_INVALID", "Aktarım biçimi tanınmıyor.");
    }
    Journal journal = journals.build(companyId, from, to);
    TableDownload.requireWithinLimit(journal.lines().size());
    ResponseEntity<byte[]> file =
        TableDownload.respond(
            branding.brand(
                writer.table(journal),
                companyId,
                ExportBranding.summary("Başlangıç", from, "Bitiş", to)),
            normalized,
            "yevmiye-fisi");
    return ResponseEntity.status(file.getStatusCode())
        .headers(file.getHeaders())
        .header(MISSING_HEADER, String.join(",", journal.missingKinds()))
        .body(file.getBody());
  }
}
