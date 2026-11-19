package org.ece.blackrose.tenant.service;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.service.AccountTaxNumberBackfill;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.identity.service.UserService;
import org.ece.blackrose.saas.service.SubscriptionService;
import org.ece.blackrose.tenant.TenantContext;
import org.ece.blackrose.tenant.domain.Tenant;
import org.ece.blackrose.tenant.domain.TenantStatus;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.ece.blackrose.tenant.web.CreateTenantRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Durum kaydı ve şema göçü ayrı adımlardır. Göç hata verse de {@code FAILED} durumu kalıcı
 * olmalıdır, bu yüzden servis tek bir transaction içinde çalışmaz.
 *
 * <p>{@link #create} işlemsiz kalmalıdır: tenant V23 göçü varsayılan şirketin adını {@code
 * admin.tenant} satırından okur; satır göçten önce commit edilmezse şirket adı "Şirket" olarak
 * kalır (docs/zto-finans/uygulama/12.1a_TASARIM.md §2.0).
 */
@Service
public class TenantService {

  private static final Logger log = LoggerFactory.getLogger(TenantService.class);
  private static final long STUCK_MINUTES = 15;
  private static final Duration STUCK_TIMEOUT = Duration.ofMinutes(STUCK_MINUTES);
  private static final Set<String> RESERVED_CODES = Set.of("www", "api", "admin", "app", "public");

  private final TenantRepository tenants;
  private final TenantMigrator migrator;
  private final UserService users;
  private final AuditService audit;
  private final SubscriptionService subscriptions;
  private final AccountTaxNumberBackfill taxNumbers;

  public TenantService(
      TenantRepository tenants,
      TenantMigrator migrator,
      UserService users,
      AuditService audit,
      SubscriptionService subscriptions,
      AccountTaxNumberBackfill taxNumbers) {
    this.subscriptions = subscriptions;
    this.taxNumbers = taxNumbers;
    this.tenants = tenants;
    this.migrator = migrator;
    this.users = users;
    this.audit = audit;
  }

