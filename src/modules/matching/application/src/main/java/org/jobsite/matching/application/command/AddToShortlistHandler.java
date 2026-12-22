package org.jobsite.matching.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.MatchingErrors;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.Shortlist;
import org.jobsite.matching.domain.policy.CandidateVisibilityPolicy;
import org.jobsite.matching.domain.port.EmployerMembership;

/** Adds a seeker to the shortlist of a job by hand. */
public final class AddToShortlistHandler implements CommandHandler<AddToShortlist, Void> {

  private final CommandDependencies d;
  private final EmployerAccess access;

  private final PurgedSeekerGuard guard;

  public AddToShortlistHandler(CommandDependencies deps, PurgedSeekerGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
    this.access = new EmployerAccess(d.memberships(), d.jobViews());
  }

  @Override
  public Class<AddToShortlist> commandType() {
    return AddToShortlist.class;
  }

  @Override
  public Result<Void> handle(AddToShortlist c) {
    Result<EmployerMembership> member = access.member(c.actor());
    if (!member.isSuccess()) {
      return Result.failure(member.error());
    }
    Result<JobMatchingView> job = access.ownedJob(member.value(), c.job(), true);
    if (!job.isSuccess()) {
      return Result.failure(job.error());
    }
    // INV-BC11-36: the seeker lock and the tombstone first, so a purge cannot interleave.
    if (guard.blocks(c.seeker(), "AddToShortlist")) {
      return Result.failure(MatchingErrors.candidateNotFound());
    }
    Optional<SeekerMatchingView> seeker = d.seekerViews().findById(c.seeker());
    if (seeker.isEmpty() || !CandidateVisibilityPolicy.isPossibleCandidate(seeker.get())) {
      return Result.failure(MatchingErrors.candidateNotFound());
    }
    Shortlist shortlist =
        d.shortlists()
            .findById(c.job())
            .orElseGet(() -> Shortlist.open(c.job(), member.value().employerId()));
    Result<Void> added =
        shortlist.addManual(c.seeker(), c.actor().userAccountId(), d.clock().instant());
    if (!added.isSuccess()) {
      return added;
    }
    d.shortlists().save(shortlist);
    return Result.success();
  }
}
