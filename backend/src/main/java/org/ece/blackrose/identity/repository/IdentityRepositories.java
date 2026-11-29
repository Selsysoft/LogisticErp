package org.ece.blackrose.identity.repository;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.identity.domain.AuditLog;
import org.ece.blackrose.identity.domain.RefreshToken;
import org.ece.blackrose.identity.domain.RevokedAccessToken;
import org.ece.blackrose.identity.domain.Role;
import org.ece.blackrose.identity.domain.SaasAdmin;
import org.ece.blackrose.identity.domain.SaasRevokedToken;
import org.ece.blackrose.identity.domain.UserAccount;
import org.ece.blackrose.identity.domain.UserBranch;
import org.ece.blackrose.identity.domain.UserStatus;
import org.ece.blackrose.identity.domain.UserToken;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public final class IdentityRepositories {

  private IdentityRepositories() {}

  public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    Optional<UserAccount> findByEmail(String email);

    /** Kullanıcı kodu büyük harfle saklanır (P9-B6). */
    Optional<UserAccount> findByUserCode(String userCode);

    /** Kayıt izi adları (P6-B2): birçok e-posta tek sorguda. */
    List<UserAccount> findByEmailIn(Collection<String> emails);

    /**
     * Yönetici 2FA sıfırlaması: TOTP kapanır, kilit açılır, açık oturumlar geçersizleşir. Hedefli
     * UPDATE: girişte okunmuş bayat kayıt {@code token_version} artışını ezemez (@DynamicUpdate).
     */
    @Modifying(flushAutomatically = true)
    @Transactional
    @Query(
        """
        update UserAccount u
           set u.totpSecret = null, u.totpEnabled = false, u.totpLastStep = null,
               u.loginLock.failedLoginCount = 0, u.loginLock.lockedUntil = null,
               u.tokenVersion = u.tokenVersion + 1, u.updatedAt = :now
         where u.id = :id
        """)
    int resetTwoFactor(@Param("id") UUID id, @Param("now") Instant now);

    /** Açık erişim token'larını geçersiz kılar; artış veritabanında yapılır, ezilmez. */
    @Modifying(flushAutomatically = true)
    @Transactional
    @Query("update UserAccount u set u.tokenVersion = u.tokenVersion + 1 where u.id = :id")
    int incrementTokenVersion(@Param("id") UUID id);

    List<UserAccount> findByStatus(UserStatus status);

    @Query(
        """
        select count(distinct u) from UserAccount u join u.roles r
        where r.code = 'PATRON'
          and u.status = org.ece.blackrose.identity.domain.UserStatus.ACTIVE
        """)
    long countActiveOwners();

    /** Kapatılmamış patron sayısı; davet edilmiş (henüz şifre belirlememiş) patron da sayılır. */
    @Query(
        """
        select count(distinct u) from UserAccount u join u.roles r
        where r.code = 'PATRON'
          and u.status <> org.ece.blackrose.identity.domain.UserStatus.DISABLED
        """)
    long countUsableOwners();

    @Query("select count(u) from UserAccount u join u.roles r where r.id = :roleId")
    long countByRole(@Param("roleId") UUID roleId);

    /**
     * LIMITED yöneticinin görebildiği kullanıcılar: kendisi ve tüm iş yerleri yöneticinin
     * kapsamında olan LIMITED kullanıcılar.
     */
    @Query(
        """
        select u from UserAccount u
        where u.id = :self
           or (u.branchScope = org.ece.blackrose.identity.domain.BranchScope.LIMITED
               and exists (select 1 from UserBranch b where b.userId = u.id)
               and not exists (select 1 from UserBranch b
                               where b.userId = u.id and b.branchId not in :allowed))
        """)
    Page<UserAccount> findManageable(
        @Param("self") UUID self, @Param("allowed") Collection<UUID> allowed, Pageable pageable);
  }

  public interface UserBranchRepository extends JpaRepository<UserBranch, UserBranch.Key> {

    @Query("select u.branchId from UserBranch u where u.userId = :id")
    List<UUID> branchIdsOf(@Param("id") UUID id);

    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query("delete from UserBranch u where u.userId = :id")
    void deleteByUserId(@Param("id") UUID id);

    @Query("select count(u) > 0 from UserBranch u where u.branchId = :id")
    boolean existsByBranchId(@Param("id") UUID id);
  }

  public interface RoleRepository extends JpaRepository<Role, UUID> {

    Optional<Role> findByCode(String code);
  }

  public interface SaasAdminRepository extends JpaRepository<SaasAdmin, UUID> {

    Optional<SaasAdmin> findByEmail(String email);

    List<SaasAdmin> findByActiveTrue();

    /**
     * 2FA'yı kapatır, kilidi açar, açık oturumları geçersiz kılar. Hedefli UPDATE: aynı anda
     * girişte okunmuş bayat kayıt {@code token_version} artışını ezemez (@DynamicUpdate).
     */
    @Modifying(flushAutomatically = true)
    @Transactional
    @Query(
        """
        update SaasAdmin a
           set a.totpSecret = null, a.totpEnabled = false, a.totpLastStep = null,
               a.loginLock.failedLoginCount = 0, a.loginLock.lockedUntil = null,
               a.tokenVersion = a.tokenVersion + 1, a.updatedAt = :now
         where a.id = :id
        """)
    int resetTwoFactor(@Param("id") UUID id, @Param("now") Instant now);

    /** Şifreyi değiştirir, kilidi açar, açık oturumları geçersiz kılar (hedefli UPDATE). */
    @Modifying(flushAutomatically = true)
    @Transactional
    @Query(
        """
        update SaasAdmin a
           set a.passwordHash = :hash,
               a.loginLock.failedLoginCount = 0, a.loginLock.lockedUntil = null,
               a.tokenVersion = a.tokenVersion + 1, a.updatedAt = :now
         where a.id = :id
        """)
    int changePassword(@Param("id") UUID id, @Param("hash") String hash, @Param("now") Instant now);
  }

  public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Modifying
    @Transactional
    @Query(
        "update RefreshToken t set t.revokedAt = :now"
            + " where t.familyId = :familyId and t.revokedAt is null")
    void revokeFamily(@Param("familyId") UUID familyId, @Param("now") Instant now);

    @Modifying
    @Transactional
    @Query(
        "update RefreshToken t set t.revokedAt = :now"
            + " where t.userId = :userId and t.revokedAt is null")
    void revokeAllForUser(@Param("userId") UUID userId, @Param("now") Instant now);

    @Modifying
    @Transactional
    @Query("delete from RefreshToken t where t.expiresAt < :now")
    void deleteExpired(@Param("now") Instant now);
  }

  public interface RevokedAccessTokenRepository extends JpaRepository<RevokedAccessToken, UUID> {

    @Modifying
    @Transactional
    @Query("delete from RevokedAccessToken t where t.expiresAt < :now")
    void deleteExpired(@Param("now") Instant now);
  }

  public interface SaasRevokedTokenRepository extends JpaRepository<SaasRevokedToken, UUID> {

    @Modifying
    @Transactional
    @Query("delete from SaasRevokedToken t where t.expiresAt < :now")
    void deleteExpired(@Param("now") Instant now);
  }

  public interface UserTokenRepository extends JpaRepository<UserToken, UUID> {

    Optional<UserToken> findByTokenHash(String tokenHash);

    @Modifying
    @Transactional
    @Query("update UserToken t set t.usedAt = :now where t.userId = :userId and t.usedAt is null")
    void invalidateForUser(@Param("userId") UUID userId, @Param("now") Instant now);

    @Modifying
    @Transactional
    @Query("delete from UserToken t where t.expiresAt < :now")
    void deleteExpired(@Param("now") Instant now);
  }

  public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

    /** Bir kaydın olay geçmişi, yeniden eskiye (ör. {@code ACCOUNT:<id>}; 12.1 §3.2). */
    Page<AuditLog> findAllByTargetOrderByCreatedAtDesc(String target, Pageable pageable);
  }
}
