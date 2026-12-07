package org.jobsite.identityaccess.domain.service;

import java.time.Instant;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.AccountType;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.LoginIdentity;
import org.jobsite.identityaccess.domain.model.UserAccount;
import org.jobsite.identityaccess.domain.policy.CallerKind;
import org.jobsite.identityaccess.domain.policy.RoleAssignmentPolicy;

/**
 * Creates accounts (package §7): SEEKER with exactly JOB_SEEKER, EMPLOYER with at most one employer
 * role (none allowed, Q-BC01-P12), STAFF with at least one staff role (INV-BC01-12).
 */
public final class UserAccountFactory {

  private UserAccountFactory() {}

  /**
   * The new account, or {@code IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE}.
   *
   * @param roles the initial roles (empty only for EMPLOYER)
   */
  public static Result<UserAccount> create(
      UserAccountId id,
      AccountType type,
      LoginIdentity identity,
      Language language,
      Set<Role> roles,
      Instant now) {
    Set<Role> initial = roles == null ? Set.of() : Set.copyOf(roles);
    boolean sizeOk =
        switch (type) {
          case SEEKER -> initial.size() == 1;
          case EMPLOYER -> initial.size() <= 1;
          case STAFF -> !initial.isEmpty();
        };
    if (!sizeOk) {
      return Result.failure(IdentityAccessErrors.roleNotAssignable());
    }
    for (Role role : initial) {
      Result<Void> allowed =
          RoleAssignmentPolicy.canAssign(type, Set.of(), role, CallerKind.PROVISIONING);
      if (allowed.isFailure()) {
        return Result.failure(allowed.error());
      }
    }
    return Result.success(UserAccount.create(id, type, identity, language, initial, now));
  }
}
