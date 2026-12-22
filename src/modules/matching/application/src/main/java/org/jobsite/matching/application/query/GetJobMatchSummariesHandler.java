package org.jobsite.matching.application.query;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.Shortlist;
import org.jobsite.matching.domain.policy.CandidateVisibilityPolicy;
import org.jobsite.matching.domain.port.EmployerMembership;

/** The dashboard of the jobs of the employer. */
public final class GetJobMatchSummariesHandler
    implements QueryHandler<GetJobMatchSummaries, List<JobMatchSummary>> {

  private final QueryDependencies d;
  private final QueryAccess access;

  public GetJobMatchSummariesHandler(QueryDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.access = new QueryAccess(deps);
  }

  @Override
  public Class<GetJobMatchSummaries> queryType() {
    return GetJobMatchSummaries.class;
  }

  @Override
  public Result<List<JobMatchSummary>> handle(GetJobMatchSummaries q) {
    Result<EmployerMembership> member = access.member(q.actor());
    if (!member.isSuccess()) {
      return Result.failure(member.error());
    }
    List<JobMatchSummary> out = new ArrayList<>();
    for (JobMatchingView job : d.jobViews().findByEmployer(member.value().employerId())) {
      List<Match> above =
          d.matches()
              .findAboveThresholdByJob(
                  job.jobPostingId(), 0, GetRankedCandidatesHandler.MATCH_WINDOW);
      Optional<Shortlist> shortlist = d.shortlists().findById(job.jobPostingId());
      Set<JobSeekerId> ids = new HashSet<>();
      above.forEach(m -> ids.add(m.id().jobSeekerId()));
      shortlist.ifPresent(s -> s.entries().forEach(e -> ids.add(e.jobSeekerId())));
      Set<JobSeekerId> visible = new HashSet<>();
      for (SeekerMatchingView v : d.seekerViews().findByIds(ids)) {
        if (CandidateVisibilityPolicy.isPossibleCandidate(v)) {
          visible.add(v.jobSeekerId());
        }
      }
      int matched =
          (int) above.stream().filter(m -> visible.contains(m.id().jobSeekerId())).count();
      int shortlisted =
          shortlist
              .map(s ->
                  (int) s.entries().stream().filter(e -> visible.contains(e.jobSeekerId())).count())
              .orElse(0);
      out.add(
          new JobMatchSummary(
              job.jobPostingId(),
              matched,
              shortlisted,
              job.recommendable(),
              shortlist.map(Shortlist::activeView).orElse(!job.archived())));
    }
    return Result.success(out);
  }
}
