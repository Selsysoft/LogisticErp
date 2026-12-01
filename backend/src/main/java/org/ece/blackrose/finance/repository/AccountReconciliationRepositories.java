package org.ece.blackrose.finance.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.finance.domain.AccountReconciliation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Cari mutabakat formu (P3 K8): kayıt ve tarih sınırlı şirket × para birimi bakiyesi. */
public final class AccountReconciliationRepositories {

  private AccountReconciliationRepositories() {}

  public interface AccountReconciliationRepository
      extends JpaRepository<AccountReconciliation, UUID> {

    List<AccountReconciliation> findByAccountIdAndDeletedFalseOrderByAsOfDateDescCreatedAtDesc(
        UUID accountId);

    List<AccountReconciliation>
        findByAccountIdAndCompanyIdInAndDeletedFalseOrderByAsOfDateDescCreatedAtDesc(
            UUID accountId, Collection<UUID> companyIds);

    /**
     * Carinin şirketteki para birimi bakiyeleri (borç − alacak) belirtilen tarih dahil; saklı
     * bakiye yok. Yalnız cari defteri okunur: elden / kayıt dışı tutarlar defterde değildir.
     */
    @Query(
        value =
            """
            select t.currency as "currency",
                   coalesce(sum(case when t.direction = 'DEBIT' then t.amount else -t.amount end), 0)
                     as "balance"
            from account_transaction t
            where t.account_id = :accountId and t.company_id = :companyId
              and t.transaction_date <= :asOf and t.deleted = false
              and (cast(:currency as varchar) is null or t.currency = cast(:currency as varchar))
            group by t.currency
            order by t.currency
            """,
        nativeQuery = true)
    List<CurrencyBalance> balances(
        @Param("accountId") UUID accountId,
        @Param("companyId") UUID companyId,
        @Param("asOf") LocalDate asOf,
        @Param("currency") String currency);
  }

  /** {@link AccountReconciliationRepository#balances} satırı. */
  public interface CurrencyBalance {
    String getCurrency();

    BigDecimal getBalance();
  }
}
