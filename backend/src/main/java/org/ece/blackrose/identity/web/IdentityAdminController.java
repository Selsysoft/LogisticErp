package org.ece.blackrose.identity.web;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.identity.domain.Permission;
import org.ece.blackrose.identity.service.AuditLogSearchService;
import org.ece.blackrose.identity.service.RoleService;
import org.ece.blackrose.identity.service.UserBranchScopeService;
import org.ece.blackrose.identity.service.UserSecurityAdminService;
import org.ece.blackrose.identity.service.UserService;
import org.ece.blackrose.identity.web.IdentityDtos.AuditLogFacet;
import org.ece.blackrose.identity.web.IdentityDtos.AuditLogFacetValue;
import org.ece.blackrose.identity.web.IdentityDtos.AuditLogResponse;
import org.ece.blackrose.identity.web.IdentityDtos.BranchScopeRequest;
import org.ece.blackrose.identity.web.IdentityDtos.InviteUserRequest;
import org.ece.blackrose.identity.web.IdentityDtos.MailIssueResponse;
import org.ece.blackrose.identity.web.IdentityDtos.PermissionResponse;
import org.ece.blackrose.identity.web.IdentityDtos.RoleResponse;
import org.ece.blackrose.identity.web.IdentityDtos.SaveRoleRequest;
import org.ece.blackrose.identity.web.IdentityDtos.SetUserPasswordRequest;
import org.ece.blackrose.identity.web.IdentityDtos.UpdateUserRequest;
import org.ece.blackrose.identity.web.IdentityDtos.UserBranchScopeResponse;
import org.ece.blackrose.identity.web.IdentityDtos.UserResponse;
import org.ece.blackrose.notification.mail.MailEventService;
import org.ece.blackrose.tenant.TenantContext;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/identity")
public class IdentityAdminController {

  private static final String AUDIT_VIEW = "hasAuthority('AUDIT_VIEW')";

  private final UserService users;
  private final RoleService roles;
  private final AuditLogSearchService auditSearch;
  private final IdentityMapper mapper;
  private final MailEventService mailEvents;
  private final UserBranchScopeService branchScopes;
  private final UserSecurityAdminService userSecurity;

  public IdentityAdminController(
      UserService users,
      RoleService roles,
      AuditLogSearchService auditSearch,
      IdentityMapper mapper,
      MailEventService mailEvents,
      UserBranchScopeService branchScopes,
      UserSecurityAdminService userSecurity) {
    this.userSecurity = userSecurity;
    this.branchScopes = branchScopes;
    this.users = users;
    this.roles = roles;
    this.auditSearch = auditSearch;
    this.mapper = mapper;
    this.mailEvents = mailEvents;
  }

  @GetMapping("/users")
  @PreAuthorize("hasAuthority('USER_VIEW')")
  PageResponse<UserResponse> listUsers(Pageable pageable) {
    PageResponse<UserResponse> page = PageResponse.from(users.list(pageable), mapper::toResponse);
    List<UserResponse> withIssues = withMailIssues(page.content());
    return new PageResponse<>(
        withIssues, page.page(), page.size(), page.totalElements(), page.totalPages());
  }

  @GetMapping("/users/{id}")
  @PreAuthorize("hasAuthority('USER_VIEW')")
  UserResponse getUser(@PathVariable UUID id) {
    return withMailIssues(List.of(mapper.toResponse(users.get(id)))).get(0);
  }

  /** Davet veya bildirim e-postası geri dönen kullanıcı listede işaretlenir. */
  private List<UserResponse> withMailIssues(List<UserResponse> list) {
    String tenant = TenantContext.current().map(TenantContext.Current::code).orElse(null);
    Map<String, MailEventService.Issue> issues =
        mailEvents.latestIssues(tenant, list.stream().map(UserResponse::email).toList());
    return list.stream()
        .map(
            user -> {
              MailEventService.Issue issue = issues.get(user.email().toLowerCase(Locale.ROOT));
              return issue == null
                  ? user
                  : new UserResponse(
                      user.id(),
                      user.email(),
                      user.fullName(),
                      user.status(),
                      user.twoFactorEnabled(),
                      user.roles(),
                      new MailIssueResponse(
                          issue.type().name(), issue.detail(), issue.occurredAt()),
                      user.branchScope(),
                      user.mustChangePassword(),
                      user.userCode(),
                      user.mobilePhone());
            })
        .toList();
  }

  @PostMapping("/users")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasAuthority('USER_MANAGE')")
  UserResponse inviteUser(@Valid @RequestBody InviteUserRequest request) {
    return mapper.toResponse(users.invite(request));
  }

  @PutMapping("/users/{id}")
  @PreAuthorize("hasAuthority('USER_MANAGE')")
  UserResponse updateUser(@PathVariable UUID id, @Valid @RequestBody UpdateUserRequest request) {
    return mapper.toResponse(users.update(id, request));
  }

