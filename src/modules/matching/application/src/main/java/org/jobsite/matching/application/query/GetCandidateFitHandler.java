package org.jobsite.matching.application.query;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchId;
import org.jobsite.matching.domain.model.MatchState;
import org.jobsite.matching.domain.model.MatchingErrors;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.policy.CandidateVisibilityPolicy;
import org.jobsite.matching.domain.port.EmployerMembership;

/** Why one candidate fits one job; unknown, private and inactive seekers are not found. */
public final class GetCandidateFitHandler
    implements QueryHandler<GetCandidateFit, CandidateCardView> {

  private final QueryDependencies d;
  private final QueryAccess access;

  public GetCandidateFitHandler(QueryDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.access = new QueryAccess(deps);
  }

  @Override
  public Class<GetCandidateFit> queryType() {
    return GetCandidateFit.class;
  }

  @Override
  public Result<CandidateCardView> handle(GetCandidateFit q) {
    Result<EmployerMembership> member = access.member(q.actor());
    if (!member.isSuccess()) {
      return Result.failure(member.error());
    }
    Result<JobMatchingView> job = access.ownedJob(member.value(), q.job());
    if (!job.isSuccess()) {
      return Result.failure(job.error());
    }
    Optional<SeekerMatchingView> seeker = d.seekerViews().findById(q.seeker());
    if (seeker.isEmpty() || !CandidateVisibilityPolicy.isPossibleCandidate(seeker.get())) {
      return Result.failure(MatchingErrors.candidateNotFound());
    }
    Optional<Match> match =
        d.matches()
            .findById(new MatchId(q.seeker(), q.job()))
            .filter(m -> m.state() != MatchState.WITHDRAWN);
    if (match.isEmpty()) {
      return Result.failure(MatchingErrors.candidateNotFound());
    }
    return Result.success(CandidateCards.of(seeker.get(), match.get()));
  }
}
