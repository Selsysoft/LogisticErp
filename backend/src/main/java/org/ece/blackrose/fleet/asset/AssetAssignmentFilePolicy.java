package org.ece.blackrose.fleet.asset;

import java.util.UUID;
import org.ece.blackrose.files.FileOwnerPolicy;
import org.ece.blackrose.fleet.asset.AssetRepositories.FleetAssetAssignmentRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.stereotype.Component;

/**
 * Zimmetin belgeleri (kapanış tutanağı, görsel): erişim zimmetin iş yerine bağlıdır. Kapanmış
 * zimmette belge yoksa eksik durumu {@code ASSET_CLOSURE_DOCUMENT_MISSING} verir.
 */
@Component
class AssetAssignmentFilePolicy implements FileOwnerPolicy {

  static final String OWNER_TYPE = "ASSET_ASSIGNMENT";

  private final FleetAssetAssignmentRepository assignments;
  private final BranchScopeService scope;

  AssetAssignmentFilePolicy(FleetAssetAssignmentRepository assignments, BranchScopeService scope) {
    this.assignments = assignments;
    this.scope = scope;
  }

  @Override
  public String ownerType() {
    return OWNER_TYPE;
  }

  @Override
  public String viewPermission() {
    return "FLEET_VIEW";
  }

  @Override
  public String editPermission() {
    return "FLEET_EDIT";
  }

  @Override
  public boolean exists(UUID ownerId) {
    return assignments.existsById(ownerId);
  }

  @Override
  public void requireAccess(UUID ownerId) {
    assignments.findById(ownerId).ifPresent(x -> scope.requireVisible(x.getBranchId()));
  }
}
