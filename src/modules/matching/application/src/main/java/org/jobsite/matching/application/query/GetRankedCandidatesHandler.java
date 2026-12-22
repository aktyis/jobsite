package org.jobsite.matching.application.query;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.RankedCandidate;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.port.EmployerMembership;
import org.jobsite.matching.domain.service.CandidateRanker;

/** The ranked candidates of a job as its employer sees them. */
public final class GetRankedCandidatesHandler
    implements QueryHandler<GetRankedCandidates, Page<CandidateCardView>> {

  /**
   * The ranked list is built from the best {@code MATCH_WINDOW} above-threshold matches of the job
   * (score order). Candidates beyond this window are not reachable through this query and the total
   * is capped with it; employers narrow with candidate search instead. Deliberate cap (code review
   * S4), revisit with the indexed search pre-filter in Phase 5.
   */
  static final int MATCH_WINDOW = 5000;

  private final QueryDependencies d;
  private final QueryAccess access;
  private final CandidateRanker ranker = new CandidateRanker();

  public GetRankedCandidatesHandler(QueryDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.access = new QueryAccess(deps);
  }

  @Override
  public Class<GetRankedCandidates> queryType() {
    return GetRankedCandidates.class;
  }

  @Override
  public Result<Page<CandidateCardView>> handle(GetRankedCandidates q) {
    Result<EmployerMembership> member = access.member(q.actor());
    if (!member.isSuccess()) {
      return Result.failure(member.error());
    }
    Result<JobMatchingView> job = access.ownedJob(member.value(), q.job());
    if (!job.isSuccess()) {
      return Result.failure(job.error());
    }
    if (!job.value().recommendable()) {
      return Result.success(new Page<>(List.of(), q.page(), q.size(), 0));
    }
    List<Match> matches = d.matches().findAboveThresholdByJob(q.job(), 0, MATCH_WINDOW);
    Map<JobSeekerId, SeekerMatchingView> seekers = new HashMap<>();
    for (SeekerMatchingView v :
        d.seekerViews().findByIds(matches.stream().map(m -> m.id().jobSeekerId()).toList())) {
      seekers.put(v.jobSeekerId(), v);
    }
    List<RankedCandidate> ranked =
        ranker.rankCandidates(matches, seekers, d.qualifications().findById(q.job()));
    Map<JobSeekerId, Match> byId = new HashMap<>();
    matches.forEach(m -> byId.put(m.id().jobSeekerId(), m));
    int from = (int) Math.min((long) q.page() * q.size(), ranked.size());
    int to = (int) Math.min((long) from + q.size(), ranked.size());
    List<CandidateCardView> cards =
        ranked.subList(from, to).stream()
            .map(r -> CandidateCards.of(seekers.get(r.id()), byId.get(r.id())))
            .toList();
    return Result.success(new Page<>(cards, q.page(), q.size(), ranked.size()));
  }
}
