package org.ece.blackrose.saas.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.saas.domain.Plan;
import org.ece.blackrose.saas.domain.SaasTypes.LimitedResource;
import org.ece.blackrose.saas.domain.TenantLimit;
import org.ece.blackrose.saas.repository.SaasRepositories.PlanRepository;
import org.ece.blackrose.saas.repository.SaasRepositories.SubscriptionRepository;
import org.ece.blackrose.saas.repository.SaasRepositories.TenantLimitRepository;
import org.ece.blackrose.saas.web.SaasDtos.LimitUsage;
import org.ece.blackrose.saas.web.SaasDtos.Usage;
import org.ece.blackrose.tenant.TenantContext;
import org.ece.blackrose.tenant.domain.Tenant;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Plan sınırları ve kullanım sayımı. Sorgular şema adıyla yazıldığı için tenant bağlamı olmadan da
 * çalışır. Sınır denetimi kiracı başına işlem sonuna dek süren danışma kilidi altında yapılır:
 * eşzamanlı iki kayıt aynı boş yeri görüp sınırı aşamaz (çağıran {@code @Transactional} olmalı).
 */
@Service
public class PlanLimitService {

  private static final int WARNING_PERCENT = 80;
  private static final int HUNDRED = 100;

  private final TenantRepository tenants;
  private final SubscriptionRepository subscriptions;
  private final PlanRepository plans;
  private final JdbcTemplate jdbc;
  private final TenantLimitRepository tenantLimits;

  @PersistenceContext private EntityManager entityManager;

  public PlanLimitService(
      TenantRepository tenants,
      SubscriptionRepository subscriptions,
      PlanRepository plans,
      JdbcTemplate jdbc,
      TenantLimitRepository tenantLimits) {
    this.tenantLimits = tenantLimits;
    this.tenants = tenants;
    this.subscriptions = subscriptions;
    this.plans = plans;
    this.jdbc = jdbc;
  }

  /** Yeni kayıttan önce çağrılır. Etkin sınıra ulaşıldıysa kayıt reddedilir. */
  public void require(LimitedResource resource) {
    requireExtra(resource, 1);
  }

  /**
   * Bir role {@code DRIVER_APP} eklenmeden önce çağrılır: rolü taşıyan, etkin ve henüz sürücü
   * sayılmayan her kullanıcı yeni bir sürücü hesabı tüketir; toplam sınırı aşarsa 409.
   */
  public void requireDriverSeatsForRole(UUID roleId) {
    Tenant tenant = lockedTenant();
    String schema = '"' + tenant.getSchemaName() + '"';
    Integer extra =
        jdbc.queryForObject(
            """
            select count(distinct u.id) from %1$s.app_user u
              join %1$s.user_role ur on ur.user_id = u.id
             where ur.role_id = ? and u.deleted = false and u.status <> 'DISABLED'
               and not exists (select 1 from %1$s.user_role o
                                 join %1$s.role_permission rp on rp.role_id = o.role_id
                                where o.user_id = u.id and rp.permission = 'DRIVER_APP')
            """
                .formatted(schema),
            Integer.class,
            roleId);
    check(tenant, LimitedResource.DRIVER_SEATS, extra == null ? 0 : extra);
  }

  private void requireExtra(LimitedResource resource, int extra) {
    check(lockedTenant(), resource, extra);
  }

  /** Kiracının sınır kilidini alır (tüm kaynaklar tek anahtar: farklı sırada kilitlenmez). */
  private Tenant lockedTenant() {
    String code = TenantContext.currentCode().orElseThrow();
    entityManager
        .createNativeQuery("select cast(pg_advisory_xact_lock(hashtextextended(:key, 0)) as text)")
        .setParameter("key", "plan_limit:" + code)
        .getSingleResult();
    return tenants.findByCode(code).orElseThrow();
  }

