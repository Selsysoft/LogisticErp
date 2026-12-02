package org.ece.blackrose.personnel.timesheet;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.personnel.timesheet.TimesheetDtos.TimesheetDayRequest;
import org.ece.blackrose.personnel.timesheet.TimesheetDtos.TimesheetDayResponse;
import org.ece.blackrose.personnel.timesheet.TimesheetDtos.TimesheetResponse;
import org.ece.blackrose.personnel.timesheet.TimesheetDtos.TimesheetRowResponse;
import org.ece.blackrose.personnel.timesheet.TimesheetTypes.TimesheetCode;
import org.ece.blackrose.reporting.service.ExportBranding;
import org.ece.blackrose.reporting.service.TableDownload;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Aylık puantaj uçları (K9, 9.10): ay ızgarası, gün yazma/kaldırma ve Excel/CSV/PDF dökümü ({@link
 * TableDownload}; hücreler {@code TableExporter} formül kaçışından geçer).
 */
@RestController
@RequestMapping("/api/v1/personnel/timesheet")
public class TimesheetController {

  private static final String VIEW = "hasAuthority('PERSONNEL_VIEW')";
  private static final String EDIT = "hasAuthority('PERSONNEL_EDIT')";

  /** Dökümdeki gün kısaltmaları (Excel sütununa sığsın). */
  static String shortCode(TimesheetCode code) {
    if (code == null) {
      return null;
    }
    return switch (code) {
      case WORKED -> "Ç";
      case ON_TRIP -> "S";
      case PAID_LEAVE -> "Üİ";
      case UNPAID_LEAVE -> "ÜSİ";
      case SICK -> "R";
      case ABSENT -> "G";
      case OFF -> "T";
    };
  }

  private static final List<TimesheetCode> TOTAL_COLUMNS = List.of(TimesheetCode.values());

  private final TimesheetService service;
  private final ExportBranding branding;

  public TimesheetController(TimesheetService service, ExportBranding branding) {
    this.service = service;
    this.branding = branding;
  }

  @GetMapping
  @PreAuthorize(VIEW)
  TimesheetResponse timesheetMonth(
      @RequestParam String month,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) String search) {
    return service.month(month, branchId, search);
  }

  @PutMapping("/{driverId}/{date}")
  @PreAuthorize(EDIT)
  TimesheetDayResponse setTimesheetDay(
      @PathVariable UUID driverId,
      @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @Valid @RequestBody TimesheetDayRequest request) {
    return service.set(driverId, date, request);
  }

  @DeleteMapping("/{driverId}/{date}")
  @PreAuthorize(EDIT)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void clearTimesheetDay(
      @PathVariable UUID driverId,
      @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    service.clear(driverId, date);
  }

  /** Ayın dökümü ({@code format=xlsx|csv|pdf}); ekranla aynı süzgeç ve kapsam. */
  @GetMapping("/export")
  @PreAuthorize(VIEW)
  ResponseEntity<byte[]> exportTimesheet(
      @RequestParam String month,
      @RequestParam String format,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) String search) {
    TableDownload.requireFormat(format);
    TimesheetResponse sheet = service.month(month, branchId, search);
    List<String> headers = new ArrayList<>(List.of("Kod", "Sürücü", "İş yeri"));
    for (int day = 1; day <= sheet.dayCount(); day++) {
      headers.add(String.valueOf(day));
    }
    TOTAL_COLUMNS.forEach(code -> headers.add(shortCode(code)));
    List<List<Object>> rows = new ArrayList<>();
    for (TimesheetRowResponse row : sheet.rows()) {
      List<Object> cells = new ArrayList<>();
      cells.add(row.driverCode());
      cells.add(row.driverName());
      cells.add(row.branchName());
      row.days().forEach(d -> cells.add(shortCode(d.code())));
      TOTAL_COLUMNS.forEach(code -> cells.add(row.totals().getOrDefault(code, 0)));
      rows.add(cells);
    }
    Table table =
        new Table(
            "Aylık puantaj " + sheet.month(),
            "Ç çalıştı · S seferde · Üİ ücretli izin · ÜSİ ücretsiz izin · R rapor · G gelmedi"
                + " · T tatil",
            headers,
            rows);
    return TableDownload.respond(
        branding.brand(table, null, ExportBranding.summary("Ay", sheet.month(), "Arama", search)),
        format,
        "puantaj-" + sheet.month());
  }
}
