package org.jobsite.matching.application.query;

import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.MatchingErrors;
import org.jobsite.matching.domain.port.EmployerMembership;
import org.jobsite.matching.domain.port.EmployerMembershipPort;
import org.jobsite.matching.domain.repository.JobMatchingViewRepository;

/** Foundations 8.3 for the employer-facing queries. */
final class QueryAccess {

  private final EmployerMembershipPort memberships;
  private final JobMatchingViewRepository jobViews;

  QueryAccess(QueryDependencies d) {
    this.memberships = d.memberships();
    this.jobViews = d.jobViews();
  }

  Result<EmployerMembership> member(Actor actor) {
    if (actor == null
        || actor.userAccountId() == null
        || !actor.hasAnyRole(Role.EMPLOYER_OWNER, Role.EMPLOYER_RECRUITER)) {
      return Result.failure(MatchingErrors.notEmployerMember());
    }
    return memberships
        .findByUserAccountId(actor.userAccountId())
        .<Result<EmployerMembership>>map(Result::success)
        .orElseGet(() -> Result.failure(MatchingErrors.notEmployerMember()));
  }

  Result<JobMatchingView> ownedJob(EmployerMembership membership, JobPostingId job) {
    Optional<JobMatchingView> view = jobViews.findById(job);
    if (view.isEmpty()) {
      return Result.failure(MatchingErrors.jobNotFound());
    }
    if (view.get().employerId() == null
        || !view.get().employerId().equals(membership.employerId())) {
      return Result.failure(MatchingErrors.notJobOwner());
    }
    return Result.success(view.get());
  }
}
