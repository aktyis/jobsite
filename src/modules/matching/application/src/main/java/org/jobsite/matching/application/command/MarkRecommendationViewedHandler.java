package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.MatchingErrors;
import org.jobsite.matching.domain.model.Recommendation;

/** The seeker opened a job: the IN_APP recommendation becomes VIEWED (created when missing). */
public final class MarkRecommendationViewedHandler
    implements CommandHandler<MarkRecommendationViewed, Void> {

  private final CommandDependencies d;
  private final RecommendationCommands shared;

  public MarkRecommendationViewedHandler(CommandDependencies deps, PurgedSeekerGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.shared = new RecommendationCommands(deps, guard);
  }

  @Override
  public Class<MarkRecommendationViewed> commandType() {
    return MarkRecommendationViewed.class;
  }

  @Override
  public Result<Void> handle(MarkRecommendationViewed c) {
    Optional<JobSeekerId> seeker = RecommendationCommands.seekerOf(c.actor());
    if (seeker.isEmpty()) {
      return Result.failure(Error.forbidden("COMMON_FORBIDDEN", "Only a job seeker may do this."));
    }
    if (shared.purged(seeker.get(), "MarkRecommendationViewed")) {
      return Result.success();
    }
    Optional<JobMatchingView> job = d.jobViews().findById(c.job());
    if (job.isEmpty()) {
      return Result.failure(MatchingErrors.jobNotFound());
    }
    Instant now = d.clock().instant();
    Recommendation recommendation = shared.openOrIssue(seeker.get(), job.get(), now);
    Result<Boolean> viewed = recommendation.markViewed(now);
    if (!viewed.isSuccess()) {
      return Result.failure(viewed.error());
    }
    d.recommendations().save(recommendation);
    return Result.success();
  }
}
