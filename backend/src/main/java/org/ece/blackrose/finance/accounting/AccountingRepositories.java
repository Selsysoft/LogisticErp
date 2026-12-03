package org.ece.blackrose.finance.accounting;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Muhasebe aktarımı depoları (DA 13.1/13.10). */
public final class AccountingRepositories {

  private AccountingRepositories() {}

  public interface AccountingMappingRepository
      extends JpaRepository<AccountingAccountMapping, UUID> {

    List<AccountingAccountMapping> findByCompanyIdOrderBySourceKind(UUID companyId);

    Optional<AccountingAccountMapping> findByCompanyIdAndSourceKind(
        UUID companyId, String sourceKind);
  }
}
