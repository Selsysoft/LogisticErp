package org.ece.blackrose.finance.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.finance.domain.AccountTransaction;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Müşteri Alacakları özeti (P9-Z1; ZTO AccountCredits/Index). Hareket türü ({@code kind}) ve
 * işareti cari defterinin ortak türetimiyle ({@link FinanceRepositories#KIND}, {@link
 * FinanceRepositories#SIGN}): ters kayıt ve taşıma çıkışı kendi türünde eksi sayılır, böylece kayıt
 * sayısı ve toplamlar canlı alacakları verir. Döviz çevirmenin alacak kapatan bacağı ({@code
 * FX_CONVERSION_OUT/IN} alacak yönlü satırı) tahsilat tarafında sayılır: çevrilen dövizin alacağı
 * düşer, yeni dövizinki borç yönlü bacakla artar. Yalnız müşteri carileri ve en az bir alacak
 * satırı olanlar; satır = cari × para birimi.
 */
public interface CustomerReceivableRepository extends Repository<AccountTransaction, UUID> {

  @Query(
      value =
          """
          select k.account_id as "accountId", k.code as "accountCode", k.name as "accountName",
                 k.currency as "currency",
                 coalesce(sum(case when k.kind = 'RECEIVABLE' then k.sign else 0 end), 0)
                   as "recordCount",
                 coalesce(sum(case when k.kind = 'RECEIVABLE' then k.sign * k.amount else 0 end),
                   0) as "receivableTotal",
                 coalesce(sum(case when k.kind = 'COLLECTION'
                   or (k.kind = 'DEBT' and k.base_type in ('FX_CONVERSION_OUT', 'FX_CONVERSION_IN'))
                   then k.sign * k.amount else 0 end), 0) as "collectionTotal",
                 min(case when k.kind = 'RECEIVABLE' and k.sign = 1 then k.transaction_date end)
                   as "firstDate",
                 max(case when k.kind = 'RECEIVABLE' and k.sign = 1 then k.transaction_date end)
                   as "lastDate"
          from (
            select t.account_id, a.code, a.name, t.currency, t.transaction_date, t.amount,
          """
              + FinanceRepositories.KIND
              + " as kind, "
              + FinanceRepositories.BASE_TYPE
              + " as base_type, "
              + FinanceRepositories.SIGN
              + " as sign from account_transaction t"
              + " join account a on a.id = t.account_id and a.type = 'CUSTOMER'"
              + " and a.deleted = false "
              + FinanceRepositories.KIND_JOINS
              + """
            where t.deleted = false
              and (:allCompanies = true or t.company_id = :companyId)
              and (:allBranches = true or t.branch_id in (:branchIds))
          ) k
          group by k.account_id, k.code, k.name, k.currency
          having sum(case when k.kind = 'RECEIVABLE' then 1 else 0 end) > 0
          order by k.name, k.code, k.currency
          """,
      nativeQuery = true)
  List<CustomerReceivableRow> summary(
      @Param("allCompanies") boolean allCompanies,
      @Param("companyId") UUID companyId,
      @Param("allBranches") boolean allBranches,
      @Param("branchIds") Collection<UUID> branchIds);

  /** Özet satırı (native projeksiyon). */
  interface CustomerReceivableRow {
    UUID getAccountId();

    String getAccountCode();

    String getAccountName();

    String getCurrency();

    Long getRecordCount();

    BigDecimal getReceivableTotal();

    BigDecimal getCollectionTotal();

    LocalDate getFirstDate();

    LocalDate getLastDate();
  }
}
