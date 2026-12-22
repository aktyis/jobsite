package org.jobsite.matching.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.TalentPool;
import org.jobsite.matching.domain.port.EmployerMembership;

/** Removes a candidate from the talent pool of the employer. */
public final class RemoveCandidateFromTalentPoolHandler
    implements CommandHandler<RemoveCandidateFromTalentPool, Void> {

  private final CommandDependencies d;
  private final EmployerAccess access;

  public RemoveCandidateFromTalentPoolHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.access = new EmployerAccess(d.memberships(), d.jobViews());
  }

  @Override
  public Class<RemoveCandidateFromTalentPool> commandType() {
    return RemoveCandidateFromTalentPool.class;
  }

  @Override
  public Result<Void> handle(RemoveCandidateFromTalentPool c) {
    Result<EmployerMembership> member = access.member(c.actor());
    if (!member.isSuccess()) {
      return Result.failure(member.error());
    }
    TalentPool pool = d.talentPools().findById(member.value().employerId());
    Result<Void> removed = pool.remove(c.seeker());
    if (!removed.isSuccess()) {
      return removed;
    }
    d.talentPools().save(pool);
    return Result.success();
  }
}
