package org.jobsite.matching.application.command;

import java.util.Optional;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.MatchingErrors;
import org.jobsite.matching.domain.port.EmployerMembership;
import org.jobsite.matching.domain.port.EmployerMembershipPort;
import org.jobsite.matching.domain.repository.JobMatchingViewRepository;

/** Foundations 8.3: the employer of the acting user, and ownership of a job. */
final class EmployerAccess {

  private final EmployerMembershipPort memberships;
  private final JobMatchingViewRepository jobViews;

  EmployerAccess(EmployerMembershipPort memberships, JobMatchingViewRepository jobViews) {
    this.memberships = memberships;
    this.jobViews = jobViews;
  }

  /** The membership of an EMPLOYER_OWNER / EMPLOYER_RECRUITER, else NOT_EMPLOYER_MEMBER. */
  Result<EmployerMembership> member(Actor actor) {
    if (actor == null
        || actor.userAccountId() == null
        || !actor.hasAnyRole(Role.EMPLOYER_OWNER, Role.EMPLOYER_RECRUITER)) {
      return Result.failure(MatchingErrors.notEmployerMember());
    }
    Optional<EmployerMembership> membership =
        memberships.findByUserAccountId(actor.userAccountId());
    return membership
        .<Result<EmployerMembership>>map(Result::success)
        .orElseGet(() -> Result.failure(MatchingErrors.notEmployerMember()));
  }

  /** A job of the member's employer; partner jobs fail with {@code noEmployer} when asked to. */
  Result<JobMatchingView> ownedJob(
      EmployerMembership membership, JobPostingId job, boolean failIfNoEmployer) {
    Optional<JobMatchingView> view = jobViews.findById(job);
    if (view.isEmpty()) {
      return Result.failure(MatchingErrors.jobNotFound());
    }
    if (view.get().employerId() == null) {
      Error e = failIfNoEmployer ? MatchingErrors.jobHasNoEmployer() : MatchingErrors.notJobOwner();
      return Result.failure(e);
    }
    if (!view.get().employerId().equals(membership.employerId())) {
      return Result.failure(MatchingErrors.notJobOwner());
    }
    return Result.success(view.get());
  }
}
