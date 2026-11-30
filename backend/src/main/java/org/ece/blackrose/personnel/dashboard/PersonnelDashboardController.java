package org.ece.blackrose.personnel.dashboard;

import java.util.List;
import java.util.UUID;
import org.ece.blackrose.personnel.dashboard.PersonnelDashboardDtos.PersonnelDashboardResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Personel panosu (P11-B3): PERSONNEL_VIEW; mali alanlar PAYROLL_VIEW yoksa null. */
@RestController
@RequestMapping("/api/v1/personnel")
public class PersonnelDashboardController {

  private static final String VIEW = "hasAuthority('PERSONNEL_VIEW')";

  private final PersonnelDashboardService dashboard;

  public PersonnelDashboardController(PersonnelDashboardService dashboard) {
    this.dashboard = dashboard;
  }

  @GetMapping("/dashboard")
  @PreAuthorize(VIEW)
  PersonnelDashboardResponse dashboard(
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) List<UUID> branchId) {
    return dashboard.dashboard(companyId, branchId);
  }
}
