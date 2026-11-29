package org.ece.blackrose.finance.web;

import java.util.List;
import java.util.UUID;
import org.ece.blackrose.finance.service.CustomerReceivableService;
import org.ece.blackrose.finance.web.CustomerReceivableDtos.CustomerReceivableRowResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Müşteri Alacakları (P9-Z1; ZTO AccountCredits/Index) okuma ucu. */
@RestController
@RequestMapping("/api/v1/finance")
public class CustomerReceivableController {

  private static final String VIEW = "hasAuthority('FINANCE_VIEW')";

  private final CustomerReceivableService receivables;

  public CustomerReceivableController(CustomerReceivableService receivables) {
    this.receivables = receivables;
  }

  /** Müşteri carisi × para birimi özeti; iş yeri kapsamına göre süzülür. */
  @GetMapping("/customer-receivables")
  @PreAuthorize(VIEW)
  List<CustomerReceivableRowResponse> summary(
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) List<UUID> branchIds) {
    return receivables.summary(companyId, branchIds);
  }
}
