package org.ece.blackrose.reporting.subscription;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.reporting.subscription.ReportSubscriptionDtos.SubscribableReport;
import org.ece.blackrose.reporting.subscription.ReportSubscriptionDtos.SubscriptionRequest;
import org.ece.blackrose.reporting.subscription.ReportSubscriptionDtos.SubscriptionResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Oturumdaki kullanıcının zamanlanmış rapor e-postası abonelikleri (DA R.86). Abonelik açabilmek
 * için en az bir rapor izni gerekir ({@code REPORT_VIEW} ya da {@code FINANCE_VIEW}); raporun kendi
 * izinleri serviste denetlenir (403 {@code REPORT_NOT_ALLOWED}). Başkasının aboneliği 404.
 */
@RestController
@RequestMapping("/api/v1/me/report-subscriptions")
public class ReportSubscriptionController {

  private static final String READER = "hasAnyAuthority('REPORT_VIEW', 'FINANCE_VIEW')";

  private final ReportSubscriptionService service;

  public ReportSubscriptionController(ReportSubscriptionService service) {
    this.service = service;
  }

  @GetMapping
  @PreAuthorize(READER)
  List<SubscriptionResponse> list() {
    return service.mine();
  }

  @GetMapping("/reports")
  @PreAuthorize(READER)
  List<SubscribableReport> reports() {
    return service.subscribable();
  }

  @PostMapping
  @PreAuthorize(READER)
  @ResponseStatus(HttpStatus.CREATED)
  SubscriptionResponse create(@Valid @RequestBody SubscriptionRequest request) {
    return service.create(request);
  }

  @PutMapping("/{id}")
  @PreAuthorize(READER)
  SubscriptionResponse update(
      @PathVariable UUID id, @Valid @RequestBody SubscriptionRequest request) {
    return service.update(id, request);
  }

  @DeleteMapping("/{id}")
  @PreAuthorize(READER)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void delete(@PathVariable UUID id) {
    service.delete(id);
  }
}
