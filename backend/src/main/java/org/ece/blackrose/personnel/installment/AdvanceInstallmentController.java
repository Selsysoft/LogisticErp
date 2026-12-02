package org.ece.blackrose.personnel.installment;

import jakarta.validation.Valid;
import java.util.UUID;
import org.ece.blackrose.personnel.installment.InstallmentDtos.InstallmentCloseRequest;
import org.ece.blackrose.personnel.installment.InstallmentDtos.InstallmentPlanRequest;
import org.ece.blackrose.personnel.installment.InstallmentDtos.InstallmentPlanResponse;
import org.ece.blackrose.personnel.installment.InstallmentDtos.PayrollOffsetHintsResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Taksitli avans planı ve maaş ödemesi mahsup önerisi uçları (K9, 9.19 + 9.9). */
@RestController
public class AdvanceInstallmentController {

  private static final String READ =
      "hasAnyAuthority('FLEET_EDIT', 'FINANCE_APPROVE', 'FINANCE_PAYMENT_CREATE', 'PAYROLL_VIEW')";
  private static final String WRITE = "hasAnyAuthority('FINANCE_APPROVE', 'PAYROLL_MANAGE')";
  private static final String PAYROLL_VIEW = "hasAuthority('PAYROLL_VIEW')";

  private static final String BASE = "/api/v1/fleet/advance-requests/{id}/installments";

  private final AdvanceInstallmentService service;

  public AdvanceInstallmentController(AdvanceInstallmentService service) {
    this.service = service;
  }

  @GetMapping(BASE)
  @PreAuthorize(READ)
  InstallmentPlanResponse getInstallmentPlan(@PathVariable UUID id) {
    return service.get(id);
  }

  /** Kalan tutarın planı; plan değişikliğinde mahsup edilmiş kısım korunur. */
  @PutMapping(BASE)
  @PreAuthorize(WRITE)
  InstallmentPlanResponse saveInstallmentPlan(
      @PathVariable UUID id, @Valid @RequestBody InstallmentPlanRequest request) {
    return service.save(id, request);
  }

  @PostMapping(BASE + "/close-early")
  @PreAuthorize(WRITE)
  InstallmentPlanResponse closeInstallmentPlanEarly(
      @PathVariable UUID id, @Valid @RequestBody InstallmentCloseRequest request) {
    return service.closeEarly(id, request);
  }

  @GetMapping("/api/v1/personnel/payroll/offset-hints")
  @PreAuthorize(PAYROLL_VIEW)
  PayrollOffsetHintsResponse payrollOffsetHints(
      @RequestParam UUID personnelId, @RequestParam String period) {
    return service.hints(personnelId, period);
  }
}
