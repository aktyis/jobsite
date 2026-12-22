package org.jobsite.matching.application.query;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.BehaviorProfile;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.PolicyVersion;
import org.jobsite.matching.domain.model.RankedJob;
import org.jobsite.matching.domain.model.RecommendedJob;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.policy.BehaviorConsentPolicy;
import org.jobsite.matching.domain.service.CollaborativeScorer;
import org.jobsite.matching.domain.service.JobRanker;
import org.jobsite.matching.domain.service.JobRecommender;

/** The ranked and combined jobs of one seeker, shared by the in-app list and the reader facade. */
final class SeekerRecommendations {

  static final int MATCH_WINDOW = 1000;

  /** One recommended job with the data of its ranking. */
  record Entry(RecommendedJob job, RankedJob ranked) {}

  private final QueryDependencies d;
  private final JobRanker ranker = new JobRanker();
  private final JobRecommender recommender = new JobRecommender();
  private final CollaborativeScorer collaborative = new CollaborativeScorer();

  SeekerRecommendations(QueryDependencies deps) {
    this.d = deps;
  }

  /** Empty for an unknown or inactive seeker (INV-BC11-28). */
  List<Entry> of(JobSeekerId seeker, int limit) {
    Optional<SeekerMatchingView> found = d.seekerViews().findById(seeker);
    if (found.isEmpty() || !found.get().active() || limit <= 0) {
      return List.of();
    }
    SeekerMatchingView view = found.get();
    PolicyVersion policy = d.policies().load().activeVersion();
    List<Match> matches = d.matches().findAboveThresholdBySeeker(seeker, MATCH_WINDOW);
    Map<JobPostingId, JobMatchingView> jobs = new HashMap<>();
    for (JobMatchingView job :
        d.jobViews().findByIds(matches.stream().map(m -> m.id().jobPostingId()).toList())) {
      jobs.put(job.jobPostingId(), job);
    }
    List<RankedJob> ranked =
        ranker.rankJobs(
            matches, jobs, view.preference(), d.recommendations().findDismissed(seeker));
    boolean consent = BehaviorConsentPolicy.mayUseBehavior(view);
    Map<JobPostingId, Integer> scores = consent ? collaborativeScores(seeker) : Map.of();
    Map<JobPostingId, RankedJob> byId = new HashMap<>();
    ranked.forEach(r -> byId.put(r.id(), r));
    return recommender.recommend(ranked, scores, consent, limit, policy).stream()
        .map(job -> new Entry(job, byId.get(job.id())))
        .toList();
  }

  private Map<JobPostingId, Integer> collaborativeScores(JobSeekerId seeker) {
    Optional<BehaviorProfile> self = d.behavior().findBySeeker(seeker);
    if (self.isEmpty() || self.get().signals().isEmpty()) {
      return Map.of();
    }
    List<BehaviorProfile> neighbours =
        d.behavior().findNeighbours(seeker, self.get().signals().keySet());
    return collaborative.score(self.get(), neighbours);
  }
}
