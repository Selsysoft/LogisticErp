package org.ece.blackrose.finance.accounting;

import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.accounting.AccountingDtos.MappingRequest;
import org.ece.blackrose.finance.accounting.AccountingDtos.MappingResponse;
import org.ece.blackrose.finance.accounting.AccountingDtos.MappingUpdateRequest;
import org.ece.blackrose.finance.accounting.AccountingRepositories.AccountingMappingRepository;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Hesap planı eşlemesi (DA 13.10): şirket başına hareket türü → hesap kodu. Şirket kullanıcının
 * kapsamında olmalıdır; aynı şirkette tür tekildir (409 {@code MAPPING_EXISTS}). Eşleme bir finans
 * ayarıdır: değişiklik ve silme {@link AuditEvent#FINANCE_SETTINGS_UPDATED} ile denetime yazılır.
 */
@Service
public class AccountingMappingService {

  private final AccountingMappingRepository mappings;
  private final BranchScopeService scope;
  private final AuditService audit;

  public AccountingMappingService(
      AccountingMappingRepository mappings, BranchScopeService scope, AuditService audit) {
    this.mappings = mappings;
    this.scope = scope;
    this.audit = audit;
  }

  @Transactional(readOnly = true)
  public List<MappingResponse> list(UUID companyId) {
    scope.requireCompanyVisible(companyId);
    return mappings.findByCompanyIdOrderBySourceKind(companyId).stream()
        .map(MappingResponse::of)
        .toList();
  }

  @Transactional
  public MappingResponse create(MappingRequest request) {
    scope.requireCompanyVisible(request.companyId());
    requireFree(request.companyId(), request.sourceKind(), null);
    AccountingAccountMapping mapping =
        new AccountingAccountMapping(request.companyId(), request.sourceKind());
    mapping.update(
        request.sourceKind(), request.accountCode().trim(), blankToNull(request.accountName()));
    mappings.save(mapping);
    record(mapping, "created");
    return MappingResponse.of(mapping);
  }

  @Transactional
  public MappingResponse update(UUID id, MappingUpdateRequest request) {
    AccountingAccountMapping mapping = visible(id);
    requireFree(mapping.getCompanyId(), request.sourceKind(), id);
    mapping.update(
        request.sourceKind(), request.accountCode().trim(), blankToNull(request.accountName()));
    record(mapping, "updated");
    return MappingResponse.of(mapping);
  }

  @Transactional
  public void delete(UUID id) {
    AccountingAccountMapping mapping = visible(id);
    mapping.markDeleted();
    record(mapping, "deleted");
  }

  private AccountingAccountMapping visible(UUID id) {
    AccountingAccountMapping mapping =
        mappings.findById(id).orElseThrow(AccountingMappingService::notFound);
    if (!scope.visibleCompanyIds().contains(mapping.getCompanyId())) {
      throw notFound();
    }
    return mapping;
  }

  private void requireFree(UUID companyId, String kind, UUID self) {
    mappings
        .findByCompanyIdAndSourceKind(companyId, kind)
        .filter(existing -> !existing.getId().equals(self))
        .ifPresent(
            existing -> {
              throw new BusinessException(
                  HttpStatus.CONFLICT,
                  "MAPPING_EXISTS",
                  "Bu hareket türü için şirkette zaten bir hesap eşlemesi var.");
            });
  }

  private void record(AccountingAccountMapping mapping, String action) {
    audit.record(
        AuditEvent.FINANCE_SETTINGS_UPDATED,
        "ACCOUNTING_MAPPING:" + mapping.getId(),
        action + " " + mapping.getSourceKind() + " -> " + mapping.getAccountCode());
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private static BusinessException notFound() {
    return new BusinessException(
        HttpStatus.NOT_FOUND, "MAPPING_NOT_FOUND", "Hesap eşlemesi bulunamadı.");
  }
}
