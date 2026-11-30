package org.ece.blackrose.saas.service;

import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.saas.domain.TenantPayment;
import org.ece.blackrose.saas.repository.SaasRepositories.TenantPaymentRepository;
import org.ece.blackrose.saas.web.SaasDtos.RecordTenantPaymentRequest;
import org.ece.blackrose.tenant.domain.Tenant;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Kiracı kartındaki elle son ödeme kaydı (P12-B2). Ödeme sağlayıcısı ve fatura yoktur. */
@Service
public class TenantPaymentService {

  private final TenantRepository tenants;
  private final TenantPaymentRepository payments;
  private final AuditService audit;

  public TenantPaymentService(
      TenantRepository tenants, TenantPaymentRepository payments, AuditService audit) {
    this.tenants = tenants;
    this.payments = payments;
    this.audit = audit;
  }

  @Transactional(readOnly = true)
  public List<TenantPayment> list(UUID tenantId) {
    tenant(tenantId);
    return payments.findByTenantIdOrderByPaidOnDescCreatedAtDesc(tenantId);
  }

  @Transactional
  public TenantPayment record(UUID tenantId, RecordTenantPaymentRequest request) {
    Tenant tenant = tenant(tenantId);
    TenantPayment saved =
        payments.save(
            new TenantPayment(
                tenantId, request.paidOn(), request.amount(), request.currency(), request.note()));
    audit.record(
        AuditEvent.TENANT_PAYMENT_RECORDED,
        tenant.getCode(),
        "%s %s %s"
            .formatted(request.paidOn(), request.amount().toPlainString(), request.currency()));
    return saved;
  }

  private Tenant tenant(UUID id) {
    return tenants
        .findById(id)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND", "Firma bulunamadı."));
  }
}
