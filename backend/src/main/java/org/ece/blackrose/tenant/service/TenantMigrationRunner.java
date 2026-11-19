package org.ece.blackrose.tenant.service;

import org.ece.blackrose.finance.service.AccountTaxNumberBackfill;
import org.ece.blackrose.tenant.domain.Tenant;
import org.ece.blackrose.tenant.domain.TenantStatus;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Açılışta etkin ve askıdaki tenantları günceller. Hata alan tenant kapanır, diğerleri etkilenmez.
 */
@Component
public class TenantMigrationRunner implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(TenantMigrationRunner.class);

  private final TenantRepository tenants;
  private final TenantMigrator migrator;
  private final AccountTaxNumberBackfill taxNumbers;

  private final TenantService provisioning;

  public TenantMigrationRunner(
      TenantRepository tenants,
      TenantMigrator migrator,
      AccountTaxNumberBackfill taxNumbers,
      TenantService provisioning) {
    this.provisioning = provisioning;
    this.tenants = tenants;
    this.migrator = migrator;
    this.taxNumbers = taxNumbers;
  }

  @Override
  public void run(ApplicationArguments args) {
    // Tek örnek: açılışta süren kurulum olamaz; yarım kalan kurulum FAILED'a çekilir (DA 0.9).
    provisioning.failInterruptedProvisioning();
    migrate(TenantStatus.ACTIVE);
    // Askıdaki firma açıldığında şeması güncel olmalıdır.
    migrate(TenantStatus.SUSPENDED);
  }

  private void migrate(TenantStatus status) {
    for (Tenant tenant : tenants.findByStatus(status)) {
      try {
        migrator.migrate(tenant.getSchemaName());
      } catch (RuntimeException ex) {
        log.error("Tenant migration başarısız: {}", tenant.getCode(), ex);
        tenant.markFailed();
        tenants.save(tenant);
        continue;
      }
      // Uygulama içi veri göçü (12.1 §2.4); hatası kiracıyı kapatmaz.
      taxNumbers.backfillQuietly(tenant.getSchemaName());
    }
  }
}
