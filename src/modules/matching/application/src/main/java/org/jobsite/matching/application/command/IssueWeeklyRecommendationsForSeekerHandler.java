package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.matching.contracts.events.WeeklyRecommendationsIssued;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.PolicyVersion;
import org.jobsite.matching.domain.model.RankedJob;
import org.jobsite.matching.domain.model.Recommendation;
import org.jobsite.matching.domain.model.RecommendationChannel;
import org.jobsite.matching.domain.model.RecommendationId;
import org.jobsite.matching.domain.model.RecommendedJob;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.service.JobRanker;
import org.jobsite.matching.domain.service.JobRecommender;

/** The weekly digest of a seeker: the top 10 jobs not recommended, dismissed or applied before. */
public final class IssueWeeklyRecommendationsForSeekerHandler
    implements CommandHandler<IssueWeeklyRecommendationsForSeeker, List<RecommendationId>> {

  static final int DIGEST_SIZE = 10;
  static final int RECENT_WEEKS = 4;
  static final int MATCH_WINDOW = 1000;

  private final CommandDependencies d;
  private final PurgedSeekerGuard guard;
  private final JobRanker ranker = new JobRanker();
  private final JobRecommender recommender = new JobRecommender();

  public IssueWeeklyRecommendationsForSeekerHandler(
      CommandDependencies deps, PurgedSeekerGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
  }

  @Override
  public Class<IssueWeeklyRecommendationsForSeeker> commandType() {
    return IssueWeeklyRecommendationsForSeeker.class;
  }

  @Override
  public Result<List<RecommendationId>> handle(IssueWeeklyRecommendationsForSeeker c) {
    if (guard.blocks(c.id(), "IssueWeeklyRecommendationsForSeeker")) {
      return Result.success(List.of());
    }
    Optional<SeekerMatchingView> found = d.seekerViews().findById(c.id());
    if (found.isEmpty() || !found.get().active() || found.get().profile() == null) {
      return Result.success(List.of());
    }
    if (!d.recommendations().findRecentlyRecommended(c.id(), c.weekOf()).isEmpty()) {
      return Result.success(List.of());
    }
    SeekerMatchingView view = found.get();
    PolicyVersion policy = d.policies().load().activeVersion();
    List<Match> matches = d.matches().findAboveThresholdBySeeker(c.id(), MATCH_WINDOW);
    Map<JobPostingId, JobMatchingView> jobs = new HashMap<>();
    for (JobMatchingView job :
        d.jobViews().findByIds(matches.stream().map(m -> m.id().jobPostingId()).toList())) {
      jobs.put(job.jobPostingId(), job);
    }
    Set<JobPostingId> excluded = new HashSet<>(d.recommendations().findDismissed(c.id()));
    excluded.addAll(
        d.recommendations().findRecentlyRecommended(c.id(), c.weekOf().minusWeeks(RECENT_WEEKS)));
    for (Match m : matches) {
      JobPostingId job = m.id().jobPostingId();
      if (!excluded.contains(job)
          && d.outcomes().find(c.id(), job).map(o -> o.appliedAt() != null).orElse(false)) {
        excluded.add(job);
      }
    }
    List<RankedJob> ranked = ranker.rankJobs(matches, jobs, view.preference(), excluded);
    List<RecommendedJob> chosen =
        recommender.recommend(ranked, Map.of(), false, DIGEST_SIZE, policy);
    if (chosen.isEmpty()) {
      return Result.success(List.of());
    }
    Instant now = d.clock().instant();
    List<Recommendation> issued = new ArrayList<>();
    for (RecommendedJob job : chosen) {
      issued.add(
          Recommendation.issue(
              new RecommendationId(d.ids().newUuid()),
              c.id(),
              job.id(),
              job.reason(),
              RecommendationChannel.WEEKLY_DIGEST,
              job.matchPercentage(),
              c.weekOf(),
              now));
    }
    d.recommendations().saveAll(issued);
    List<RecommendationId> ids = issued.stream().map(Recommendation::id).toList();
    d.events()
        .publish(
            new WeeklyRecommendationsIssued(
                c.id(), ids.stream().map(RecommendationId::value).toList()));
    return Result.success(ids);
  }
}
