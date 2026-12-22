package org.jobsite.matching.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.matching.domain.model.ComputationStamp;
import org.jobsite.matching.domain.model.CriterionResult;
import org.jobsite.matching.domain.model.CriterionStatus;
import org.jobsite.matching.domain.model.FitInsight;
import org.jobsite.matching.domain.model.MatchScore;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.MatchingWeights;
import org.jobsite.matching.domain.model.OverallFit;
import org.jobsite.matching.domain.model.PolicyVersionNumber;
import org.jobsite.matching.domain.model.ScoringResult;
import org.jobsite.matching.domain.model.SeekerMatchingView;

/** Shared fixtures of the domain unit tests. */
public final class Fx {

  public static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

  private Fx() {}

  public static JobSeekerId seeker(int n) {
    return new JobSeekerId(new UUID(0, n));
  }

  public static JobPostingId job(int n) {
    return new JobPostingId(new UUID(1, n));
  }

  public static EmployerId employer(int n) {
    return new EmployerId(new UUID(2, n));
  }

  public static UserAccountId user(int n) {
    return new UserAccountId(new UUID(3, n));
  }

  public static Map<MatchingCriterion, BigDecimal> weightMap(
      String skills, String edu, String training, String loc, String exp, String sal) {
    Map<MatchingCriterion, BigDecimal> m = new EnumMap<>(MatchingCriterion.class);
    m.put(MatchingCriterion.SKILLS, new BigDecimal(skills));
    m.put(MatchingCriterion.EDUCATION, new BigDecimal(edu));
    m.put(MatchingCriterion.TRAINING, new BigDecimal(training));
    m.put(MatchingCriterion.LOCATION, new BigDecimal(loc));
    m.put(MatchingCriterion.EXPERIENCE, new BigDecimal(exp));
    m.put(MatchingCriterion.SALARY, new BigDecimal(sal));
    return m;
  }

  public static MatchingWeights seedWeights() {
    return MatchingWeights.of(weightMap("0.40", "0.15", "0.05", "0.10", "0.20", "0.10")).value();
  }

  public static MatchingWeights otherWeights() {
    return MatchingWeights.of(weightMap("0.30", "0.20", "0.10", "0.10", "0.20", "0.10")).value();
  }

  public static MatchScore score(int overall) {
    Map<MatchingCriterion, CriterionResult> m = new EnumMap<>(MatchingCriterion.class);
    for (MatchingCriterion c : MatchingCriterion.values()) {
      m.put(c, CriterionResult.of(c, CriterionStatus.UNKNOWN));
    }
    return new MatchScore(overall, m);
  }

  public static ComputationStamp stamp(int policy, int seekerVersion, int pref, int jobVersion) {
    return new ComputationStamp(new PolicyVersionNumber(policy), seekerVersion, pref, jobVersion);
  }

  public static ScoringResult result(int overall, ComputationStamp stamp) {
    return new ScoringResult(
        score(overall),
        new FitInsight(java.util.List.of(), java.util.List.of(), OverallFit.of(overall, 60)),
        stamp);
  }

  public static SeekerMatchingView visibleActive(JobSeekerId id) {
    return SeekerMatchingView.initial(id, true, T0);
  }

  // ------------------------------------------------------------------ profile builders

  public static org.jobsite.matching.domain.model.WeightedSkill skill(
      String code, org.jobsite.matching.domain.model.SkillImportance importance) {
    return new org.jobsite.matching.domain.model.WeightedSkill(
        new org.jobsite.buildingblocks.sharedkernel.SkillCode(code),
        importance,
        org.jobsite.matching.domain.model.SkillType.HARD);
  }

  public static org.jobsite.buildingblocks.sharedkernel.Location loc(String g, String l) {
    return new org.jobsite.buildingblocks.sharedkernel.Location(g, l);
  }

  public static org.jobsite.buildingblocks.sharedkernel.SalaryRange salary(
      String min, String max, String currency) {
    return new org.jobsite.buildingblocks.sharedkernel.SalaryRange(
        min == null ? null : new BigDecimal(min),
        max == null ? null : new BigDecimal(max),
        java.util.Currency.getInstance(currency));
  }

  public static org.jobsite.buildingblocks.sharedkernel.EducationLevel edu(int rank) {
    return new org.jobsite.buildingblocks.sharedkernel.EducationLevel("E" + rank, rank);
  }

  public static org.jobsite.matching.domain.model.SeekerMatchingProfile emptySeeker() {
    return new org.jobsite.matching.domain.model.SeekerMatchingProfile(
        null, null, null, null, null, null, null);
  }

  public static org.jobsite.matching.domain.model.JobRequirementProfile emptyJob() {
    return new org.jobsite.matching.domain.model.JobRequirementProfile(
        null, null, null, null, null, null, null, null, null);
  }

  public static org.jobsite.matching.domain.model.PolicyVersion policy(
      org.jobsite.matching.domain.model.MatchingWeights weights, int threshold) {
    return new org.jobsite.matching.domain.model.PolicyVersion(
        new PolicyVersionNumber(1),
        weights,
        new org.jobsite.matching.domain.model.MatchThreshold(threshold),
        new org.jobsite.matching.domain.model.ShortlistSize(100),
        org.jobsite.matching.domain.model.PolicyStatus.ACTIVE,
        null,
        T0,
        "test",
        null);
  }

  public static org.jobsite.matching.domain.model.Match match(
      int seeker, int job, int overall, org.jobsite.matching.domain.model.MatchThreshold t) {
    return org.jobsite.matching.domain.model.Match.compute(
        new org.jobsite.matching.domain.model.MatchId(seeker(seeker), job(job)),
        employer(1),
        result(overall, stamp(1, 1, 0, 1)),
        t,
        T0);
  }

  public static org.jobsite.matching.domain.model.JobMatchingView recommendableJob(int job) {
    return org.jobsite.matching.domain.model.JobMatchingView.unpublished(job(job), T0)
        .published(employer(1), T0)
        .withProfile(emptyJob(), 1, employer(1), T0);
  }
}