  @DeleteMapping("/users/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize("hasAuthority('USER_MANAGE')")
  void deleteUser(@PathVariable UUID id) {
    users.delete(id);
  }

  @PostMapping("/users/{id}/resend-invite")
  @ResponseStatus(HttpStatus.ACCEPTED)
  @PreAuthorize("hasAuthority('USER_MANAGE')")
  void resendInvite(@PathVariable UUID id) {
    users.resendInvite(id);
  }

  /** DA 0.9: 2FA'sını kaybeden kullanıcının kilidini açar; kendi hesabına uygulanmaz. */
  @PostMapping("/users/{id}/two-factor/reset")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize("hasAuthority('USER_MANAGE')")
  void resetTwoFactor(@PathVariable UUID id) {
    userSecurity.resetTwoFactor(id);
  }

  /**
   * DA 3.14: yönetici kullanıcıya şifre tanımlar ya da sıfırlar; davetli hesap etkinleşir, açık
   * oturumlar düşer. Kendi hesabına uygulanmaz; patronun şifresini yalnız patron tanımlar.
   */
  @PutMapping("/users/{id}/password")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize("hasAuthority('USER_MANAGE')")
  void setUserPassword(@PathVariable UUID id, @Valid @RequestBody SetUserPasswordRequest request) {
    userSecurity.setPassword(id, request.newPassword(), request.mustChangePassword());
  }

  @GetMapping("/users/{id}/branch-scope")
  @PreAuthorize("hasAuthority('USER_VIEW')")
  UserBranchScopeResponse getBranchScope(@PathVariable UUID id) {
    return branchScopes.get(id);
  }

  @PutMapping("/users/{id}/branch-scope")
  @PreAuthorize("hasAuthority('USER_MANAGE')")
  UserBranchScopeResponse updateBranchScope(
      @PathVariable UUID id, @Valid @RequestBody BranchScopeRequest request) {
    return branchScopes.update(id, request);
  }

  @GetMapping("/roles")
  @PreAuthorize("hasAnyAuthority('USER_VIEW', 'ROLE_MANAGE')")
  List<RoleResponse> listRoles() {
    return roles.list().stream().map(mapper::toResponse).toList();
  }

  @PostMapping("/roles")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasAuthority('ROLE_MANAGE')")
  RoleResponse createRole(@Valid @RequestBody SaveRoleRequest request) {
    return mapper.toResponse(roles.create(request));
  }

  @PutMapping("/roles/{id}")
  @PreAuthorize("hasAuthority('ROLE_MANAGE')")
  RoleResponse updateRole(@PathVariable UUID id, @Valid @RequestBody SaveRoleRequest request) {
    return mapper.toResponse(roles.update(id, request));
  }

  @DeleteMapping("/roles/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize("hasAuthority('ROLE_MANAGE')")
  void deleteRole(@PathVariable UUID id) {
    roles.delete(id);
  }

  @GetMapping("/permissions")
  @PreAuthorize("hasAnyAuthority('USER_VIEW', 'ROLE_MANAGE')")
  List<PermissionResponse> listPermissions() {
    return Arrays.stream(Permission.values())
        .map(permission -> new PermissionResponse(permission, permission.getModule()))
        .toList();
  }

  /**
   * Denetim günlüğü (P4b-B1). Çoklu değerli süzgeçler aynı adla tekrarlanır ({@code
   * ?eventType=a&eventType=b}); {@code from}/{@code to} kiracı gününe göre dahil; arama tür,
   * kullanıcı, hedef ve ayrıntıda. Sıralama: createdAt (varsayılan, yeniden eskiye), eventType,
   * actorEmail.
   */
  @GetMapping("/audit-logs")
  @PreAuthorize(AUDIT_VIEW)
  PageResponse<AuditLogResponse> listAuditLogs(
      @RequestParam(required = false) List<String> eventType,
      @RequestParam(required = false) List<String> actor,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) String search,
      @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
    return PageResponse.from(
        auditSearch.list(
            new AuditLogSearchService.Filter(eventType, actor, from, to, search), pageable),
        mapper::toResponse);
  }

  /**
   * Süzgeç alanları (eventType, actor) değer + adet; adet alanın kendi süzgeci hariç sayılır.
   * {@code facet} verilirse yalnız o alan, {@code q} değerde aranır; alan başına en çok 50 değer.
   */
  @GetMapping("/audit-logs/facets")
  @PreAuthorize(AUDIT_VIEW)
  List<AuditLogFacet> auditLogFacets(
      @RequestParam(required = false) List<String> eventType,
      @RequestParam(required = false) List<String> actor,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) String search,
      @RequestParam(required = false) String facet,
      @RequestParam(required = false) String q) {
    return auditSearch
        .facets(new AuditLogSearchService.Filter(eventType, actor, from, to, search), facet, q)
        .stream()
        .map(
            f ->
                new AuditLogFacet(
                    f.field(),
                    f.values().stream()
                        .map(v -> new AuditLogFacetValue(v.value(), v.value(), v.count()))
                        .toList(),
                    f.truncated()))
        .toList();
  }
}
