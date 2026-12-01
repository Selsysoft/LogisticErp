package org.ece.blackrose.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.RoundingMode;
import java.time.ZoneId;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.ece.blackrose.common.money.MoneyRounding;
import org.ece.blackrose.tenant.domain.Tenant;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * D-28: kiracı ayarı önbelleği — bağlamsız okuma, işlem ve istek kapsamı, kod anahtarı, düşürme.
 */
class TenantSettingsTest {

  private final TenantRepository tenants = mock(TenantRepository.class);
  private final TenantSettings settings = new TenantSettings(tenants);

  TenantSettingsTest() {
    when(tenants.findByCode("a"))
        .thenReturn(Optional.of(new Tenant("a", "A", "TRY", "Europe/Istanbul")));
    when(tenants.findByCode("b"))
        .thenReturn(Optional.of(new Tenant("b", "B", "EUR", "Asia/Tokyo")));
  }

  @AfterEach
  void clear() {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.clearSynchronization();
    }
    RequestContextHolder.resetRequestAttributes();
    TenantContext.clear();
  }

  @Test
  void withoutTransactionOrRequestReadsEveryTime() {
    TenantContext.set("a", "tenant_a");
    TenantSettings.TenantValues values = settings.current();
    settings.current();

    assertThat(values.zone()).isEqualTo(ZoneId.of("Europe/Istanbul"));
    assertThat(values.rounding()).isEqualTo(new MoneyRounding(2, RoundingMode.HALF_UP));
    assertThat(values.defaultCurrency()).isEqualTo("TRY");
    verify(tenants, times(2)).findByCode("a");
    settings.evict("a"); // bağlam yokken etkisiz
  }

  @Test
  void transactionScopeReadsOncePerTenantAndEvicts() {
    TransactionSynchronizationManager.initSynchronization();
    assertThat(settings.of("a").timeZone()).isEqualTo("Europe/Istanbul");
    assertThat(settings.of("b").timeZone()).isEqualTo("Asia/Tokyo");
    assertThat(settings.of("a").timeZone()).isEqualTo("Europe/Istanbul");
    assertThat(settings.of("b").defaultCurrency()).isEqualTo("EUR");
    verify(tenants, times(1)).findByCode("a");
    verify(tenants, times(1)).findByCode("b");

    settings.evict("a");
    settings.of("a");
    verify(tenants, times(2)).findByCode("a");

    // İşlem bitince senkronizasyonla birlikte önbellek de gider.
    TransactionSynchronizationManager.clearSynchronization();
    settings.of("a");
    verify(tenants, times(3)).findByCode("a");
  }

  @Test
  void requestScopeIsSharedByTransactionsOfTheRequest() {
    RequestContextHolder.setRequestAttributes(
        new ServletRequestAttributes(new MockHttpServletRequest()));
    settings.of("a");
    TransactionSynchronizationManager.initSynchronization();
    settings.of("a");
    TransactionSynchronizationManager.clearSynchronization();
    settings.of("a");
    verify(tenants, times(1)).findByCode("a");

    settings.evict("a");
    settings.of("a");
    verify(tenants, times(2)).findByCode("a");
  }

  @Test
  void missingTenantOrContextFails() {
    assertThatThrownBy(settings::current).isInstanceOf(NoSuchElementException.class);
    when(tenants.findByCode("x")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> settings.of("x")).isInstanceOf(NoSuchElementException.class);
  }
}
