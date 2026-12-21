package org.jobsite.employer.domain.policy;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.model.EmployerMembership;
import org.jobsite.employer.domain.model.MembershipRole;

/**
 * Role matrix (INV-12, G-XQ-34) and company document access (INV-04). Every check uses the actor's
 * user account and its membership of THAT employer, never the role alone.
 */
public final class EmployerAccess {

  private EmployerAccess() {}

  /** {@code _NOT_OWNER} unless the actor is an OWNER member of the employer. */
  public static Result<Void> requireOwner(Employer employer, Actor actor) {
    return isOwner(employer, actor) ? Result.success() : Result.failure(EmployerErrors.notOwner());
  }

  /** {@code _NOT_MEMBER} (403) unless the actor is a member of the employer. */
  public static Result<EmployerMembership> requireMember(Employer employer, Actor actor) {
    return actor.userAccountId() == null
        ? Result.failure(EmployerErrors.notMember(true))
        : employer
            .membershipOf(actor.userAccountId())
            .map(Result::success)
            .orElseGet(() -> Result.failure(EmployerErrors.notMember(true)));
  }

  /** Documents: the OWNER of the employer, ADMIN or VERIFICATION_OFFICER (INV-04). */
  public static Result<Void> requireDocumentReader(Employer employer, Actor actor) {
    return isOwner(employer, actor) || actor.hasAnyRole(Role.ADMIN, Role.VERIFICATION_OFFICER)
        ? Result.success()
        : Result.failure(EmployerErrors.forbidden());
  }

  private static boolean isOwner(Employer employer, Actor actor) {
    return actor.userAccountId() != null
        && employer
            .membershipOf(actor.userAccountId())
            .filter(m -> m.role() == MembershipRole.OWNER)
            .isPresent();
  }
}
