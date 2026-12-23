package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.MatchingErrors;
import org.jobsite.matching.domain.model.Recommendation;

/** The seeker dismissed a job: every open recommendation of the pair becomes DISMISSED. */
public final class DismissRecommendationHandler
    implements CommandHandler<DismissRecommendation, Void> {

  private final CommandDependencies d;
  private final RecommendationCommands shared;

  public DismissRecommendationHandler(CommandDependencies deps, PurgedSeekerGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.shared = new RecommendationCommands(deps, guard);
  }

  @Override
  public Class<DismissRecommendation> commandType() {
    return DismissRecommendation.class;
  }

  @Override
  public Result<Void> handle(DismissRecommendation c) {
    Optional<JobSeekerId> seeker = RecommendationCommands.seekerOf(c.actor());
    if (seeker.isEmpty()) {
      return Result.failure(Error.forbidden("COMMON_FORBIDDEN", "Only a job seeker may do this."));
    }
    if (shared.purged(seeker.get(), "DismissRecommendation")) {
      return Result.success();
    }
    Optional<JobMatchingView> job = d.jobViews().findById(c.job());
    if (job.isEmpty()) {
      return Result.failure(MatchingErrors.jobNotFound());
    }
    Instant now = d.clock().instant();
    List<Recommendation> open = d.recommendations().findOpenByPair(seeker.get(), c.job());
    if (open.isEmpty()) {
      open = List.of(shared.openOrIssue(seeker.get(), job.get(), now));
    }
    for (Recommendation recommendation : open) {
      Result<Boolean> dismissed = recommendation.dismiss(now);
      if (!dismissed.isSuccess()) {
        return Result.failure(dismissed.error());
      }
      d.recommendations().save(recommendation);
    }
    return Result.success();
  }
}
