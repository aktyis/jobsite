package org.jobsite.jobseekerprofile.application.query;

import java.util.LinkedHashMap;
import java.util.Map;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.model.OnboardingLevel;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/** Handles {@link GetProfileCompletenessQuery}. */
public final class GetProfileCompletenessHandler
    implements QueryHandler<GetProfileCompletenessQuery, ProfileCompletenessDto> {

  private final JobSeekerRepository seekers;

  public GetProfileCompletenessHandler(JobSeekerRepository seekers) {
    this.seekers = seekers;
  }

  @Override
  public Class<GetProfileCompletenessQuery> queryType() {
    return GetProfileCompletenessQuery.class;
  }

  @Override
  public Result<ProfileCompletenessDto> handle(GetProfileCompletenessQuery q) {
    return seekers
        .findById(q.jobSeekerId())
        .map(s -> Result.success(completeness(s)))
        .orElseGet(() -> Result.failure(JobSeekerProfileErrors.notFound()));
  }

  /**
   * Weights (US-12 AC1): EDUCATION 20, EXPERIENCE 15, SKILLS 20, TRAINING 10, ADDRESSES 15,
   * PREFERENCES 10, LEVEL_3 10.
   */
  static ProfileCompletenessDto completeness(JobSeeker s) {
    Map<String, Boolean> parts = new LinkedHashMap<>();
    Map<String, Integer> weights = new LinkedHashMap<>();
    add(parts, weights, "EDUCATION", 20, !s.educationEntries().isEmpty());
    add(parts, weights, "EXPERIENCE", 15, !s.experienceEntries().isEmpty());
    add(parts, weights, "SKILLS", 20, !s.skillEntries().isEmpty());
    add(parts, weights, "TRAINING", 10, !s.trainingEntries().isEmpty());
    add(parts, weights, "ADDRESSES", 15, s.currentAddress() != null);
    add(parts, weights, "PREFERENCES", 10, !s.preferences().isEmpty());
    add(parts, weights, "LEVEL_3", 10, s.onboardingLevel() == OnboardingLevel.LEVEL_3);
    int percent = 0;
    String next = null;
    for (Map.Entry<String, Boolean> e : parts.entrySet()) {
      if (e.getValue()) {
        percent += weights.get(e.getKey());
      } else if (next == null) {
        next = e.getKey();
      }
    }
    return new ProfileCompletenessDto(percent, next, s.nudgesDismissedAt() != null);
  }

  private static void add(
      Map<String, Boolean> parts, Map<String, Integer> weights, String key, int w, boolean done) {
    parts.put(key, done);
    weights.put(key, w);
  }
}
