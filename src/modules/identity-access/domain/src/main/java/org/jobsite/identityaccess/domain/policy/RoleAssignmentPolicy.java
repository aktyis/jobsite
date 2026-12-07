package org.jobsite.identityaccess.domain.policy;

import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.identityaccess.domain.model.AccountType;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;

/**
 * Which role may be held by which account (INV-BC01-12, INV-BC01-20): SEEKER exactly JOB_SEEKER;
 * EMPLOYER at most one of EMPLOYER_OWNER / EMPLOYER_RECRUITER; administrative roles and PARTNER
 * only on STAFF (Q-BC01-P10).
 */
public final class RoleAssignmentPolicy {

  private RoleAssignmentPolicy() {}

  /** Whether the role is an employer role. */
  public static boolean isEmployerRole(Role role) {
    return role == Role.EMPLOYER_OWNER || role == Role.EMPLOYER_RECRUITER;
  }

  /** Whether the role may be held by a STAFF account. */
  public static boolean isStaffRole(Role role) {
    return role.isAdministrative() || role == Role.PARTNER;
  }

  /**
   * Checks one role for an account.
   *
   * @return success or {@code IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE}
   */
  public static Result<Void> canAssign(
      AccountType type, Set<Role> current, Role role, CallerKind caller) {
    if (role == null) {
      return notAssignable();
    }
    boolean allowed =
        switch (caller) {
          case PROVISIONING ->
              switch (type) {
                case SEEKER -> role == Role.JOB_SEEKER;
                case EMPLOYER -> isEmployerRole(role);
                case STAFF -> isStaffRole(role);
              };
          case ADMIN -> type == AccountType.STAFF && isStaffRole(role);
          case EMPLOYER_MEMBERSHIP ->
              type == AccountType.EMPLOYER
                  && isEmployerRole(role)
                  && current.stream().noneMatch(r -> isEmployerRole(r) && r != role);
        };
    return allowed ? Result.success() : notAssignable();
  }

  private static Result<Void> notAssignable() {
    return Result.failure(IdentityAccessErrors.roleNotAssignable());
  }
}
