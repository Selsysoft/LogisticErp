package org.ece.blackrose.alert;

import java.util.ArrayList;
import java.util.List;
import org.ece.blackrose.alert.AlertContext.Subject;
import org.ece.blackrose.alert.AlertDtos.AlertItem;
import org.ece.blackrose.alert.AlertTypes.AlertCategory;
import org.ece.blackrose.alert.AlertTypes.AlertSeverity;
import org.ece.blackrose.alert.AlertTypes.AlertSubjectType;
import org.ece.blackrose.fleet.asset.FleetAssetService;
import org.ece.blackrose.fleet.asset.FleetAssetService.AssetReminder;
import org.ece.blackrose.organization.BranchFilter;
import org.springframework.stereotype.Component;

/**
 * Süreli demirbaş kalemleri (yangın tüpü, takograf kartı; {@link FleetAssetService#reminders}).
 * Konu demirbaş kartıdır; ad seri numarasını taşır. LIMITED kullanıcıda yalnız izinli iş yerlerinin
 * kartları (mevcut hatırlatma kuralı). Tek sorgu.
 */
@Component
class AssetAlertProvider implements AlertProvider {

  static final String CODE = "ASSET_END_DATE";

  private final FleetAssetService assets;

  AssetAlertProvider(FleetAssetService assets) {
    this.assets = assets;
  }

  @Override
  public List<AlertItem> alerts(AlertContext context) {
    BranchFilter filter =
        new BranchFilter(
            null,
            context.allowed() == null,
            context.allowed() == null ? List.of() : List.copyOf(context.allowed()));
    int days = Math.max(context.window(), context.criticalDays());
    List<AlertItem> items = new ArrayList<>();
    for (AssetReminder asset : assets.reminders(context.today(), days, filter)) {
      AlertSeverity severity = context.byDate(asset.endDate());
      if (severity != null) {
        String name =
            asset.serialNo() == null ? asset.name() : asset.name() + " (" + asset.serialNo() + ")";
        items.add(
            context.dated(
                AlertCategory.ASSET_ITEM,
                severity,
                new Subject(AlertSubjectType.ASSET, asset.id(), name, asset.branchId()),
                CODE,
                asset.category(),
                asset.endDate()));
      }
    }
    return items;
  }
}
