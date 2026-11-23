package org.ece.blackrose.fleet.incident;

import java.util.UUID;
import org.ece.blackrose.files.FileOwnerPolicy;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.stereotype.Component;

/** Ceza/hasar kaydının belgeleri (tutanak, fotoğraf): erişim olayın iş yerine bağlıdır. */
@Component
class IncidentFilePolicy implements FileOwnerPolicy {

  static final String OWNER_TYPE = "FLEET_INCIDENT";

  private final FleetIncidentRepository incidents;
  private final BranchScopeService scope;

  IncidentFilePolicy(FleetIncidentRepository incidents, BranchScopeService scope) {
    this.incidents = incidents;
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
    return incidents.existsById(ownerId);
  }

  @Override
  public void requireAccess(UUID ownerId) {
    incidents.findById(ownerId).ifPresent(i -> scope.requireVisible(i.getBranchId()));
  }
}
