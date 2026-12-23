package org.jobsite.matching.application.query;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.TalentPool;
import org.jobsite.matching.domain.model.TalentPoolMember;
import org.jobsite.matching.domain.policy.CandidateVisibilityPolicy;
import org.jobsite.matching.domain.port.EmployerMembership;

/** The visible members of the talent pool of the employer. */
public final class GetTalentPoolHandler
    implements QueryHandler<GetTalentPool, Page<CandidateCardView>> {

  private final QueryDependencies d;
  private final QueryAccess access;

  public GetTalentPoolHandler(QueryDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.access = new QueryAccess(deps);
  }

  @Override
  public Class<GetTalentPool> queryType() {
    return GetTalentPool.class;
  }

  @Override
  public Result<Page<CandidateCardView>> handle(GetTalentPool q) {
    Result<EmployerMembership> member = access.member(q.actor());
    if (!member.isSuccess()) {
      return Result.failure(member.error());
    }
    TalentPool pool = d.talentPools().findById(member.value().employerId());
    Map<JobSeekerId, SeekerMatchingView> views = new HashMap<>();
    for (SeekerMatchingView v :
        d.seekerViews()
            .findByIds(pool.members().stream().map(TalentPoolMember::jobSeekerId).toList())) {
      views.put(v.jobSeekerId(), v);
    }
    List<SeekerMatchingView> visible =
        pool.members().stream()
            .map(m -> views.get(m.jobSeekerId()))
            .filter(Objects::nonNull)
            .filter(CandidateVisibilityPolicy::isPossibleCandidate)
            .toList();
    int from = (int) Math.min((long) q.page() * q.size(), visible.size());
    int to = (int) Math.min((long) from + q.size(), visible.size());
    List<CandidateCardView> cards =
        visible.subList(from, to).stream().map(v -> CandidateCards.of(v, null)).toList();
    return Result.success(new Page<>(cards, q.page(), q.size(), visible.size()));
  }
}
