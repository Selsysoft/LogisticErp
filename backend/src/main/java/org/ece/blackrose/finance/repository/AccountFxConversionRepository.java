package org.ece.blackrose.finance.repository;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.finance.domain.AccountFxConversion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Cari döviz çevirme belgeleri (V84, P9-B7). */
public interface AccountFxConversionRepository extends JpaRepository<AccountFxConversion, UUID> {

  Optional<AccountFxConversion> findByIdempotencyKey(String idempotencyKey);

  Optional<AccountFxConversion> findByIdAndDeletedFalse(UUID id);

  /** İptalde belge kilidi (eşzamanlı iki iptal tek ters kayıt). */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select c from AccountFxConversion c where c.id = :id and c.deleted = false")
  Optional<AccountFxConversion> findForUpdate(@Param("id") UUID id);

  /** Carinin şirket × para birimi bakiyesi (borç − alacak), tüm tarihler; saklı bakiye yok. */
  @Query(
      "select coalesce(sum(case when t.direction ="
          + " org.ece.blackrose.finance.domain.FinanceTypes.Direction.DEBIT"
          + " then t.amount else -t.amount end), 0) from AccountTransaction t"
          + " where t.accountId = :accountId and t.companyId = :companyId"
          + " and t.currency = :currency and t.deleted = false")
  BigDecimal balance(
      @Param("accountId") UUID accountId,
      @Param("companyId") UUID companyId,
      @Param("currency") String currency);
}
