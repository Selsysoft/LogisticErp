package org.ece.blackrose.tenant.web;

import jakarta.validation.Valid;
import org.ece.blackrose.tenant.service.TenantService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/tenants")
public class AdminTenantController {

  private final TenantService service;
  private final TenantMapper mapper;

  public AdminTenantController(TenantService service, TenantMapper mapper) {
    this.service = service;
    this.mapper = mapper;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  TenantResponse create(@Valid @RequestBody CreateTenantRequest request) {
    return mapper.toResponse(service.create(request));
  }

  /** DA 0.9: FAILED ya da 15 dakikadır PROVISIONING kalan kiracının kurulumunu yeniden dener. */
  @PostMapping("/{code}/retry-provisioning")
  @PreAuthorize("hasAuthority('SAAS_ADMIN')")
  TenantResponse retryProvisioning(
      @PathVariable String code,
      @Valid @RequestBody(required = false) RetryProvisioningRequest request) {
    return mapper.toResponse(
        request == null
            ? service.retryProvisioning(code, null, null)
            : service.retryProvisioning(code, request.ownerEmail(), request.ownerFullName()));
  }
}
