package org.jobsite.matching.domain.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.matching.domain.model.ComputationStamp;
import org.jobsite.matching.domain.model.CriterionResult;
import org.jobsite.matching.domain.model.CriterionStatus;
import org.jobsite.matching.domain.model.FitInsight;
import org.jobsite.matching.domain.model.InsightItem;
import org.jobsite.matching.domain.model.JobRequirementProfile;
import org.jobsite.matching.domain.model.MatchScore;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.OverallFit;
import org.jobsite.matching.domain.model.PolicyVersion;
import org.jobsite.matching.domain.model.ScoringInput;
import org.jobsite.matching.domain.model.ScoringResult;
import org.jobsite.matching.domain.model.SeekerMatchingProfile;
import org.jobsite.matching.domain.model.SkillImportance;
import org.jobsite.matching.domain.model.WeightedSkill;
import org.jobsite.matching.domain.policy.NoInferencePolicy;

/**
 * Phase 1 rule-based scoring (package 7.1). Six criteria, integer scores rounded half up; unknown
 * and not-applicable criteria are excluded from the weighted mean (INV-BC11-10). The job's {@code
 * genderRequirement} is never read (INV-BC11-19).
 */
public final class RuleBasedMatchScoringService implements MatchScoringService {

  static final int REQUIRED_WEIGHT = 2;
  static final int PREFERRED_WEIGHT = 1;
  static final int STRONG_FLOOR = 80;
  static final int LOCATION_SAME_GOVERNORATE = 75;

  public RuleBasedMatchScoringService() {}

  /** One criterion's outcome with its insight items. */
  private record Evaluation(
      CriterionResult result, List<InsightItem> strengths, List<InsightItem> gaps) {

    static Evaluation of(MatchingCriterion c, CriterionStatus status) {
      return new Evaluation(CriterionResult.of(c, status), List.of(), List.of());
    }

    static Evaluation scored(
        MatchingCriterion c, int score, List<InsightItem> strengths, List<InsightItem> gaps) {
      return new Evaluation(CriterionResult.scored(c, score), strengths, gaps);
    }
  }

  @Override
  public ScoringResult calculate(
      ScoringInput seeker, JobRequirementProfile job, int jobProfileVersion, PolicyVersion policy) {
    SeekerMatchingProfile p = seeker.profile();
    List<Evaluation> evaluations =
        List.of(
            skills(p, job),
            education(p, job),
            training(p, job),
            location(p, job),
            experience(p, job),
            salary(p, job));

    Map<MatchingCriterion, CriterionResult> breakdown = new EnumMap<>(MatchingCriterion.class);
    List<InsightItem> strengths = new ArrayList<>();
    List<InsightItem> gaps = new ArrayList<>();
    BigDecimal weightedSum = BigDecimal.ZERO;
    BigDecimal weightSum = BigDecimal.ZERO;
    for (Evaluation e : evaluations) {
      CriterionResult r = e.result();
      breakdown.put(r.criterion(), r);
      strengths.addAll(e.strengths());
      gaps.addAll(e.gaps());
      if (r.status() == CriterionStatus.SCORED) {
        BigDecimal w = policy.weights().weightOf(r.criterion());
        weightedSum = weightedSum.add(w.multiply(BigDecimal.valueOf(r.score())));
        weightSum = weightSum.add(w);
      }
    }
    int overall =
        weightSum.signum() == 0
            ? 0
            : weightedSum.divide(weightSum, 0, RoundingMode.HALF_UP).intValueExact();
    MatchScore score = new MatchScore(overall, breakdown);
    FitInsight insight = new FitInsight(strengths, gaps, fit(overall, policy.threshold().value()));
    ComputationStamp stamp =
        new ComputationStamp(
            policy.number(),
            seeker.profileVersion(),
            seeker.preferenceRevision(),
            jobProfileVersion);
    return new ScoringResult(score, insight, stamp);
  }

  static OverallFit fit(int overall, int threshold) {
    if (overall >= Math.max(STRONG_FLOOR, threshold)) {
      return OverallFit.STRONG;
    }
    return overall >= threshold ? OverallFit.GOOD : OverallFit.PARTIAL;
  }

  /** {@code round_half_up(100 * part / whole)} for {@code whole > 0}, in integers. */
  static int percent(long part, long whole) {
    return (int) ((200 * part + whole) / (2 * whole));
  }

  private static InsightItem skillItem(SkillCode code) {
    return new InsightItem(MatchingCriterion.SKILLS, code, null);
  }

  private static Evaluation skills(SeekerMatchingProfile p, JobRequirementProfile job) {
    MatchingCriterion c = MatchingCriterion.SKILLS;
    CriterionStatus status =
        NoInferencePolicy.statusFor(!job.requiredSkills().isEmpty(), !p.skills().isEmpty());
    if (status != CriterionStatus.SCORED) {
      return Evaluation.of(c, status);
    }
    Set<SkillCode> mine = p.skills().stream().map(WeightedSkill::code).collect(Collectors.toSet());
    List<WeightedSkill> wanted =
        job.requiredSkills().stream().sorted(Comparator.comparing(s -> s.code().value())).toList();
    long total = 0;
    long matched = 0;
    List<InsightItem> strengths = new ArrayList<>();
    List<InsightItem> gaps = new ArrayList<>();
    for (WeightedSkill s : wanted) {
      boolean required = s.importance() == SkillImportance.REQUIRED;
      int w = required ? REQUIRED_WEIGHT : PREFERRED_WEIGHT;
      total += w;
      if (mine.contains(s.code())) {
        matched += w;
        strengths.add(skillItem(s.code()));
      } else if (required) {
        gaps.add(skillItem(s.code()));
      }
    }
    return Evaluation.scored(c, percent(matched, total), strengths, gaps);
  }

