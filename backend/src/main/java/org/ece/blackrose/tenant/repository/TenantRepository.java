package org.ece.blackrose.tenant.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.tenant.domain.Tenant;
import org.ece.blackrose.tenant.domain.TenantStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface TenantRepository extends JpaRepository<Tenant, UUID> {

  Optional<Tenant> findByCode(String code);

  List<Tenant> findByStatus(TenantStatus status);

  /**
   * Kurulumu tek bir isteğe atomik olarak verir: {@code FAILED} ya da {@code stuckBefore}'dan beri
   * güncellenmeyen {@code PROVISIONING} kiracı {@code PROVISIONING}'e alınır. Dönen 0, başka bir
   * isteğin kurulumu sürdürdüğü ya da kiracının kurtarılacak durumda olmadığı anlamına gelir.
   */
  @Transactional
  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      """
      update Tenant t
         set t.status = org.ece.blackrose.tenant.domain.TenantStatus.PROVISIONING,
             t.updatedAt = :now
       where t.id = :id
         and (t.status = org.ece.blackrose.tenant.domain.TenantStatus.FAILED
              or (t.status = org.ece.blackrose.tenant.domain.TenantStatus.PROVISIONING
                  and t.updatedAt < :stuckBefore))
      """)
  int claimProvisioning(
      @Param("id") UUID id, @Param("now") Instant now, @Param("stuckBefore") Instant stuckBefore);

  /**
   * Kurulumu tamamlar: yalnız hâlâ {@code PROVISIONING} olan kiracı {@code ACTIVE}'e geçer; arada
   * başka bir duruma (ör. askı) alınmış kiracı koşulsuz etkinleştirilmez.
   */
  @Transactional
  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      """
      update Tenant t
         set t.status = org.ece.blackrose.tenant.domain.TenantStatus.ACTIVE, t.updatedAt = :now
       where t.id = :id and t.status = org.ece.blackrose.tenant.domain.TenantStatus.PROVISIONING
      """)
  int activateProvisioned(@Param("id") UUID id, @Param("now") Instant now);

  /** Yarım kalan kurulumu kapatır: {@code PROVISIONING} → {@code FAILED}. */
  @Transactional
  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      """
      update Tenant t
         set t.status = org.ece.blackrose.tenant.domain.TenantStatus.FAILED, t.updatedAt = :now
       where t.id = :id and t.status = org.ece.blackrose.tenant.domain.TenantStatus.PROVISIONING
      """)
  int failProvisioning(@Param("id") UUID id, @Param("now") Instant now);

  /** Süren kurulumun kalp atışı: takılı sayılmasın diye {@code updated_at} yenilenir. */
  @Transactional
  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      """
      update Tenant t set t.updatedAt = :now
       where t.id = :id and t.status = org.ece.blackrose.tenant.domain.TenantStatus.PROVISIONING
      """)
  int touchProvisioning(@Param("id") UUID id, @Param("now") Instant now);
}
