package org.ece.blackrose.driverapp.document;

import java.util.UUID;
import org.ece.blackrose.driverapp.document.DocumentSubmissionService.DocumentSubmissionRepository;
import org.ece.blackrose.files.FileOwnerPolicy;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.stereotype.Component;

/**
 * Şoför belge başvurusunun dosyaları (sofor.md §21): ofiste FLEET_VIEW ve şoförün iş yeri kapsamı.
 * Dosya yalnız şoför başvuru ucundan eklenir (genel yükleme/silme yok); şoför kendi dosyasını
 * başvuru ucundan açar.
 */
@Component
class DocumentSubmissionFilePolicy implements FileOwnerPolicy {

  private final DocumentSubmissionRepository submissions;
  private final DriverRepository drivers;
  private final BranchScopeService scope;

  DocumentSubmissionFilePolicy(
      DocumentSubmissionRepository submissions,
      DriverRepository drivers,
      BranchScopeService scope) {
    this.submissions = submissions;
    this.drivers = drivers;
    this.scope = scope;
  }

  @Override
  public String ownerType() {
    return DocumentSubmissionService.FILE_OWNER;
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
    return submissions.existsById(ownerId);
  }

  @Override
  public boolean managedByOwner() {
    return true;
  }

  @Override
  public void requireAccess(UUID ownerId) {
    submissions
        .findById(ownerId)
        .flatMap(s -> drivers.findById(s.getDriverId()))
        .ifPresent(d -> scope.requireVisible(d.getBranchId()));
  }
}
