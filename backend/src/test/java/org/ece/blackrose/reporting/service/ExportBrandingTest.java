package org.ece.blackrose.reporting.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyIdentityService;
import org.ece.blackrose.organization.CompanyIdentityService.CompanyIdentity;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.junit.jupiter.api.Test;

/** Şirket süzgeçsiz dışa aktarımda başlık: tek şirket o şirket, çok şirket "Tüm şirketler". */
class ExportBrandingTest {

  private final CompanyIdentityService identities = mock(CompanyIdentityService.class);
  private final BranchScopeService scope = mock(BranchScopeService.class);
  private final ExportBranding branding = new ExportBranding(identities, scope);

  private static Table table() {
    return new Table("Liste", "Alt", List.of("Ad"), List.of(List.of("a")));
  }

  private static CompanyIdentity identity(UUID id, String title) {
    return new CompanyIdentity(
        id, title, null, null, null, null, null, null, null, null, null, null, null, new byte[1]);
  }

  @Test
  void verilenSirketinLogoluBasligiBasilir() {
    UUID a = UUID.randomUUID();
    when(identities.of(a)).thenReturn(identity(a, "A AS"));
    assertThat(branding.brand(table(), a, "Süzgeç: yok").company().title()).isEqualTo("A AS");
    verify(scope, never()).visibleCompanyIds();
  }

  @Test
  void suzgecsizTekSirketKapsamindaOSirketKullanilir() {
    UUID b = UUID.randomUUID();
    when(scope.visibleCompanyIds()).thenReturn(List.of(b));
    when(identities.of(b)).thenReturn(identity(b, "B AS"));
    Table branded = branding.brand(table(), null, "Süzgeç: yok");
    assertThat(branded.company().title()).isEqualTo("B AS");
    assertThat(branded.filterSummary()).isEqualTo("Süzgeç: yok");
  }

  @Test
  void suzgecsizCokSirketteLogosuzTumSirketlerBasligi() {
    when(scope.visibleCompanyIds()).thenReturn(List.of(UUID.randomUUID(), UUID.randomUUID()));
    CompanyIdentity company = branding.brand(table(), null, "x").company();
    assertThat(company.title()).isEqualTo("Tüm şirketler");
    assertThat(company.logo()).isNull();
    assertThat(company.companyId()).isNull();
    verify(identities, never()).of(any());
  }

  @Test
  void kapsamBossaYineTarafsizBaslik() {
    when(scope.visibleCompanyIds()).thenReturn(List.of());
    assertThat(branding.brand(table(), null, "x").company().title()).isEqualTo("Tüm şirketler");
  }
}
