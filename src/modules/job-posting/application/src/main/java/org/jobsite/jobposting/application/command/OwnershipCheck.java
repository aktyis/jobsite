package org.jobsite.jobposting.application.command;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.jobposting.domain.model.JobPostingErrors;
import org.jobsite.jobposting.domain.port.EmployerMembershipPort;

/** The employer an actor acts for; OWNER and RECRUITER have equal posting rights (G-XQ-34). */
public final class OwnershipCheck {

  private OwnershipCheck() {}

  public static Result<EmployerId> resolveEmployer(
      EmployerMembershipPort memberships, Actor actor) {
    if (actor == null || actor.userAccountId() == null) {
      return Result.failure(JobPostingErrors.notEmployerMember());
    }
    return memberships
        .findByUserAccountId(actor.userAccountId())
        .<Result<EmployerId>>map(m -> Result.success(m.employerId()))
        .orElseGet(() -> Result.failure(JobPostingErrors.notEmployerMember()));
  }
}
