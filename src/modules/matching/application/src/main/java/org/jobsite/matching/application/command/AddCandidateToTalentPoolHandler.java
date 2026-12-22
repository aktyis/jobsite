package org.jobsite.matching.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.matching.contracts.events.CandidateAddedToTalentPool;
import org.jobsite.matching.domain.model.MatchingErrors;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.TalentPool;
import org.jobsite.matching.domain.policy.CandidateVisibilityPolicy;
import org.jobsite.matching.domain.port.EmployerMembership;

/** Saves a candidate in the talent pool of the employer; publishes #17. */
public final class AddCandidateToTalentPoolHandler
    implements CommandHandler<AddCandidateToTalentPool, Void> {

  private final CommandDependencies d;
  private final EmployerAccess access;

  public AddCandidateToTalentPoolHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.access = new EmployerAccess(d.memberships(), d.jobViews());
  }

  @Override
  public Class<AddCandidateToTalentPool> commandType() {
    return AddCandidateToTalentPool.class;
  }

  @Override
  public Result<Void> handle(AddCandidateToTalentPool c) {
    Result<EmployerMembership> member = access.member(c.actor());
    if (!member.isSuccess()) {
      return Result.failure(member.error());
    }
    Optional<SeekerMatchingView> seeker = d.seekerViews().findById(c.seeker());
    if (seeker.isEmpty() || !CandidateVisibilityPolicy.isPossibleCandidate(seeker.get())) {
      return Result.failure(MatchingErrors.candidateNotFound());
    }
    EmployerId employer = member.value().employerId();
    TalentPool pool = d.talentPools().findById(employer);
    Result<Void> added = pool.add(c.seeker(), c.actor().userAccountId(), d.clock().instant());
    if (!added.isSuccess()) {
      return added;
    }
    d.talentPools().save(pool);
    pool.pullDomainEvents();
    d.events().publish(new CandidateAddedToTalentPool(employer.value(), employer, c.seeker()));
    return Result.success();
  }
}
