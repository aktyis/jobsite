package org.jobsite.matching.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.matching.domain.Fx.edu;
import static org.jobsite.matching.domain.Fx.loc;
import static org.jobsite.matching.domain.Fx.salary;
import static org.jobsite.matching.domain.Fx.skill;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.matching.domain.Fx;
import org.jobsite.matching.domain.model.CriterionResult;
import org.jobsite.matching.domain.model.CriterionStatus;
import org.jobsite.matching.domain.model.ExperienceSummary;
import org.jobsite.matching.domain.model.GenderRequirement;
import org.jobsite.matching.domain.model.InsightItem;
import org.jobsite.matching.domain.model.JobRequirementProfile;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.MatchingWeights;
import org.jobsite.matching.domain.model.OverallFit;
import org.jobsite.matching.domain.model.PolicyVersion;
import org.jobsite.matching.domain.model.ScoringInput;
import org.jobsite.matching.domain.model.ScoringResult;
import org.jobsite.matching.domain.model.SeekerMatchingProfile;
import org.jobsite.matching.domain.model.SkillImportance;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ScoringTest {

  private static final MatchScoringService SERVICE = new RuleBasedMatchScoringService();
  private static final PolicyVersion SEED = Fx.policy(Fx.seedWeights(), 60);

  private static SeekerMatchingProfile seeker(
      Set<org.jobsite.matching.domain.model.WeightedSkill> skills,
      org.jobsite.buildingblocks.sharedkernel.EducationLevel education,
      Set<TrainingProgramCode> training,
      ExperienceSummary experience,
      Set<org.jobsite.buildingblocks.sharedkernel.Location> locations,
      org.jobsite.buildingblocks.sharedkernel.SalaryRange salary) {
    return new SeekerMatchingProfile(
        skills, education, training, experience, locations, salary, null);
  }

  private static ScoringResult score(SeekerMatchingProfile s, JobRequirementProfile j) {
    return SERVICE.calculate(new ScoringInput(s, 1, 0), j, 1, SEED);
  }

  private static CriterionResult of(ScoringResult r, MatchingCriterion c) {
    return r.score().breakdown().get(c);
  }

  private static JobRequirementProfile job(
      Set<org.jobsite.matching.domain.model.WeightedSkill> skills,
      org.jobsite.buildingblocks.sharedkernel.EducationLevel education,
      Set<TrainingProgramCode> training,
      ExperienceRange experience,
      org.jobsite.buildingblocks.sharedkernel.Location location,
      WorkArrangement arrangement,
      org.jobsite.buildingblocks.sharedkernel.SalaryRange salary,
      OccupationCode occupation,
      GenderRequirement gender) {
    return new JobRequirementProfile(
        occupation, skills, education, training, experience, location, arrangement, salary, gender);
  }

  private static JobRequirementProfile skillsJob() {
    return job(
        Set.of(
            skill("S1", SkillImportance.REQUIRED),
            skill("S2", SkillImportance.REQUIRED),
            skill("S3", SkillImportance.PREFERRED)),
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null);
  }

  @Test
  @DisplayName(
      "T-BC11-U07 skills: required count twice, preferred once; strengths and required gaps")
  void skills() {
    SeekerMatchingProfile s =
        seeker(
            Set.of(skill("S1", SkillImportance.PRIMARY), skill("S3", SkillImportance.PRIMARY)),
            null,
            null,
            null,
            null,
            null);
    ScoringResult r = score(s, skillsJob());
    assertThat(of(r, MatchingCriterion.SKILLS).score()).isEqualTo(60);
    assertThat(r.insight().strengths())
        .containsExactly(
            new InsightItem(MatchingCriterion.SKILLS, new SkillCode("S1"), null),
            new InsightItem(MatchingCriterion.SKILLS, new SkillCode("S3"), null));
    assertThat(r.insight().gaps())
        .containsExactly(new InsightItem(MatchingCriterion.SKILLS, new SkillCode("S2"), null));
  }

  @Test
  void aMissingPreferredSkillIsNoGap() {
    SeekerMatchingProfile s =
        seeker(
            Set.of(skill("S1", SkillImportance.PRIMARY), skill("S2", SkillImportance.PRIMARY)),
            null,
            null,
            null,
            null,
            null);
    ScoringResult r = score(s, skillsJob());
    assertThat(of(r, MatchingCriterion.SKILLS).score()).isEqualTo(80);
    assertThat(r.insight().gaps()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC11-U08 skills are not applicable without job skills and unknown without seeker skills")
  void skillsStatus() {
    SeekerMatchingProfile s =
        seeker(Set.of(skill("S1", SkillImportance.PRIMARY)), null, null, null, null, null);
    assertThat(of(score(s, Fx.emptyJob()), MatchingCriterion.SKILLS).status())
        .isEqualTo(CriterionStatus.NOT_APPLICABLE);
    assertThat(of(score(Fx.emptySeeker(), skillsJob()), MatchingCriterion.SKILLS).status())
        .isEqualTo(CriterionStatus.UNKNOWN);
  }

  @Test
  @DisplayName("T-BC11-U09 education: at or above 100, one level below 50, two below 0, unknown")
  void education() {
    JobRequirementProfile j = job(null, edu(3), null, null, null, null, null, null, null);
    int[] ranks = {3, 4, 2, 1};
    int[] expected = {100, 100, 50, 0};
    for (int i = 0; i < ranks.length; i++) {
      SeekerMatchingProfile s = seeker(null, edu(ranks[i]), null, null, null, null);
      CriterionResult r = of(score(s, j), MatchingCriterion.EDUCATION);
      assertThat(r.score()).as("rank %d", ranks[i]).isEqualTo(expected[i]);
    }
    assertThat(of(score(Fx.emptySeeker(), j), MatchingCriterion.EDUCATION).status())
        .isEqualTo(CriterionStatus.UNKNOWN);
    ScoringResult low = score(seeker(null, edu(2), null, null, null, null), j);
    assertThat(low.insight().gaps()).contains(InsightItem.of(MatchingCriterion.EDUCATION));
    ScoringResult ok = score(seeker(null, edu(3), null, null, null, null), j);
    assertThat(ok.insight().strengths()).contains(InsightItem.of(MatchingCriterion.EDUCATION));
  }

  @Test
  @DisplayName(
      "T-BC11-U10 location: same place 100, same governorate 75, other 0, online not applicable")
  void location() {
    JobRequirementProfile j = job(null, null, null, null, loc("G1", "L1"), null, null, null, null);
    Object[][] cases = {
      {loc("G1", "L1"), 100}, {loc("G1", "L2"), 75}, {loc("G1", null), 100}, {loc("G2", null), 0}
    };
    for (Object[] c : cases) {
      SeekerMatchingProfile s =
          seeker(
              null,
              null,
              null,
              null,
              Set.of((org.jobsite.buildingblocks.sharedkernel.Location) c[0]),
              null);
      assertThat(of(score(s, j), MatchingCriterion.LOCATION).score()).isEqualTo(c[1]);
    }
    assertThat(of(score(Fx.emptySeeker(), j), MatchingCriterion.LOCATION).status())
        .isEqualTo(CriterionStatus.UNKNOWN);
    JobRequirementProfile online =
        job(null, null, null, null, loc("G1", "L1"), WorkArrangement.ONLINE, null, null, null);
    assertThat(of(score(Fx.emptySeeker(), online), MatchingCriterion.LOCATION).status())
        .isEqualTo(CriterionStatus.NOT_APPLICABLE);
    assertThat(of(score(Fx.emptySeeker(), Fx.emptyJob()), MatchingCriterion.LOCATION).status())
        .isEqualTo(CriterionStatus.NOT_APPLICABLE);
    SeekerMatchingProfile best =
        seeker(null, null, null, null, Set.of(loc("G2", null), loc("G1", "L1")), null);
    assertThat(of(score(best, j), MatchingCriterion.LOCATION).score())
        .as("best of several")
        .isEqualTo(100);
  }

  @Test
  void locationInsightItems() {
    JobRequirementProfile j = job(null, null, null, null, loc("G1", "L1"), null, null, null, null);
    ScoringResult same = score(seeker(null, null, null, null, Set.of(loc("G1", "L1")), null), j);
    assertThat(same.insight().strengths()).contains(InsightItem.of(MatchingCriterion.LOCATION));
    ScoringResult near = score(seeker(null, null, null, null, Set.of(loc("G1", "L2")), null), j);
    assertThat(near.insight().strengths())
        .as("75 is a strength")
        .contains(InsightItem.of(MatchingCriterion.LOCATION));
    ScoringResult far = score(seeker(null, null, null, null, Set.of(loc("G2", null)), null), j);
    assertThat(far.insight().gaps()).contains(InsightItem.of(MatchingCriterion.LOCATION));
  }

  @Test
  @DisplayName(
      "T-BC11-U11 experience: enough 100, proportional otherwise, unknown is not zero, occupation years win")
  void experience() {
    JobRequirementProfile j =
        job(
            null,
            null,
            null,
            new ExperienceRange(4, null),
            null,
            null,
            null,
            new OccupationCode("OCC"),
            null);
    assertThat(of(score(seekerWith(5, Map.of()), j), MatchingCriterion.EXPERIENCE).score())
        .isEqualTo(100);
    assertThat(of(score(seekerWith(2, Map.of()), j), MatchingCriterion.EXPERIENCE).score())
        .isEqualTo(50);
    assertThat(of(score(Fx.emptySeeker(), j), MatchingCriterion.EXPERIENCE).status())
        .isEqualTo(CriterionStatus.UNKNOWN);
    assertThat(
            of(
                    score(seekerWith(10, Map.of(new OccupationCode("OCC"), 1)), j),
                    MatchingCriterion.EXPERIENCE)
                .score())
        .isEqualTo(25);
    assertThat(of(score(seekerWith(4, Map.of()), j), MatchingCriterion.EXPERIENCE).score())
        .as("exactly the minimum")
        .isEqualTo(100);
    assertThat(of(score(seekerWith(3, Map.of()), j), MatchingCriterion.EXPERIENCE).score())
        .isEqualTo(75);
    assertThat(
            of(score(seekerWith(5, Map.of()), Fx.emptyJob()), MatchingCriterion.EXPERIENCE)
                .status())
        .isEqualTo(CriterionStatus.NOT_APPLICABLE);
    JobRequirementProfile noOccupation =
        job(null, null, null, new ExperienceRange(4, null), null, null, null, null, null);
    assertThat(
            of(
                    score(seekerWith(10, Map.of(new OccupationCode("OCC"), 1)), noOccupation),
                    MatchingCriterion.EXPERIENCE)
                .score())
        .isEqualTo(100);
  }

  private static SeekerMatchingProfile seekerWith(
      int years, Map<OccupationCode, Integer> byOccupation) {
    return seeker(null, null, null, new ExperienceSummary(years, byOccupation), null, null);
  }

  @Test
  @DisplayName(
      "T-BC11-U12 salary: expectation within or below the offer 100, above it proportional, other currency unknown")
  void salaryCriterion() {
    JobRequirementProfile j =
        job(null, null, null, null, null, null, salary("3000", "4000", "ILS"), null, null);
    String[][] cases = {{"3500", "5000"}, {"5000", "6000"}, {"2000", "2500"}};
    int[] expected = {100, 75, 100};
    for (int i = 0; i < cases.length; i++) {
      SeekerMatchingProfile s =
          seeker(null, null, null, null, null, salary(cases[i][0], cases[i][1], "ILS"));
      assertThat(of(score(s, j), MatchingCriterion.SALARY).score()).isEqualTo(expected[i]);
    }
    ScoringResult unknown = score(Fx.emptySeeker(), j);
    assertThat(of(unknown, MatchingCriterion.SALARY).status()).isEqualTo(CriterionStatus.UNKNOWN);
    assertThat(unknown.insight().strengths())
        .noneMatch(i -> i.criterion() == MatchingCriterion.SALARY);
    assertThat(unknown.insight().gaps()).noneMatch(i -> i.criterion() == MatchingCriterion.SALARY);
    SeekerMatchingProfile usd = seeker(null, null, null, null, null, salary("3500", "5000", "USD"));
    assertThat(of(score(usd, j), MatchingCriterion.SALARY).status())
        .isEqualTo(CriterionStatus.UNKNOWN);
    assertThat(of(score(usd, Fx.emptyJob()), MatchingCriterion.SALARY).status())
        .isEqualTo(CriterionStatus.NOT_APPLICABLE);
    SeekerMatchingProfile far = seeker(null, null, null, null, null, salary("9000", null, "ILS"));
    assertThat(of(score(far, j), MatchingCriterion.SALARY).score()).as("clamped at 0").isZero();
    JobRequirementProfile free =
        job(null, null, null, null, null, null, salary("0", "0", "ILS"), null, null);
    assertThat(of(score(far, free), MatchingCriterion.SALARY).score()).isZero();
    JobRequirementProfile minOnly =
        job(null, null, null, null, null, null, salary("3000", null, "ILS"), null, null);
    assertThat(
            of(
                    score(
                        seeker(null, null, null, null, null, salary(null, "3000", "ILS")), minOnly),
                    MatchingCriterion.SALARY)
                .score())
        .isEqualTo(100);
  }

  @Test
  @DisplayName(
      "T-BC11-U13 training: share of the job's programs, not applicable when the job names none")
  void training() {
    JobRequirementProfile j =
        job(
            null,
            null,
            Set.of(new TrainingProgramCode("T1"), new TrainingProgramCode("T2")),
            null,
            null,
            null,
            null,
            null,
            null);
    SeekerMatchingProfile s =
        seeker(null, null, Set.of(new TrainingProgramCode("T1")), null, null, null);
    ScoringResult r = score(s, j);
    assertThat(of(r, MatchingCriterion.TRAINING).score()).isEqualTo(50);
    assertThat(r.insight().strengths())
        .contains(new InsightItem(MatchingCriterion.TRAINING, null, new TrainingProgramCode("T1")));
    assertThat(r.insight().gaps())
        .contains(new InsightItem(MatchingCriterion.TRAINING, null, new TrainingProgramCode("T2")));
    assertThat(of(score(s, Fx.emptyJob()), MatchingCriterion.TRAINING).status())
        .isEqualTo(CriterionStatus.NOT_APPLICABLE);
    assertThat(of(score(Fx.emptySeeker(), j), MatchingCriterion.TRAINING).status())
        .isEqualTo(CriterionStatus.UNKNOWN);
  }

  @Test
  @DisplayName("T-BC11-U14 unknown and not applicable criteria are left out of the weighted mean")
  void weightedMean() {
    MatchingWeights w =
        MatchingWeights.of(Fx.weightMap("0.4", "0.2", "0", "0.1", "0.2", "0.1")).value();
    JobRequirementProfile j =
        job(
            Set.of(
                skill("S1", SkillImportance.REQUIRED),
                skill("S2", SkillImportance.REQUIRED),
                skill("S3", SkillImportance.PREFERRED)),
            edu(3),
            null,
            new ExperienceRange(4, null),
            loc("G1", "L1"),
            null,
            null,
            null,
            null);
    SeekerMatchingProfile s =
        seeker(
            Set.of(skill("S1", SkillImportance.PRIMARY), skill("S3", SkillImportance.PRIMARY)),
            edu(3),
            null,
            new ExperienceSummary(2, Map.of()),
            null,
            null);
    ScoringResult r = SERVICE.calculate(new ScoringInput(s, 1, 0), j, 1, Fx.policy(w, 60));
    assertThat(r.score().overall()).isEqualTo(68);
    assertThat(of(r, MatchingCriterion.LOCATION).status()).isEqualTo(CriterionStatus.UNKNOWN);
    assertThat(r.stamp()).isEqualTo(Fx.stamp(1, 1, 0, 1));
  }

  @Test
  @DisplayName("T-BC11-U15 nothing to score gives 0 and PARTIAL")
  void nothingToScore() {
    ScoringResult r = score(Fx.emptySeeker(), Fx.emptyJob());
    assertThat(r.score().overall()).isZero();
    assertThat(r.insight().overallFit()).isEqualTo(OverallFit.PARTIAL);
    assertThat(r.insight().strengths()).isEmpty();
    assertThat(r.insight().gaps()).isEmpty();
  }

  @Test
  @DisplayName("T-BC11-U17 the same input twice gives equal results")
  void deterministic() {
    SeekerMatchingProfile s =
        seeker(
            Set.of(skill("S1", SkillImportance.PRIMARY)),
            edu(3),
            null,
            new ExperienceSummary(2, Map.of()),
            Set.of(loc("G1", null)),
            salary("3000", "4000", "ILS"));
    JobRequirementProfile j = skillsJob();
    assertThat(score(s, j)).isEqualTo(score(s, j));
  }

  @Test
  @DisplayName("T-BC11-U18 a gender requirement of the job changes neither score nor insight")
  void genderIsIgnored() {
    SeekerMatchingProfile s =
        seeker(Set.of(skill("S1", SkillImportance.PRIMARY)), edu(3), null, null, null, null);
    JobRequirementProfile a = skillsJob();
    JobRequirementProfile b =
        new JobRequirementProfile(
            a.occupation(),
            a.requiredSkills(),
            a.educationLevel(),
            a.trainingPrograms(),
            a.experienceRange(),
            a.location(),
            a.workArrangement(),
            a.salaryRange(),
            GenderRequirement.FEMALE);
    assertThat(score(s, b)).isEqualTo(score(s, a));
  }

  @Test
  void theStampCarriesTheVersions() {
    ScoringResult r =
        SERVICE.calculate(new ScoringInput(Fx.emptySeeker(), 7, 3), Fx.emptyJob(), 9, SEED);
    assertThat(r.stamp()).isEqualTo(Fx.stamp(1, 7, 3, 9));
  }

  @Test
  void percentRoundsHalfUp() {
    assertThat(RuleBasedMatchScoringService.percent(1, 2)).isEqualTo(50);
    assertThat(RuleBasedMatchScoringService.percent(1, 3)).isEqualTo(33);
    assertThat(RuleBasedMatchScoringService.percent(2, 3)).isEqualTo(67);
    assertThat(RuleBasedMatchScoringService.percent(1, 8)).as("12.5 rounds up").isEqualTo(13);
    assertThat(RuleBasedMatchScoringService.percent(0, 5)).isZero();
    assertThat(RuleBasedMatchScoringService.percent(5, 5)).isEqualTo(100);
  }

  @Test
  void weightedMeanRoundsHalfUp() {
    MatchingWeights w = MatchingWeights.of(Fx.weightMap("0.5", "0.5", "0", "0", "0", "0")).value();
    JobRequirementProfile j =
        job(
            Set.of(skill("S1", SkillImportance.REQUIRED), skill("S2", SkillImportance.REQUIRED)),
            edu(3),
            null,
            null,
            null,
            null,
            null,
            null,
            null);
    SeekerMatchingProfile s =
        seeker(Set.of(skill("S1", SkillImportance.PRIMARY)), edu(2), null, null, null, null);
    ScoringResult r = SERVICE.calculate(new ScoringInput(s, 1, 0), j, 1, Fx.policy(w, 60));
    // skills 50, education 50 -> 50
    assertThat(r.score().overall()).isEqualTo(50);
    SeekerMatchingProfile s2 =
        seeker(
            Set.of(skill("S1", SkillImportance.PRIMARY), skill("S2", SkillImportance.PRIMARY)),
            edu(2),
            null,
            null,
            null,
            null);
    // skills 100, education 50 -> 75
    assertThat(
            SERVICE.calculate(new ScoringInput(s2, 1, 0), j, 1, Fx.policy(w, 60)).score().overall())
        .isEqualTo(75);
    MatchingWeights odd =
        MatchingWeights.of(Fx.weightMap("0.3333", "0.3333", "0.3334", "0", "0", "0")).value();
    JobRequirementProfile j3 =
        job(
            Set.of(skill("S1", SkillImportance.REQUIRED)),
            edu(3),
            Set.of(new TrainingProgramCode("T1"), new TrainingProgramCode("T2")),
            null,
            null,
            null,
            null,
            null,
            null);
    SeekerMatchingProfile s3 =
        seeker(
            Set.of(skill("S1", SkillImportance.PRIMARY)),
            edu(3),
            Set.of(new TrainingProgramCode("T1")),
            null,
            null,
            null);
    // 100, 100, 50 -> (33.33 + 33.33 + 16.67) = 83.33 -> 83
    assertThat(
            SERVICE
                .calculate(new ScoringInput(s3, 1, 0), j3, 1, Fx.policy(odd, 60))
                .score()
                .overall())
        .isEqualTo(83);
    assertThat(List.of(1)).hasSize(1);
  }
}
