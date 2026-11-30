package org.ece.blackrose.reporting.service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyIdentityService;
import org.ece.blackrose.organization.CompanyIdentityService.CompanyIdentity;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dışa aktarım sözleşmesinin ortak başlığı (P11-B4): tabloya şirket logosu + ünvan ve süzgeç özeti
 * ekler. Şirket verilmezse kullanıcının gördüğü tek şirket kullanılır; birden çok şirket (ya da
 * hiç) varsa satırlar tek tüzel kişiye ait olmadığından logosuz "Tüm şirketler" başlığı basılır.
 * Logo okunamazsa başlık logosuz çizilir ({@code CompanyPdfHeader}).
 */
@Service
public class ExportBranding {

  static final String ALL_COMPANIES = "Tüm şirketler";

  private final CompanyIdentityService identities;
  private final BranchScopeService scope;

  public ExportBranding(CompanyIdentityService identities, BranchScopeService scope) {
    this.identities = identities;
    this.scope = scope;
  }

  @Transactional(readOnly = true)
  public Table brand(Table table, UUID companyId, String filterSummary) {
    if (companyId != null) {
      return table.withBranding(filterSummary, identities.of(companyId));
    }
    List<UUID> visible = scope.visibleCompanyIds();
    CompanyIdentity identity =
        visible.size() == 1
            ? identities.of(visible.get(0))
            : new CompanyIdentity(
                null,
                ALL_COMPANIES,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);
    return table.withBranding(filterSummary, identity);
  }

  /**
   * {@code ad, değer, ad, değer...} çiftlerinden "Ad: değer · Ad: değer" özeti; boş değer atlanır.
   */
  public static String summary(Object... pairs) {
    List<String> parts = new ArrayList<>();
    for (int i = 0; i + 1 < pairs.length; i += 2) {
      Object value = pairs[i + 1];
      if (value != null && !value.toString().isBlank()) {
        parts.add(pairs[i] + ": " + value);
      }
    }
    return parts.isEmpty() ? "Süzgeç: yok" : String.join(" · ", parts);
  }
}
