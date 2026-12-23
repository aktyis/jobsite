package org.jobsite.matching.domain.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.matching.domain.model.CandidateHit;
import org.jobsite.matching.domain.model.CandidateSearchCriteria;
import org.jobsite.matching.domain.model.CandidateSearchResult;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchState;
import org.jobsite.matching.domain.model.SeekerMatchingProfile;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.WeightedSkill;
import org.jobsite.matching.domain.policy.CandidateVisibilityPolicy;

/**
 * Candidate database search (FR-93, US-47): visible seekers only, every given filter must hold,
 * unknown data never satisfies a filter. No gender input (INV-BC11-20).
 */
public final class CandidateSearch {

  public CandidateSearch() {}

  /**
   * Filters, orders and pages the pool.
   *
   * @param matchesForJob the matches of the {@code forJob}, by seeker; empty without a job
   */
  public CandidateSearchResult search(
      CandidateSearchCriteria c,
      List<SeekerMatchingView> pool,
      Map<JobSeekerId, Match> matchesForJob,
      int page,
      int size) {
    List<CandidateHit> all =
        pool.stream()
            .filter(CandidateVisibilityPolicy::isPossibleCandidate)
            .filter(v -> v.profile() != null)
            .filter(v -> satisfies(c, v))
            .map(v -> hit(c, v, matchesForJob.get(v.jobSeekerId())))
            .sorted(order(c))
            .toList();
    int from = (int) Math.min((long) page * size, all.size());
    int to = (int) Math.min((long) from + size, all.size());
    return new CandidateSearchResult(all.subList(from, to), all.size());
  }

  private static Comparator<CandidateHit> order(CandidateSearchCriteria c) {
    Comparator<CandidateHit> byId = Comparator.comparing(CandidateHit::id, Ids.ascending());
    if (c.forJob() != null) {
      return Comparator.comparingInt(
              (CandidateHit h) -> h.matchPercentage() == null ? -1 : h.matchPercentage())
          .reversed()
          .thenComparing(byId);
    }
    return Comparator.comparingInt(CandidateHit::matchedSkillCount).reversed().thenComparing(byId);
  }

  private static CandidateHit hit(CandidateSearchCriteria c, SeekerMatchingView v, Match match) {
    Set<String> mine = skillCodes(v.profile());
    int matched = (int) c.skills().stream().filter(s -> mine.contains(s.value())).count();
    Integer percentage =
        match != null && match.state() != MatchState.WITHDRAWN ? match.score().overall() : null;
    return new CandidateHit(v.jobSeekerId(), matched, percentage);
  }

  private static Set<String> skillCodes(SeekerMatchingProfile p) {
    return p.skills().stream()
        .map(WeightedSkill::code)
        .map(s -> s.value())
        .collect(Collectors.toSet());
  }

  private static boolean satisfies(CandidateSearchCriteria c, SeekerMatchingView v) {
    SeekerMatchingProfile p = v.profile();
    if (!c.skills().isEmpty()) {
      Set<String> mine = skillCodes(p);
      if (!c.skills().stream().allMatch(s -> mine.contains(s.value()))) {
        return false;
      }
    }
    if (!c.trainingPrograms().isEmpty()
        && !p.trainingPrograms().containsAll(c.trainingPrograms())) {
      return false;
    }
    if (c.minEducation() != null
        && (p.educationLevel() == null || !p.educationLevel().isAtLeast(c.minEducation()))) {
      return false;
    }
    if (c.minYearsExperience() != null
        && (p.experience() == null || p.experience().totalYears() < c.minYearsExperience())) {
      return false;
    }
    if (!c.governorateCodes().isEmpty()) {
      Set<Location> locations = v.seekerInput().profile().locations();
      return locations.stream().anyMatch(l -> c.governorateCodes().contains(l.governorateCode()));
    }
    return true;
  }
}
