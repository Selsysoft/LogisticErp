package org.ece.blackrose.personnel.deduction;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.personnel.deduction.DeductionDtos.DriverDeductionRequest;
import org.ece.blackrose.personnel.deduction.DeductionDtos.DriverDeductionResponse;
import org.ece.blackrose.personnel.deduction.DeductionDtos.DriverDeductionReverseRequest;
import org.ece.blackrose.personnel.deduction.DeductionDtos.StandingDeductionRequest;
import org.ece.blackrose.personnel.deduction.DeductionDtos.StandingDeductionResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * K9 kesinti uçları: sürücü kesintisi (haciz/icra; sürücü carisine borç, isteğe bağlı ödemeyle) ve
 * personel kartındaki sürekli kesinti bilgisi (yalnız hatırlatma).
 */
@RestController
public class DeductionController {

  private static final String READ =
      "hasAnyAuthority('FLEET_EDIT', 'FINANCE_APPROVE', 'FINANCE_PAYMENT_CREATE', 'PAYROLL_VIEW')";
  private static final String WRITE = "hasAnyAuthority('FINANCE_PAYMENT_CREATE', 'PAYROLL_MANAGE')";
  private static final String PERSONNEL_VIEW = "hasAuthority('PERSONNEL_VIEW')";
  private static final String PERSONNEL_EDIT = "hasAuthority('PERSONNEL_EDIT')";

  private final DriverDeductionService deductions;
  private final StandingDeductionService standing;

  public DeductionController(DriverDeductionService deductions, StandingDeductionService standing) {
    this.deductions = deductions;
    this.standing = standing;
  }

  @GetMapping("/api/v1/fleet/drivers/{id}/deductions")
  @PreAuthorize(READ)
  List<DriverDeductionResponse> listDriverDeductions(@PathVariable UUID id) {
    return deductions.list(id);
  }

  /** {@code fundAccountId} verilirse ödeme izni ({@code FINANCE_PAYMENT_CREATE}) gerekir. */
  @PostMapping("/api/v1/fleet/drivers/{id}/deductions")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(WRITE)
  DriverDeductionResponse createDriverDeduction(
      @PathVariable UUID id,
      @Valid @RequestBody DriverDeductionRequest request,
      @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey) {
    return deductions.create(id, request, idempotencyKey);
  }

  @PostMapping("/api/v1/fleet/driver-deductions/{id}/reverse")
  @PreAuthorize(WRITE)
  DriverDeductionResponse reverseDriverDeduction(
      @PathVariable UUID id, @Valid @RequestBody DriverDeductionReverseRequest request) {
    return deductions.reverse(id, request);
  }

  @GetMapping("/api/v1/personnel/{id}/standing-deductions")
  @PreAuthorize(PERSONNEL_VIEW)
  List<StandingDeductionResponse> listStandingDeductions(@PathVariable UUID id) {
    return standing.list(id);
  }

  @PostMapping("/api/v1/personnel/{id}/standing-deductions")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(PERSONNEL_EDIT)
  StandingDeductionResponse createStanding(
      @PathVariable UUID id, @Valid @RequestBody StandingDeductionRequest request) {
    return standing.create(id, request);
  }

  @PutMapping("/api/v1/personnel/standing-deductions/{id}")
  @PreAuthorize(PERSONNEL_EDIT)
  StandingDeductionResponse updateStanding(
      @PathVariable UUID id, @Valid @RequestBody StandingDeductionRequest request) {
    return standing.update(id, request);
  }
}
