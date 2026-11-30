package org.ece.blackrose.reporting.web;

import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.reporting.service.DocumentCalendarService;
import org.ece.blackrose.reporting.service.DocumentCalendarService.Filter;
import org.ece.blackrose.reporting.service.TableDownload;
import org.ece.blackrose.reporting.web.DocumentCalendarDtos.DocumentCalendarResponse;
import org.ece.blackrose.reporting.web.DocumentCalendarDtos.Subject;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * R.63 belge takvimi (P8-B8). Araç ve sürücü belgeleri yüzünden {@code REPORT_VIEW} + {@code
 * FLEET_VIEW} ister; iş yeri kapsamı serviste uygulanır. Dışa aktarım süzgeçli tüm satırları verir.
 */
@RestController
@RequestMapping("/api/v1/reports/document-calendar")
public class DocumentCalendarController {

  private static final String VIEW = "hasAuthority('REPORT_VIEW') and hasAuthority('FLEET_VIEW')";

  private final DocumentCalendarService calendar;

  public DocumentCalendarController(DocumentCalendarService calendar) {
    this.calendar = calendar;
  }

  /**
   * {@code from} boşsa alt sınır yok (süresi geçmişler dahil); {@code to} boşsa bugün + 60 gün.
   * {@code includeEmpty=true} takvimde satırı olmayan araç/sürücüleri de {@code emptySubjects}
   * olarak verir (çizelgede belgesiz araç satırı için).
   */
  @GetMapping
  @PreAuthorize(VIEW)
  DocumentCalendarResponse calendar(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) Subject subjectType,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) String search,
      @RequestParam(defaultValue = "false") boolean includeEmpty) {
    return calendar.calendar(
        new Filter(from, to, subjectType, companyId, branchId, search), includeEmpty);
  }

  @GetMapping("/export")
  @PreAuthorize(VIEW)
  ResponseEntity<byte[]> export(
      @RequestParam String format,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) Subject subjectType,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) String search) {
    TableDownload.requireFormat(format);
    return TableDownload.respond(
        calendar.table(new Filter(from, to, subjectType, companyId, branchId, search)),
        format,
        "belge-takvimi");
  }
}
