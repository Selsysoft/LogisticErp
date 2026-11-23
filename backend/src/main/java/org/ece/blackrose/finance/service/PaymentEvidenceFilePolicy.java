package org.ece.blackrose.finance.service;

import java.util.UUID;
import org.ece.blackrose.files.FileOwnerPolicy;
import org.ece.blackrose.finance.repository.PaymentEvidenceRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.stereotype.Component;

/**
 * Ödeme dekontu (P6-B5, DA 11.32): onay kutusundaki talebin ödeme izine ({@code PAYMENT_EVIDENCE})
 * dosya. Görüntüleme {@code FINANCE_VIEW}, yükleme/silme ödeme yetkilisi ({@code
 * FINANCE_PAYMENT_CREATE}); kapsam dışı iş yeri 403.
 */
@Component
public class PaymentEvidenceFilePolicy implements FileOwnerPolicy {

  public static final String OWNER_TYPE = "PAYMENT_EVIDENCE";

  private final PaymentEvidenceRepository evidences;
  private final BranchScopeService scope;

  public PaymentEvidenceFilePolicy(PaymentEvidenceRepository evidences, BranchScopeService scope) {
    this.evidences = evidences;
    this.scope = scope;
  }

  @Override
  public String ownerType() {
    return OWNER_TYPE;
  }

  @Override
  public String viewPermission() {
    return "FINANCE_VIEW";
  }

  @Override
  public String editPermission() {
    return "FINANCE_PAYMENT_CREATE";
  }

  @Override
  public boolean exists(UUID ownerId) {
    return evidences.existsByIdAndDeletedFalse(ownerId);
  }

  @Override
  public void requireAccess(UUID ownerId) {
    evidences.findById(ownerId).ifPresent(e -> scope.requireVisible(e.getBranchId()));
  }
}