  private void check(Tenant tenant, LimitedResource resource, int extra) {
    if (extra <= 0) {
      return;
    }
    Integer limit = effectiveLimit(tenant, planOf(tenant), resource);
    if (limit == null) {
      return;
    }
    if (usedOf(count(tenant), resource) + extra > limit) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          resource == LimitedResource.DRIVER_SEATS ? "PLAN_DRIVER_LIMIT" : "PLAN_LIMIT_EXCEEDED",
          "Planınızın %s sınırına ulaşıldı (%d). Yeni kayıt için planı yükseltin."
              .formatted(resource.label(), limit));
    }
  }

  /**
   * Kiracının etkin sınırı (DA 3.15): kiracıya özel değer planınkini ezer; boşsa planın değeri,
   * plan da yoksa ya da plan sınırsızsa {@code null} (sınırsız). Tüm sınır kararları buradan geçer.
   */
  public Integer effectiveLimit(Tenant tenant, Plan plan, LimitedResource resource) {
    return effectiveLimit(overrideOf(tenant), plan, resource);
  }

  static Integer effectiveLimit(TenantLimit override, Plan plan, LimitedResource resource) {
    Integer own = override == null ? null : override.limitOf(resource);
    if (own != null) {
      return own;
    }
    return plan == null ? null : plan.limitOf(resource);
  }

  /** Kullanım satırları; plan boş olabilir (plansız kiracıda yalnız kiracı sınırı geçerlidir). */
  public List<LimitUsage> usageOf(Tenant tenant, Plan plan) {
    return limits(count(tenant), tenant, plan);
  }

  public List<LimitUsage> limits(Usage usage, Tenant tenant, Plan plan) {
    return limits(usage, overrideOf(tenant), plan);
  }

  static List<LimitUsage> limits(Usage usage, TenantLimit override, Plan plan) {
    List<LimitUsage> rows = new ArrayList<>();
    for (LimitedResource resource : LimitedResource.values()) {
      int used = usedOf(usage, resource);
      Integer limit = effectiveLimit(override, plan, resource);
      rows.add(
          new LimitUsage(
              resource,
              used,
              limit,
              limit != null && used * HUNDRED >= limit * WARNING_PERCENT,
              limit != null && used >= limit,
              plan == null ? null : plan.limitOf(resource),
              override == null ? null : override.limitOf(resource)));
    }
    return rows;
  }

  public Usage count(Tenant tenant) {
    String schema = '"' + tenant.getSchemaName() + '"';
    ZoneId zone = ZoneId.of(tenant.getTimeZone());
    var monthStart = LocalDate.now(zone).withDayOfMonth(1).atStartOfDay(zone).toOffsetDateTime();
    return jdbc.queryForObject(
        """
        select
          (select count(*) from %1$s.app_user where deleted = false and status <> 'DISABLED'),
          (select count(*) from %1$s.vehicle where deleted = false),
          (select count(*) from %1$s.shipment where deleted = false and created_at >= ?),
          (select count(*) from %1$s.company where deleted = false and active),
          (select count(*) from %1$s.branch where deleted = false and active),
          (select count(distinct u.id) from %1$s.app_user u
             join %1$s.user_role ur on ur.user_id = u.id
             join %1$s.role_permission rp on rp.role_id = ur.role_id
            where u.deleted = false and u.status <> 'DISABLED' and rp.permission = 'DRIVER_APP')
        """
            .formatted(schema),
        (row, index) ->
            new Usage(
                row.getInt(1),
                row.getInt(2),
                row.getInt(3),
                row.getInt(4),
                row.getInt(5),
                row.getInt(6)),
        monthStart);
  }

  private TenantLimit overrideOf(Tenant tenant) {
    return tenantLimits.findById(tenant.getId()).orElse(null);
  }

  private Plan planOf(Tenant tenant) {
    return subscriptions
        .findByTenantId(tenant.getId())
        .flatMap(subscription -> plans.findById(subscription.getPlanId()))
        .orElse(null);
  }

  private static int usedOf(Usage usage, LimitedResource resource) {
    return switch (resource) {
      case USERS -> usage.users();
      case VEHICLES -> usage.vehicles();
      case SHIPMENTS_MONTH -> usage.shipmentsMonth();
      case COMPANIES -> usage.companies();
      case BRANCHES -> usage.branches();
      case DRIVER_SEATS -> usage.driverSeats();
    };
  }
}
