package org.ece.blackrose.driverapp.reconciliation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.driverapp.reconciliation.ReconciliationService.AnswerBody;
import org.ece.blackrose.driverapp.reconciliation.ReconciliationService.Mine;
import org.ece.blackrose.driverapp.reconciliation.ReconciliationService.OfficeView;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ayrılış mutabakatı (sofor.md SFR-F11). Şoför uçları DRIVER_APP; ofiste görüntüleme FLEET_VIEW,
 * isteme FLEET_EDIT (Filo Müdürü; PATRON tüm izinlere sahiptir — A-4).
 */
@RestController
public class ReconciliationController {

  private static final String DRIVER = "hasAuthority('DRIVER_APP')";

  public record ReconciliationRequestBody(@Size(max = 1000) String note) {}

  private final ReconciliationService service;

  public ReconciliationController(ReconciliationService service) {
    this.service = service;
  }

  @GetMapping("/api/v1/driver/reconciliation")
  @PreAuthorize(DRIVER)
  Mine mine() {
    return service.mine();
  }

  @PostMapping("/api/v1/driver/reconciliation")
  @PreAuthorize(DRIVER)
  Mine answer(@Valid @RequestBody AnswerBody body) {
    return service.answer(body);
  }

  @GetMapping("/api/v1/fleet/reconciliations")
  @PreAuthorize("hasAuthority('FLEET_VIEW')")
  List<OfficeView> open() {
    return service.open();
  }

  @GetMapping("/api/v1/fleet/drivers/{id}/reconciliation")
  @PreAuthorize("hasAuthority('FLEET_VIEW')")
  OfficeView forDriver(@PathVariable UUID id) {
    return service.forDriver(id);
  }

  @PostMapping("/api/v1/fleet/drivers/{id}/reconciliation")
  @PreAuthorize("hasAuthority('FLEET_EDIT')")
  OfficeView request(@PathVariable UUID id, @Valid @RequestBody ReconciliationRequestBody body) {
    return service.request(id, body.note());
  }
}
