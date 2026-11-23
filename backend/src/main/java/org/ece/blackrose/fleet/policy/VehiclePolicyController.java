package org.ece.blackrose.fleet.policy;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.fleet.policy.VehiclePolicyDtos.CreatePolicyRequest;
import org.ece.blackrose.fleet.policy.VehiclePolicyDtos.PolicyAllocationResponse;
import org.ece.blackrose.fleet.policy.VehiclePolicyDtos.PolicyResponse;
import org.ece.blackrose.fleet.policy.VehiclePolicyDtos.ReversePolicyRequest;
import org.ece.blackrose.fleet.policy.VehiclePolicyDtos.TerminatePolicyRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Poliçe, MTV ve aylara dağıtım (P7-B6). Okuma FLEET_VIEW, yazma FLEET_EDIT; iş yeri kapsamı
 * serviste.
 */
@RestController
@RequestMapping("/api/v1/fleet")
public class VehiclePolicyController {

  private static final String VIEW = "hasAuthority('FLEET_VIEW')";
  private static final String EDIT = "hasAuthority('FLEET_EDIT')";

  private final VehiclePolicyService service;
  private final PolicyAllocationService allocation;

  public VehiclePolicyController(VehiclePolicyService service, PolicyAllocationService allocation) {
    this.service = service;
    this.allocation = allocation;
  }

  @GetMapping("/vehicles/{id}/policies")
  @PreAuthorize(VIEW)
  List<PolicyResponse> list(@PathVariable UUID id) {
    return service.list(id);
  }

  @PostMapping("/vehicles/{id}/policies")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  PolicyResponse create(@PathVariable UUID id, @Valid @RequestBody CreatePolicyRequest request) {
    return service.create(id, request);
  }

  /** Yıllık poliçe/MTV giderinin gün oranıyla aylara dağıtımı (sorguda; saklanmaz). */
  @GetMapping("/vehicles/{id}/policy-allocation")
  @PreAuthorize(VIEW)
  PolicyAllocationResponse allocation(@PathVariable UUID id, @RequestParam int year) {
    return allocation.forYear(id, year);
  }

  /** Fesih (araç satıldı/pasife alındı); finans yazmaz. */
  @PostMapping("/policies/{id}/terminate")
  @PreAuthorize(EDIT)
  PolicyResponse terminate(
      @PathVariable UUID id, @Valid @RequestBody TerminatePolicyRequest request) {
    return service.terminate(id, request.date());
  }

  /** İptal: masraf ters kayıtla kapanır, yenilenen belge kaldırılır. */
  @PostMapping("/policies/{id}/reverse")
  @PreAuthorize(EDIT)
  PolicyResponse reverse(
      @PathVariable UUID id, @Valid @RequestBody(required = false) ReversePolicyRequest request) {
    return service.reverse(id, request == null ? null : request.date());
  }
}
