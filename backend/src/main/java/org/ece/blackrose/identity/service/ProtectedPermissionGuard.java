package org.ece.blackrose.identity.service;

import java.util.Collection;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.identity.domain.Permission;
import org.ece.blackrose.identity.domain.UserAccount;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserAccountRepository;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Korumalı izin (maaş, P5-B1 9.23) yalnız sahip (PATRON rolündeki kullanıcı) tarafından bir role ya
 * da kullanıcıya verilir; {@code ROLE_MANAGE}/{@code USER_MANAGE} tek başına yetmez.
 */
@Component
public class ProtectedPermissionGuard {

  private final UserAccountRepository users;

  public ProtectedPermissionGuard(UserAccountRepository users) {
    this.users = users;
  }

  /** Verilen izinlerde korumalı izin varsa işlemi yapan sahip olmalı; değilse 403. */
  public void requireOwnerFor(Collection<Permission> granted) {
    if (granted.stream().noneMatch(Permission::isProtectedGrant)) {
      return;
    }
    boolean owner =
        AuthenticatedUser.current()
            .flatMap(actor -> users.findById(actor.id()))
            .map(UserAccount::isOwner)
            .orElse(false);
    if (!owner) {
      throw new BusinessException(
          HttpStatus.FORBIDDEN,
          "PROTECTED_PERMISSION",
          "Maaş izinlerini yalnız firma sahibi verebilir.");
    }
  }
}
