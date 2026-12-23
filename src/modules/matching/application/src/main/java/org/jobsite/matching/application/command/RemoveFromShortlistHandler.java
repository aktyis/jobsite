package org.jobsite.matching.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.MatchingErrors;
import org.jobsite.matching.domain.model.Shortlist;
import org.jobsite.matching.domain.port.EmployerMembership;

/** Removes a seeker from a shortlist; the generator will not bring the seeker back. */
public final class RemoveFromShortlistHandler implements CommandHandler<RemoveFromShortlist, Void> {

  private final CommandDependencies d;
  private final EmployerAccess access;

  public RemoveFromShortlistHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.access = new EmployerAccess(d.memberships(), d.jobViews());
  }

  @Override
  public Class<RemoveFromShortlist> commandType() {
    return RemoveFromShortlist.class;
  }

  @Override
  public Result<Void> handle(RemoveFromShortlist c) {
    Result<EmployerMembership> member = access.member(c.actor());
    if (!member.isSuccess()) {
      return Result.failure(member.error());
    }
    Result<JobMatchingView> job = access.ownedJob(member.value(), c.job(), false);
    if (!job.isSuccess()) {
      return Result.failure(job.error());
    }
    Optional<Shortlist> shortlist = d.shortlists().findById(c.job());
    if (shortlist.isEmpty()) {
      return Result.failure(MatchingErrors.notOnShortlist());
    }
    Result<Void> removed = shortlist.get().removeManual(c.seeker());
    if (!removed.isSuccess()) {
      return removed;
    }
    d.shortlists().save(shortlist.get());
    return Result.success();
  }
}