  private static Evaluation education(SeekerMatchingProfile p, JobRequirementProfile job) {
    MatchingCriterion c = MatchingCriterion.EDUCATION;
    CriterionStatus status =
        NoInferencePolicy.statusFor(job.educationLevel() != null, p.educationLevel() != null);
    if (status != CriterionStatus.SCORED) {
      return Evaluation.of(c, status);
    }
    EducationLevel wanted = job.educationLevel();
    int gap = wanted.rank() - p.educationLevel().rank();
    int score = gap <= 0 ? 100 : Math.max(0, 100 - 50 * gap);
    InsightItem item = InsightItem.of(c);
    return score == 100
        ? Evaluation.scored(c, score, List.of(item), List.of())
        : Evaluation.scored(c, score, List.of(), List.of(item));
  }

  private static Evaluation training(SeekerMatchingProfile p, JobRequirementProfile job) {
    MatchingCriterion c = MatchingCriterion.TRAINING;
    CriterionStatus status =
        NoInferencePolicy.statusFor(
            !job.trainingPrograms().isEmpty(), !p.trainingPrograms().isEmpty());
    if (status != CriterionStatus.SCORED) {
      return Evaluation.of(c, status);
    }
    Set<TrainingProgramCode> wanted =
        new TreeSet<>(Comparator.comparing(TrainingProgramCode::value));
    wanted.addAll(job.trainingPrograms());
    List<InsightItem> strengths = new ArrayList<>();
    List<InsightItem> gaps = new ArrayList<>();
    for (TrainingProgramCode t : wanted) {
      InsightItem item = new InsightItem(c, null, t);
      if (p.trainingPrograms().contains(t)) {
        strengths.add(item);
      } else {
        gaps.add(item);
      }
    }
    return Evaluation.scored(c, percent(strengths.size(), wanted.size()), strengths, gaps);
  }

  private static Evaluation location(SeekerMatchingProfile p, JobRequirementProfile job) {
    MatchingCriterion c = MatchingCriterion.LOCATION;
    boolean jobRequires = job.workArrangement() != WorkArrangement.ONLINE && job.location() != null;
    CriterionStatus status = NoInferencePolicy.statusFor(jobRequires, !p.locations().isEmpty());
    if (status != CriterionStatus.SCORED) {
      return Evaluation.of(c, status);
    }
    int best = 0;
    for (Location mine : p.locations()) {
      best = Math.max(best, locationScore(mine, job.location()));
    }
    InsightItem item = InsightItem.of(c);
    if (best >= LOCATION_SAME_GOVERNORATE) {
      return Evaluation.scored(c, best, List.of(item), List.of());
    }
    if (best == 0) {
      return Evaluation.scored(c, best, List.of(), List.of(item));
    }
    return Evaluation.scored(c, best, List.of(), List.of());
  }

  private static int locationScore(Location mine, Location wanted) {
    if (!mine.governorateCode().equals(wanted.governorateCode())) {
      return 0;
    }
    boolean sameLocality =
        mine.localityCode() == null
            || wanted.localityCode() == null
            || mine.localityCode().equals(wanted.localityCode());
    return sameLocality ? 100 : LOCATION_SAME_GOVERNORATE;
  }

  private static Evaluation experience(SeekerMatchingProfile p, JobRequirementProfile job) {
    MatchingCriterion c = MatchingCriterion.EXPERIENCE;
    Integer min = job.experienceRange() == null ? null : job.experienceRange().minYears();
    CriterionStatus status = NoInferencePolicy.statusFor(min != null, p.experience() != null);
    if (status != CriterionStatus.SCORED) {
      return Evaluation.of(c, status);
    }
    OccupationCode occupation = job.occupation();
    Integer inOccupation =
        occupation == null ? null : p.experience().yearsByOccupation().get(occupation);
    int years = inOccupation != null ? inOccupation : p.experience().totalYears();
    int score = years >= min ? 100 : percent(years, min);
    InsightItem item = InsightItem.of(c);
    return score == 100
        ? Evaluation.scored(c, score, List.of(item), List.of())
        : Evaluation.scored(c, score, List.of(), List.of(item));
  }

  private static boolean hasBound(SalaryRange r) {
    return r != null && (r.min() != null || r.max() != null);
  }

  private static Evaluation salary(SeekerMatchingProfile p, JobRequirementProfile job) {
    MatchingCriterion c = MatchingCriterion.SALARY;
    SalaryRange wanted = job.salaryRange();
    SalaryRange mine = p.salaryExpectation();
    boolean jobRequires = hasBound(wanted);
    boolean seekerHasData =
        hasBound(mine) && (!jobRequires || mine.currency().equals(wanted.currency()));
    CriterionStatus status = NoInferencePolicy.statusFor(jobRequires, seekerHasData);
    if (status != CriterionStatus.SCORED) {
      return Evaluation.of(c, status);
    }
    BigDecimal sMin = mine.min() != null ? mine.min() : mine.max();
    BigDecimal jMax = wanted.max() != null ? wanted.max() : wanted.min();
    int score;
    if (sMin.compareTo(jMax) <= 0) {
      score = 100;
    } else if (jMax.signum() == 0) {
      score = 0;
    } else {
      // round_half_up(100 - 100 * (sMin - jMax) / jMax) in a single rounding step
      BigDecimal numerator =
          BigDecimal.valueOf(100).multiply(jMax.multiply(BigDecimal.valueOf(2)).subtract(sMin));
      score = Math.max(0, numerator.divide(jMax, 0, RoundingMode.HALF_UP).intValue());
    }
    InsightItem item = InsightItem.of(c);
    return score == 100
        ? Evaluation.scored(c, score, List.of(item), List.of())
        : Evaluation.scored(c, score, List.of(), List.of(item));
  }
}
