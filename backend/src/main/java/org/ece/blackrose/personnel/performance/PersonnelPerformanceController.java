package org.ece.blackrose.personnel.performance;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.personnel.performance.PerformanceDtos.PerformanceReport;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Maaş performansı raporu (P11-B3, R.41): PERSONNEL_VIEW; ciro/kâr FINANCIAL_VIEW, ücret alanları
 * PAYROLL_VIEW yoksa null.
 */
@RestController
@RequestMapping("/api/v1/personnel")
public class PersonnelPerformanceController {

  private static final String VIEW = "hasAuthority('PERSONNEL_VIEW')";

  private final PersonnelPerformanceService performance;

  public PersonnelPerformanceController(PersonnelPerformanceService performance) {
    this.performance = performance;
  }

  @GetMapping("/performance")
  @PreAuthorize(VIEW)
  PerformanceReport report(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) String search) {
    return performance.report(from, to, companyId, branchId, search);
  }
}
