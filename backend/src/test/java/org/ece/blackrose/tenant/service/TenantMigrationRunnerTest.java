package org.ece.blackrose.tenant.service;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

import org.ece.blackrose.finance.service.AccountTaxNumberBackfill;
import org.ece.blackrose.tenant.domain.TenantStatus;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.boot.DefaultApplicationArguments;

/** Tek örnek: açılışta süren kurulum olamaz; yarım kalan kurulum göçlerden önce kapatılır. */
class TenantMigrationRunnerTest {

  @Test
  void acilistaYarimKalanKurulumGoclerdenOnceBasarisizSayilir() {
    TenantRepository tenants = mock(TenantRepository.class);
    TenantService service = mock(TenantService.class);
    TenantMigrationRunner runner =
        new TenantMigrationRunner(
            tenants, mock(TenantMigrator.class), mock(AccountTaxNumberBackfill.class), service);

    runner.run(new DefaultApplicationArguments());

    InOrder order = inOrder(service, tenants);
    order.verify(service).failInterruptedProvisioning();
    order.verify(tenants).findByStatus(TenantStatus.ACTIVE);
    order.verify(tenants).findByStatus(TenantStatus.SUSPENDED);
  }
}