  public Tenant create(CreateTenantRequest request) {
    if (RESERVED_CODES.contains(request.code())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "TENANT_CODE_RESERVED", "Bu firma kodu kullanılamaz.");
    }
    try {
      ZoneId.of(request.timeZone());
    } catch (DateTimeException ex) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "TENANT_TIME_ZONE_INVALID", "Saat dilimi geçersiz.");
    }
    subscriptions.ensurePlanSelectable(request.planCode());
    Optional<Tenant> existing = tenants.findByCode(request.code());
    if (existing.isPresent() && existing.get().getStatus() != TenantStatus.FAILED) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "TENANT_CODE_TAKEN", "Bu firma kodu zaten kayıtlı.");
    }
    Tenant tenant;
    if (existing.isPresent()) {
      // FAILED kiracı yeniden sağlanır; eşzamanlı yeniden deneme ile yarışmasın diye geçiş atomik.
      Instant now = Instant.now();
      if (tenants.claimProvisioning(existing.get().getId(), now, Instant.EPOCH) == 0) {
        throw new BusinessException(
            HttpStatus.CONFLICT, "TENANT_CODE_TAKEN", "Bu firma kodu zaten kayıtlı.");
      }
      tenant = reload(existing.get());
    } else {
      tenant =
          new Tenant(request.code(), request.name(), request.defaultCurrency(), request.timeZone());
    }
    tenant.rememberProvisioningPlan(request.planCode(), request.trialDays());
    tenant = tenants.save(tenant);
    try {
      migrator.migrate(tenant.getSchemaName());
      heartbeat(tenant);
      // Yeniden sağlanan (FAILED) kiracıda eski veri olabilir; hata sağlamayı bozmaz.
      taxNumbers.backfillQuietly(tenant.getSchemaName());
      createOwner(tenant, request);
      heartbeat(tenant);
      subscriptions.startTrial(
          tenant, request.planCode(), request.trialDays(), request.ownerEmail());
    } catch (RuntimeException ex) {
      log.error("Tenant sağlama başarısız: {}", tenant.getCode(), ex);
      tenant.markFailed();
      tenants.save(tenant);
      throw new BusinessException(
          HttpStatus.INTERNAL_SERVER_ERROR,
          "TENANT_PROVISIONING_FAILED",
          "Firma altyapısı oluşturulamadı.");
    }
    tenant.activate();
    tenant = tenants.save(tenant);
    audit.record(AuditEvent.TENANT_CREATED, tenant.getCode(), null);
    return tenant;
  }

  /**
   * Takılan kurulumu yeniden dener (DA 0.9): yalnız {@code FAILED} ya da {@value #STUCK_MINUTES}
   * dakikadan eski {@code PROVISIONING} kiracıda göçler yeniden koşar; geçiş atomiktir, eşzamanlı
   * ikinci deneme reddedilir. {@code ACTIVE}/{@code SUSPENDED}/{@code CLOSED} kiracı talep
   * edilemez, durumu değişmez. Kiracıda kullanılabilir patron (etkin ya da davetli) varken sahip
   * verilirse yeni patron açılmaz: {@code TENANT_OWNER_EXISTS}. Patron yoksa ve sahip verilmediyse
   * kiracı etkinleştirilmez. Abonelik yoksa oluşturmada seçilen planla deneme aboneliği açılır.
   * Başarıda yalnız hâlâ {@code PROVISIONING} olan kiracı {@code ACTIVE}'e geçer. Her deneme önceki
   * durum, sonuç ve davet edilen sahip e-postasıyla denetime yazılır.
   */
  public Tenant retryProvisioning(String code, String ownerEmail, String ownerFullName) {
    Tenant tenant =
        tenants
            .findByCode(code)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND", "Firma bulunamadı."));
    boolean withOwner = StringUtils.hasText(ownerEmail);
    if (withOwner && !StringUtils.hasText(ownerFullName)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "TENANT_OWNER_NAME_REQUIRED",
          "Firma sahibinin adı gerekli.");
    }
    String previousStatus = tenant.getStatus().name();
    Instant now = Instant.now();
    if (tenants.claimProvisioning(tenant.getId(), now, now.minus(STUCK_TIMEOUT)) == 0) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "TENANT_NOT_RECOVERABLE",
          "Firma kurulumu yeniden denenecek durumda değil.");
    }
    tenant = reload(tenant);
    String invited = null;
    try {
      migrator.migrate(tenant.getSchemaName());
      heartbeat(tenant);
      taxNumbers.backfillQuietly(tenant.getSchemaName());
      boolean ownerExists = hasOwner(tenant);
      if (withOwner && ownerExists) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "TENANT_OWNER_EXISTS",
            "Firmada zaten bir sahip var; yeniden denemeyi sahip belirtmeden yapın.");
      }
      if (withOwner) {
        createOwner(tenant, ownerEmail, ownerFullName);
        invited = ownerEmail.trim().toLowerCase(Locale.ROOT);
      } else if (!ownerExists) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST,
            "TENANT_OWNER_REQUIRED",
            "Firmada sahip yok; yeniden denemede firma sahibini belirtin.");
      }
      heartbeat(tenant);
      subscriptions.startTrial(
          tenant,
          tenant.getProvisioningPlanCode(),
          tenant.getProvisioningTrialDays(),
          withOwner ? ownerEmail : null);
    } catch (BusinessException ex) {
      tenant.markFailed();
      tenants.save(tenant);
      recordRetry(tenant, previousStatus, "FAILED/" + ex.getCode(), invited);
      throw ex;
    } catch (RuntimeException ex) {
      log.error("Tenant kurulumu yeniden denemesi başarısız: {}", tenant.getCode(), ex);
      tenant.markFailed();
      tenants.save(tenant);
      recordRetry(tenant, previousStatus, "FAILED", invited);
      throw new BusinessException(
          HttpStatus.INTERNAL_SERVER_ERROR,
          "TENANT_PROVISIONING_FAILED",
          "Firma altyapısı oluşturulamadı.");
    }
    tenants.activateProvisioned(tenant.getId(), Instant.now());
    tenant = reload(tenant);
    recordRetry(tenant, previousStatus, tenant.getStatus().name(), invited);
    return tenant;
  }

  private void recordRetry(Tenant tenant, String previousStatus, String result, String invited) {
    String details = "önceki=" + previousStatus + "; sonuç=" + result;
    if (invited != null) {
      details += "; davet edilen sahip=" + invited;
    }
    audit.record(AuditEvent.TENANT_PROVISIONING_RETRIED, tenant.getCode(), details);
  }

  /**
   * Tek örnek çalıştığı için açılışta süren kurulum olamaz: {@code PROVISIONING} kalan her kiracı
   * (15 dakikadan yeni olsa da) {@code FAILED}'a çekilir, loglanır ve denetime yazılır; ardından
   * SaaS konsolundan yeniden denenebilir.
   */
  public void failInterruptedProvisioning() {
    for (Tenant tenant : tenants.findByStatus(TenantStatus.PROVISIONING)) {
      if (tenants.failProvisioning(tenant.getId(), Instant.now()) == 1) {
        log.warn("Açılışta yarım kalan kurulum FAILED durumuna alındı: {}", tenant.getCode());
        audit.record(
            AuditEvent.TENANT_PROVISIONING_INTERRUPTED,
            tenant.getCode(),
            "Açılışta yarım kalan kurulum; son güncelleme " + tenant.getUpdatedAt());
      }
    }
  }

  private Tenant reload(Tenant tenant) {
    return tenants.findById(tenant.getId()).orElseThrow();
  }

  /** Uzun süren kurulum takılı sayılıp ikinci kez başlatılmasın. */
  private void heartbeat(Tenant tenant) {
    tenants.touchProvisioning(tenant.getId(), Instant.now());
  }

  private boolean hasOwner(Tenant tenant) {
    TenantContext.set(tenant.getCode(), tenant.getSchemaName());
    try {
      return users.hasOwner();
    } finally {
      TenantContext.clear();
    }
  }

  private void createOwner(Tenant tenant, CreateTenantRequest request) {
    createOwner(tenant, request.ownerEmail(), request.ownerFullName());
  }

  private void createOwner(Tenant tenant, String ownerEmail, String ownerFullName) {
    TenantContext.set(tenant.getCode(), tenant.getSchemaName());
    try {
      users.ensureOwner(ownerEmail, ownerFullName);
    } finally {
      TenantContext.clear();
    }
  }
}
