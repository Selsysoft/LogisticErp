package org.ece.blackrose.identity.service;

import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.domain.BranchScope;
import org.ece.blackrose.identity.domain.Permission;
import org.ece.blackrose.identity.domain.Role;
import org.ece.blackrose.identity.domain.UserAccount;
import org.ece.blackrose.identity.domain.UserBranch;
import org.ece.blackrose.identity.domain.UserStatus;
import org.ece.blackrose.identity.repository.IdentityRepositories.RefreshTokenRepository;
import org.ece.blackrose.identity.repository.IdentityRepositories.RoleRepository;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserAccountRepository;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserBranchRepository;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.identity.web.IdentityDtos.InviteUserRequest;
import org.ece.blackrose.identity.web.IdentityDtos.UpdateUserRequest;
import org.ece.blackrose.saas.domain.SaasTypes.LimitedResource;
import org.ece.blackrose.saas.service.PlanLimitService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

  private static final UUID NONE = new UUID(0, 0);

  /** Sürücü rolünün kodu (V57 tohumu). */
  private static final String DRIVER_ROLE = "DRIVER";

  private final UserAccountRepository users;
  private final RoleRepository roles;
  private final RefreshTokenRepository refreshTokens;
  private final AccountTokenService accountTokens;
  private final AuditService audit;
  private final PlanLimitService planLimits;
  private final UserBranchRepository userBranches;
  private final UserScopeGuard guard;
  private final ProtectedPermissionGuard protectedGrants;
  private final PasswordEncoder passwordEncoder;

  @SuppressWarnings("java:S107")
  public UserService(
      UserAccountRepository users,
      RoleRepository roles,
      RefreshTokenRepository refreshTokens,
      AccountTokenService accountTokens,
      AuditService audit,
      PlanLimitService planLimits,
      UserBranchRepository userBranches,
      UserScopeGuard guard,
      ProtectedPermissionGuard protectedGrants,
      PasswordEncoder passwordEncoder) {
    this.passwordEncoder = passwordEncoder;
    this.protectedGrants = protectedGrants;
    this.userBranches = userBranches;
    this.guard = guard;
    this.planLimits = planLimits;
    this.users = users;
    this.roles = roles;
    this.refreshTokens = refreshTokens;
    this.accountTokens = accountTokens;
    this.audit = audit;
  }

  /** LIMITED yönetici yalnız kendisini ve kapsamındaki LIMITED kullanıcıları görür. */
  @Transactional(readOnly = true)
  public Page<UserAccount> list(Pageable pageable) {
    Set<UUID> scope = guard.actorScope();
    if (scope == null) {
      return users.findAll(pageable);
    }
    UUID self = AuthenticatedUser.require().id();
    return users.findManageable(self, scope.isEmpty() ? Set.of(NONE) : scope, pageable);
  }

  @Transactional(readOnly = true)
  public UserAccount get(UUID id) {
    UserAccount user = find(id);
    guard.requireManageable(user);
    return user;
  }

  @Transactional
  public UserAccount invite(InviteUserRequest request) {
    String email = AuthService.normalize(request.email());
    if (users.findByEmail(email).isPresent()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "USER_EMAIL_TAKEN", "Bu e-posta zaten kayıtlı.");
    }
    planLimits.require(LimitedResource.USERS);
    List<Role> assigned = findRoles(request.roleIds());
    if (grantsDriverApp(assigned)) {
      planLimits.require(LimitedResource.DRIVER_SEATS);
    }
    requireOwnerForProtected(assigned);
    ensureActorHolds(permissionsOf(assigned));
    if (guard.actorScope() != null && assigned.stream().anyMatch(Role::isOwner)) {
      throw ownerScopeAll();
    }
    String code = normalizeCode(request.userCode());
    requireCodeFree(code, null);
    UserAccount user = new UserAccount(email, request.fullName(), assigned);
    user.updateContact(code, blankToNull(request.mobilePhone()));
    user = users.save(user);
    inheritActorScope(user);
    accountTokens.sendInvite(user);
    audit.record(AuditEvent.USER_INVITED, email, roleCodes(assigned));
    return user;
  }

  /**
   * Şoför hesabı dar yolu (sofor.md SFR-005, A-10): yalnız {@code DRIVER} rolüyle davet. Rol tam
   * olarak {@code DRIVER_APP} taşımalı; kiracı rolü genişletmişse dar yol kapanır (409), çünkü
   * çağıranın {@code USER_MANAGE} izni yoktur ve fazlasını veremez.
   */
  @Transactional
  public UserAccount inviteDriver(String rawEmail, String fullName, String mobilePhone) {
    String email = AuthService.normalize(rawEmail);
    if (users.findByEmail(email).isPresent()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "USER_EMAIL_TAKEN", "Bu e-posta zaten kayıtlı.");
    }
    Role driverRole = plainDriverRole();
    planLimits.require(LimitedResource.USERS);
    planLimits.require(LimitedResource.DRIVER_SEATS);
    UserAccount user = new UserAccount(email, fullName, List.of(driverRole));
    user.updateContact(null, blankToNull(mobilePhone));
    user = users.save(user);
    inheritActorScope(user);
    accountTokens.sendInvite(user);
    audit.record(AuditEvent.USER_INVITED, email, roleCodes(List.of(driverRole)));
    return user;
  }

  /**
   * Toplu şoför hesabı (sofor.md SFR-F12-003, karar 2026-12-20): e-posta yerine kullanıcı adı
   * (kullanıcı kodu); başlangıç şifresi kullanıcı adıyla aynıdır ve ilk girişte değiştirilmesi
   * zorunludur. Davet ve e-posta doğrulaması yoktur; e-posta sütununa teslim edilmeyen yer tutucu
   * yazılır ({@link AccountMailer#PLACEHOLDER_DOMAIN}).
   */
  @Transactional
  public UserAccount createDriverWithUsername(String username, String fullName, String phone) {
    Role driverRole = plainDriverRole();
    String code = normalizeCode(username);
    requireCodeFree(code, null);
    String email = AuthService.normalize(username + AccountMailer.PLACEHOLDER_DOMAIN);
    if (users.findByEmail(email).isPresent()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "USER_EMAIL_TAKEN", "Bu kullanıcı adı zaten kayıtlı.");
    }
    planLimits.require(LimitedResource.USERS);
    planLimits.require(LimitedResource.DRIVER_SEATS);
    UserAccount user = new UserAccount(email, fullName, List.of(driverRole));
    user.updateContact(code, blankToNull(phone));
    user.assignPassword(passwordEncoder.encode(username), true);
    user = users.save(user);
    inheritActorScope(user);
    audit.record(AuditEvent.USER_INVITED, email, roleCodes(List.of(driverRole)));
    return user;
  }

  private Role plainDriverRole() {
    return roles
        .findByCode(DRIVER_ROLE)
        .filter(role -> role.getEffectivePermissions().equals(Set.of(Permission.DRIVER_APP)))
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.CONFLICT,
                    "DRIVER_ROLE_NOT_PLAIN",
                    "Sürücü rolü yalnız sürücü uygulaması iznini taşımıyor; hesabı kullanıcı"
                        + " yönetiminden açın."));
  }

  /**
   * Şoför hesabını kapatır (dar yol): yalnız sürücü-yalnız hesap; silme ile aynı etki (oturumlar
   * düşer, kayıt silinmiş işaretlenir).
   */
  @Transactional
  public void removeDriver(UUID id) {
    UserAccount user = find(id);
    if (!user.getEffectivePermissions().equals(Set.of(Permission.DRIVER_APP))
        || user.getRoles().stream().anyMatch(Role::isOwner)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "USER_NOT_DRIVER_ONLY",
          "Bu hesap sürücü uygulaması dışında da yetki taşıyor; kullanıcı yönetiminden kapatın.");
    }
    guard.requireManageable(user);
    user.disable();
    users.incrementTokenVersion(user.getId());
    user.markDeleted();
    refreshTokens.revokeAllForUser(user.getId(), Instant.now());
    audit.record(AuditEvent.USER_DELETED, user.getEmail(), null);
  }

  /** Sürücü izni rol izninden gelir; patron rolü zımni izinle koltuk tüketmez. */
  private static boolean grantsDriverApp(Collection<Role> assigned) {
    return assigned.stream()
        .anyMatch(
            role ->
                !role.isOwner() && role.getEffectivePermissions().contains(Permission.DRIVER_APP));
  }

  private static boolean holdsDriverApp(UserAccount user) {
    return grantsDriverApp(user.getRoles());
  }

  private static String normalizeCode(String code) {
    String trimmed = blankToNull(code);
    return trimmed == null ? null : trimmed.toUpperCase(Locale.ROOT);
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  private void requireCodeFree(String code, UUID selfId) {
    if (code != null
        && users.findByUserCode(code).filter(other -> !other.getId().equals(selfId)).isPresent()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "USER_CODE_TAKEN", "Bu kullanıcı kodu başka bir kullanıcıda var.");
    }
  }

  /** Tenant sağlama sırasında çağrılır: henüz oturum olmadığı için yetki kontrolü yoktur. */
  @Transactional
  public void ensureOwner(String rawEmail, String fullName) {
    String email = AuthService.normalize(rawEmail);
    if (users.findByEmail(email).isPresent()) {
      return;
    }
    Role owner = roles.findByCode(Role.OWNER_CODE).orElseThrow();
    accountTokens.sendInvite(users.save(new UserAccount(email, fullName, List.of(owner))));
  }

  /** Kiracıda giriş yapabilecek ya da daveti bekleyen bir patron var mı (DA 0.9 kurtarma). */
  @Transactional(readOnly = true)
  public boolean hasOwner() {
    return users.countUsableOwners() > 0;
  }

  @Transactional
  public UserAccount update(UUID id, UpdateUserRequest request) {
    UserAccount user = find(id);
    if (!request.enabled()) {
      ensureNotSelf(user);
    }
    ensureActorHolds(user.getEffectivePermissions());
    guard.requireManageable(user);
    List<Role> assigned = findRoles(request.roleIds());
    // Korumalı izin denetimi yalnız yeni eklenen rollere: mevcut rolü değişmeyen kullanıcının adı
    // ya da durumu sahip olmayan yöneticiyle de güncellenebilir (RoleService.update ile aynı).
    Set<UUID> current = new HashSet<>();
    user.getRoles().forEach(role -> current.add(role.getId()));
    requireOwnerForProtected(
        assigned.stream().filter(role -> !current.contains(role.getId())).toList());
    ensureActorHolds(permissionsOf(assigned));
    if (assigned.stream().anyMatch(Role::isOwner) && user.getBranchScope() == BranchScope.LIMITED) {
      throw ownerScopeAll();
    }

    boolean staysOwner = request.enabled() && assigned.stream().anyMatch(Role::isOwner);
    ensureAnotherOwnerRemains(user, staysOwner);

    boolean wasDriver = user.getStatus() != UserStatus.DISABLED && holdsDriverApp(user);
    boolean becomesDriver = request.enabled() && grantsDriverApp(assigned);
    if (becomesDriver && !wasDriver) {
      planLimits.require(LimitedResource.DRIVER_SEATS);
    }
    user.updateProfile(request.fullName(), assigned);
    if (request.userCode() != null || request.mobilePhone() != null) {
      String code =
          request.userCode() == null ? user.getUserCode() : normalizeCode(request.userCode());
      requireCodeFree(code, user.getId());
      user.updateContact(
          code,
          request.mobilePhone() == null
              ? user.getMobilePhone()
              : blankToNull(request.mobilePhone()));
    }
    if (request.enabled() && user.getStatus() == UserStatus.DISABLED) {
      planLimits.require(LimitedResource.USERS);
      user.enable();
      audit.record(AuditEvent.USER_ENABLED, user.getEmail(), null);
    } else if (!request.enabled() && user.getStatus() != UserStatus.DISABLED) {
      user.disable();
      users.incrementTokenVersion(user.getId());
      refreshTokens.revokeAllForUser(user.getId(), Instant.now());
      audit.record(AuditEvent.USER_DISABLED, user.getEmail(), null);
    }
    audit.record(AuditEvent.USER_UPDATED, user.getEmail(), roleCodes(assigned));
    return user;
  }

  @Transactional
  public void delete(UUID id) {
    UserAccount user = find(id);
    ensureNotSelf(user);
    ensureActorHolds(user.getEffectivePermissions());
    guard.requireManageable(user);
    ensureAnotherOwnerRemains(user, false);
    user.disable();
    users.incrementTokenVersion(user.getId());
    user.markDeleted();
    refreshTokens.revokeAllForUser(user.getId(), Instant.now());
    audit.record(AuditEvent.USER_DELETED, user.getEmail(), null);
  }

  @Transactional
  public void resendInvite(UUID id) {
    UserAccount user = find(id);
    guard.requireManageable(user);
    if (user.getStatus() != UserStatus.INVITED) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "USER_NOT_INVITED", "Kullanıcı daveti zaten kabul etmiş.");
    }
    accountTokens.sendInvite(user);
  }

  /**
   * LIMITED yöneticinin davet ettiği kullanıcı aynı kapsamla başlar (yöneticinin iş yerleri ve
   * varsayılan iş yeri); ALL yöneticinin davet ettiği kullanıcı ALL'dır.
   */
  private void inheritActorScope(UserAccount user) {
    Set<UUID> scope = guard.actorScope();
    if (scope == null) {
      return;
    }
    UUID defaultBranch =
        users
            .findById(AuthenticatedUser.require().id())
            .map(UserAccount::getDefaultBranchId)
            .filter(scope::contains)
            .orElse(null);
    user.updateBranchScope(BranchScope.LIMITED, defaultBranch);
    scope.forEach(branchId -> userBranches.save(new UserBranch(user.getId(), branchId)));
  }

  /** Patron rolü yalnız tüm iş yerlerini gören kullanıcıya verilir (§4.15). */
  private static BusinessException ownerScopeAll() {
    return new BusinessException(
        HttpStatus.CONFLICT, "OWNER_SCOPE_ALL", "Patron kullanıcı tüm iş yerlerini görür.");
  }

  /** Kullanıcı kendi hesabını devre dışı bırakamaz ya da silemez (DA 3.14). */
  private static void ensureNotSelf(UserAccount user) {
    if (AuthenticatedUser.current().map(actor -> actor.id().equals(user.getId())).orElse(false)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "SELF_DISABLE_NOT_ALLOWED",
          "Kendi hesabınızı devre dışı bırakamazsınız.");
    }
  }

  private void ensureAnotherOwnerRemains(UserAccount user, boolean staysOwner) {
    if (user.isActiveOwner() && !staysOwner && users.countActiveOwners() <= 1) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "LAST_OWNER", "Son aktif yönetici kaldırılamaz.");
    }
  }

  /** Kullanıcı sahip olmadığı bir yetkiyi başkasına veremez ve kendinden yetkiliyi değiştiremez. */
  static void ensureActorHolds(Collection<Permission> permissions) {
    Set<String> held = new HashSet<>();
    for (GrantedAuthority authority :
        SecurityContextHolder.getContext().getAuthentication().getAuthorities()) {
      held.add(authority.getAuthority());
    }
    if (!permissions.stream().map(Enum::name).allMatch(held::contains)) {
      throw new BusinessException(
          HttpStatus.FORBIDDEN, "PRIVILEGE_ESCALATION", "Sahip olmadığınız yetkiyi veremezsiniz.");
    }
  }

  private UserAccount find(UUID id) {
    return users
        .findById(id)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Kullanıcı bulunamadı."));
  }

  private List<Role> findRoles(Set<UUID> ids) {
    List<Role> found = roles.findAllById(ids);
    if (found.size() != ids.size()) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "ROLE_NOT_FOUND", "Rol bulunamadı.");
    }
    return found;
  }

  /**
   * Korumalı (maaş) izin taşıyan rolü yalnız sahip atar (P5-B1). PATRON rolünün kendisi bu denetime
   * girmez; onu {@link #ensureActorHolds} zaten yalnız sahibe bırakır.
   */
  private void requireOwnerForProtected(Collection<Role> assigned) {
    protectedGrants.requireOwnerFor(
        permissionsOf(assigned.stream().filter(role -> !role.isOwner()).toList()));
  }

  private static Set<Permission> permissionsOf(Collection<Role> assigned) {
    Set<Permission> result = new HashSet<>();
    assigned.forEach(role -> result.addAll(role.getEffectivePermissions()));
    return result;
  }

  private static String roleCodes(Collection<Role> assigned) {
    return assigned.stream().map(Role::getCode).sorted().toList().toString();
  }
}
