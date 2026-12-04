package org.ece.blackrose.integration.tracking;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.integration.tracking.TrackingDtos.SaveTrackingProviderRequest;
import org.ece.blackrose.integration.tracking.TrackingDtos.TrackingPollResponse;
import org.ece.blackrose.integration.tracking.TrackingDtos.TrackingProviderAdminResponse;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ayarlar → Takip sağlayıcıları (DA-21a). Kiracı geneli ayar olduğu için yazma yalnız tüm iş
 * yerlerini gören FLEET_EDIT kullanıcısına açıktır.
 */
@RestController
@RequestMapping("/api/v1/integration/tracking-providers")
public class TrackingProviderController {

  private static final String FLEET_VIEW = "hasAuthority('FLEET_VIEW')";
  private static final String FLEET_EDIT = "hasAuthority('FLEET_EDIT')";
  private static final String SCOPE = "TRACKING_PROVIDERS";

  private final TrackingProviderService providers;
  private final BranchScopeService scope;

  public TrackingProviderController(TrackingProviderService providers, BranchScopeService scope) {
    this.providers = providers;
    this.scope = scope;
  }

  @GetMapping
  @PreAuthorize(FLEET_VIEW)
  List<TrackingProviderAdminResponse> list() {
    return providers.list();
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(FLEET_EDIT)
  TrackingProviderAdminResponse create(@Valid @RequestBody SaveTrackingProviderRequest request) {
    scope.requireAll(SCOPE);
    return providers.create(request);
  }

  @PutMapping("/{id}")
  @PreAuthorize(FLEET_EDIT)
  TrackingProviderAdminResponse update(
      @PathVariable UUID id, @Valid @RequestBody SaveTrackingProviderRequest request) {
    scope.requireAll(SCOPE);
    return providers.update(id, request);
  }

  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(FLEET_EDIT)
  void delete(@PathVariable UUID id) {
    scope.requireAll(SCOPE);
    providers.delete(id);
  }

  /** Bağlantıyı dener ve konumları hemen çeker. */
  @PostMapping("/{id}/poll")
  @PreAuthorize(FLEET_EDIT)
  TrackingPollResponse poll(@PathVariable UUID id) {
    scope.requireAll(SCOPE);
    return providers.pollNow(id);
  }
}
