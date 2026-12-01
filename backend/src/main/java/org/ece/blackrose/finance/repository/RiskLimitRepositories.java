package org.ece.blackrose.finance.repository;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.finance.domain.ApprovalTypes.RiskSubject;
import org.ece.blackrose.finance.domain.RiskLimitApproval;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Risk limiti (P3 K7): onay kaydı ve limit denetiminin bakiye sorgusu. */
public final class RiskLimitRepositories {

  private RiskLimitRepositories() {}

  public interface RiskLimitApprovalRepository extends JpaRepository<RiskLimitApproval, UUID> {

    Optional<RiskLimitApproval> findBySourceTypeAndSourceIdAndDeletedFalse(
        RiskSubject sourceType, UUID sourceId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select k from RiskLimitApproval k where k.id = :id and k.deleted = false")
    Optional<RiskLimitApproval> findForUpdate(@Param("id") UUID id);

    /**
     * Carinin şirket × para birimi bakiyesi (borç − alacak, alacak yönü artı); saklı bakiye yok,
     * tek sorgu. {@code excludeSourceType}/{@code excludeSourceId} verilen kaynağın defter satırı
     * sayılmaz (kesilmekte olan fatura tutarı ayrıca eklenir); hariç tutulacak yoksa nöbetçi değer
     * verilir.
     */
    @Query(
        value =
            """
            select t.company_id as "companyId", t.currency as "currency",
                   coalesce(sum(case when t.direction = 'DEBIT' then t.amount else -t.amount end), 0)
                     as "balance"
            from account_transaction t
            where t.account_id = :accountId and t.deleted = false
              and (t.source_id is distinct from :excludeSourceId
                   or t.source_type is distinct from :excludeSourceType)
            group by t.company_id, t.currency
            """,
        nativeQuery = true)
    List<RiskBalanceRow> balances(
        @Param("accountId") UUID accountId,
        @Param("excludeSourceType") String excludeSourceType,
        @Param("excludeSourceId") UUID excludeSourceId);
  }

  /** {@link RiskLimitApprovalRepository#balances} satırı. */
  public interface RiskBalanceRow {
    UUID getCompanyId();

    String getCurrency();

    BigDecimal getBalance();
  }
}
