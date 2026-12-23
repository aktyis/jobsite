package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.JobPreference;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchId;
import org.jobsite.matching.domain.model.PolicyVersion;
import org.jobsite.matching.domain.model.RankedJob;
import org.jobsite.matching.domain.model.ReasonType;
import org.jobsite.matching.domain.model.Recommendation;
import org.jobsite.matching.domain.model.RecommendationChannel;
import org.jobsite.matching.domain.model.RecommendationId;
import org.jobsite.matching.domain.model.RecommendationReason;
import org.jobsite.matching.domain.model.RecommendedJob;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.service.JobRanker;
import org.jobsite.matching.domain.service.JobRecommender;

/** Shared by the two seeker commands on recommendations. */
final class RecommendationCommands {

  private final CommandDependencies d;
  private final PurgedSeekerGuard guard;

  RecommendationCommands(CommandDependencies deps, PurgedSeekerGuard guard) {
    this.d = deps;
    this.guard = guard;
  }

  /** The acting seeker (G-XQ-12: user account id = job seeker id). */
  static Optional<JobSeekerId> seekerOf(Actor actor) {
    if (actor == null || actor.userAccountId() == null || !actor.hasRole(Role.JOB_SEEKER)) {
      return Optional.empty();
    }
    return Optional.of(JobSeekerId.forUserAccount(actor.userAccountId()));
  }

  boolean purged(JobSeekerId seeker, String operation) {
    return guard.blocks(seeker, operation);
  }

  /** The open IN_APP recommendation of the pair, or a new one (ISSUED) built from the match. */
  Recommendation openOrIssue(JobSeekerId seeker, JobMatchingView job, Instant now) {
    Optional<Recommendation> open = d.recommendations().findOpenInApp(seeker, job.jobPostingId());
    if (open.isPresent()) {
      return open.get();
    }
    Optional<Match> match = d.matches().findById(new MatchId(seeker, job.jobPostingId()));
    PolicyVersion policy = d.policies().load().activeVersion();
    RecommendationReason reason = new RecommendationReason(ReasonType.CONTENT_BASED, List.of());
    int score = match.map(m -> m.score().overall()).orElse(0);
    if (match.isPresent()) {
      JobPreference preference =
          d.seekerViews().findById(seeker).map(SeekerMatchingView::preference).orElse(null);
      List<RankedJob> ranked =
          new JobRanker()
              .rankJobs(
                  List.of(match.get()), Map.of(job.jobPostingId(), job), preference, Set.of());
      List<RecommendedJob> picked =
          new JobRecommender().recommend(ranked, Map.of(), false, 1, policy);
      if (!picked.isEmpty()) {
        reason = picked.get(0).reason();
      }
    }
    return Recommendation.issue(
        new RecommendationId(d.ids().newUuid()),
        seeker,
        job.jobPostingId(),
        reason,
        RecommendationChannel.IN_APP,
        score,
        null,
        now);
  }
}
