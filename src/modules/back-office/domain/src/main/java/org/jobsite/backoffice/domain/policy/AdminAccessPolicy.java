package org.jobsite.backoffice.domain.policy;

import org.jobsite.backoffice.domain.model.BackOfficeErrors;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;

/**
 * Staff access (INV-BC14-08): a human with MFA and a role of the area. MFA is checked before the
 * role, so a staff member without MFA always gets {@code COMMON_MFA_REQUIRED}.
 */
public final class AdminAccessPolicy {

  private AdminAccessPolicy() {}

  public static Result<Void> check(Actor actor, AdminArea area) {
    if (actor == null || actor.userAccountId() == null) {
      return Result.failure(BackOfficeErrors.forbidden());
    }
    boolean staff =
        switch (area) {
          case VERIFICATION -> actor.hasAnyRole(Role.ADMIN, Role.VERIFICATION_OFFICER);
          case ADMIN_ONLY -> actor.hasRole(Role.ADMIN);
          case MATCHING_POLICY -> actor.hasAnyRole(Role.ADMIN, Role.MATCHING_POLICY_OWNER);
        };
    boolean anyStaff =
        actor.hasAnyRole(
            Role.ADMIN, Role.VERIFICATION_OFFICER, Role.MATCHING_POLICY_OWNER, Role.CONTENT_EDITOR);
    if (!actor.mfaVerified() && anyStaff) {
      return Result.failure(BackOfficeErrors.mfaRequired());
    }
    if (!staff) {
      return Result.failure(BackOfficeErrors.forbidden());
    }
    return Result.success();
  }
}
