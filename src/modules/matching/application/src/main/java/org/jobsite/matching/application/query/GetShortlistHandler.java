package org.jobsite.matching.application.query;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.GenerationStamp;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchState;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.Shortlist;
import org.jobsite.matching.domain.model.ShortlistEntry;
import org.jobsite.matching.domain.policy.CandidateVisibilityPolicy;
import org.jobsite.matching.domain.port.EmployerMembership;

/** The shortlist of a job; entries of seekers who are not visible are hidden at read time. */
public final class GetShortlistHandler implements QueryHandler<GetShortlist, ShortlistView> {

  private final QueryDependencies d;
  private final QueryAccess access;

  public GetShortlistHandler(QueryDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.access = new QueryAccess(deps);
  }

  @Override
  public Class<GetShortlist> queryType() {
    return GetShortlist.class;
  }

  @Override
  public Result<ShortlistView> handle(GetShortlist q) {
    Result<EmployerMembership> member = access.member(q.actor());
    if (!member.isSuccess()) {
      return Result.failure(member.error());
    }
    Result<JobMatchingView> job = access.ownedJob(member.value(), q.job());
    if (!job.isSuccess()) {
      return Result.failure(job.error());
    }
    Optional<Shortlist> found = d.shortlists().findById(q.job());
    if (found.isEmpty()) {
      return Result.success(
          new ShortlistView(q.job(), null, null, !job.value().archived(), List.of()));
    }
    Shortlist shortlist = found.get();
    Map<JobSeekerId, SeekerMatchingView> views = new HashMap<>();
    for (SeekerMatchingView v :
        d.seekerViews()
            .findByIds(shortlist.entries().stream().map(ShortlistEntry::jobSeekerId).toList())) {
      views.put(v.jobSeekerId(), v);
    }
    Map<JobSeekerId, Match> matches = new HashMap<>();
    for (Match m : d.matches().findByJobAndSeekers(q.job(), new ArrayList<>(views.keySet()))) {
      matches.put(m.id().jobSeekerId(), m);
    }
    List<ShortlistEntryView> entries = new ArrayList<>();
    for (ShortlistEntry e : shortlist.entries()) {
      SeekerMatchingView view = views.get(e.jobSeekerId());
      if (view == null || !CandidateVisibilityPolicy.isPossibleCandidate(view)) {
        continue;
      }
      Match match = matches.get(e.jobSeekerId());
      if (match != null && match.state() == MatchState.WITHDRAWN) {
        match = null;
      }
      entries.add(
          new ShortlistEntryView(
              e.jobSeekerId(),
              e.origin(),
              e.rankAtGeneration(),
              e.addedAt(),
              CandidateCards.of(view, match)));
    }
    GenerationStamp stamp = shortlist.generatedWith();
    return Result.success(
        new ShortlistView(
            q.job(),
            stamp == null ? null : stamp.generatedAt(),
            stamp == null ? null : stamp.policyVersion().value(),
            shortlist.activeView(),
            entries));
  }
}
