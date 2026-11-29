package org.ece.blackrose.finance.service;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.finance.repository.CustomerReceivableRepository;
import org.ece.blackrose.finance.web.CustomerReceivableDtos.CustomerReceivableRowResponse;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Müşteri Alacakları özeti (P9-Z1). Salt okuma; kullanıcının iş yeri kapsamına ve istenen şirket/iş
 * yerlerine göre süzülür ({@link BranchScopeService#filter}).
 */
@Service
public class CustomerReceivableService {

  private final CustomerReceivableRepository repository;
  private final BranchScopeService scope;

  public CustomerReceivableService(
      CustomerReceivableRepository repository, BranchScopeService scope) {
    this.repository = repository;
    this.scope = scope;
  }

  @Transactional(readOnly = true)
  public List<CustomerReceivableRowResponse> summary(UUID companyId, Collection<UUID> branchIds) {
    BranchFilter filter = scope.filter(companyId, branchIds);
    return repository
        .summary(
            filter.companyId() == null,
            filter.companyId() == null ? BranchFilter.NONE : filter.companyId(),
            filter.allBranches(),
            filter.branchIds())
        .stream()
        .map(
            row ->
                new CustomerReceivableRowResponse(
                    row.getAccountId(),
                    row.getAccountCode(),
                    row.getAccountName(),
                    row.getCurrency(),
                    row.getRecordCount(),
                    row.getReceivableTotal(),
                    row.getCollectionTotal(),
                    row.getReceivableTotal().subtract(row.getCollectionTotal()),
                    row.getFirstDate(),
                    row.getLastDate()))
        .toList();
  }
}
