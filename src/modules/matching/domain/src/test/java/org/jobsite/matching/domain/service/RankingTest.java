package org.jobsite.matching.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.matching.domain.Fx.job;
import static org.jobsite.matching.domain.Fx.loc;
import static org.jobsite.matching.domain.Fx.match;
import static org.jobsite.matching.domain.Fx.seeker;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.matching.domain.Fx;
import org.jobsite.matching.domain.model.BehaviorProfile;
import org.jobsite.matching.domain.model.CandidateHit;
import org.jobsite.matching.domain.model.CandidateSearchCriteria;
import org.jobsite.matching.domain.model.CandidateSearchResult;
import org.jobsite.matching.domain.model.GenderRequirement;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.JobPreference;
import org.jobsite.matching.domain.model.JobQualificationRequirement;
import org.jobsite.matching.domain.model.JobRequirementProfile;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchState;
import org.jobsite.matching.domain.model.MatchThreshold;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.PolicyVersion;
import org.jobsite.matching.domain.model.RankedCandidate;
import org.jobsite.matching.domain.model.RankedJob;
import org.jobsite.matching.domain.model.ReasonType;
import org.jobsite.matching.domain.model.RecommendedJob;
import org.jobsite.matching.domain.model.SeekerMatchingProfile;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.SkillImportance;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RankingTest {

  private static final MatchThreshold T60 = new MatchThreshold(60);
  private static final PolicyVersion POLICY = Fx.policy(Fx.seedWeights(), 60);

  private static JobRequirementProfile jobWithLocation(String governorate) {
    return new JobRequirementProfile(
        null, null, null, null, null, loc(governorate, null), WorkArrangement.PHYSICAL, null, null);
  }

  private static JobMatchingView view(int job, JobRequirementProfile p) {
    return Fx.recommendableJob(job).withProfile(p, 1, Fx.employer(1), Fx.T0);
  }

  @Test
  @DisplayName(
      "T-BC11-U30 the preference boost re-ranks but never changes the percentage; below threshold, not recommendable and dismissed jobs are out")
  void jobRanking() {
    Map<JobPostingId, JobMatchingView> jobs = new HashMap<>();
    jobs.put(job(1), view(1, jobWithLocation("G1")));
    jobs.put(job(2), view(2, jobWithLocation("G2")));
    jobs.put(job(3), view(3, jobWithLocation("G1")));
    jobs.put(job(4), view(4, jobWithLocation("G1")).notRecommendable(false, Fx.T0));
    jobs.put(job(5), view(5, jobWithLocation("G1")));
    JobPreference pref = new JobPreference(null, null, Set.of(loc("G2", null)), null, null);

    List<RankedJob> ranked =
        new JobRanker()
            .rankJobs(
                List.of(
                    match(1, 1, 70, T60),
                    match(1, 2, 66, T60),
                    match(1, 3, 59, T60),
                    match(1, 4, 80, T60),
                    match(1, 5, 75, T60)),
                jobs,
                pref,
                Set.of(job(5)));

    assertThat(ranked).extracting(RankedJob::id).containsExactly(job(2), job(1));
    assertThat(ranked).extracting(RankedJob::rankingKey).containsExactly(71, 70);
    assertThat(ranked).extracting(RankedJob::matchPercentage).containsExactly(66, 70);
  }

  @Test
  void jobRankingBreaksTiesByPercentageThenId() {
    Map<JobPostingId, JobMatchingView> jobs = new HashMap<>();
    for (int i = 1; i <= 3; i++) {
      jobs.put(job(i), view(i, jobWithLocation("G1")));
    }
    JobPreference pref = new JobPreference(null, null, Set.of(loc("G1", null)), null, null);
    // keys: job1 65+5=70, job2 70+0? no boost because G1 job has boost for all, so compare plain
    List<RankedJob> ranked =
        new JobRanker()
            .rankJobs(
                List.of(match(1, 3, 80, T60), match(1, 1, 80, T60), match(1, 2, 70, T60)),
                jobs,
                pref,
                Set.of());
    assertThat(ranked).extracting(RankedJob::id).containsExactly(job(1), job(3), job(2));
    Map<JobPostingId, JobMatchingView> two = new HashMap<>();
    two.put(job(1), view(1, jobWithLocation("G9")));
    two.put(job(2), view(2, jobWithLocation("G1")));
    List<RankedJob> tie =
        new JobRanker()
            .rankJobs(List.of(match(1, 1, 75, T60), match(1, 2, 70, T60)), two, pref, Set.of());
    assertThat(tie)
        .as("equal key 75: higher percentage first")
        .extracting(RankedJob::id)
        .containsExactly(job(1), job(2));
    assertThat(new JobRanker().rankJobs(List.of(match(1, 7, 90, T60)), two, pref, Set.of()))
        .as("a job without a view is out")
        .isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC11-U31 a job above the seeker's education is still recommended with the education gap")
  void educationGapStaysRecommendable() {
    SeekerMatchingProfile s = Fx.emptySeeker();
    JobRequirementProfile j =
        new JobRequirementProfile(null, null, Fx.edu(4), null, null, null, null, null, null);
    var scored =
        new RuleBasedMatchScoringService()
            .calculate(
                new org.jobsite.matching.domain.model.ScoringInput(
                    new SeekerMatchingProfile(
                        Set.of(Fx.skill("S1", SkillImportance.PRIMARY)),
                        Fx.edu(3),
                        null,
                        null,
                        null,
                        null,
                        null),
                    1,
                    0),
                new JobRequirementProfile(
                    null,
                    Set.of(Fx.skill("S1", SkillImportance.REQUIRED)),
                    Fx.edu(4),
                    null,
                    null,
                    null,
                    null,
                    null,
                    null),
                1,
                POLICY);
    Match m =
        Match.compute(
            new org.jobsite.matching.domain.model.MatchId(seeker(1), job(1)),
            Fx.employer(1),
            scored,
            T60,
            Fx.T0);
    assertThat(s).isNotNull();
    assertThat(j).isNotNull();
    assertThat(m.state()).isEqualTo(MatchState.ABOVE_THRESHOLD);
    Map<JobPostingId, JobMatchingView> jobs = Map.of(job(1), Fx.recommendableJob(1));
    List<RankedJob> ranked = new JobRanker().rankJobs(List.of(m), jobs, null, Set.of());
    assertThat(ranked).hasSize(1);
    assertThat(ranked.get(0).insight().gaps())
        .anyMatch(i -> i.criterion() == MatchingCriterion.EDUCATION);
  }

  private static SeekerMatchingView seekerView(int n, boolean active, boolean visible) {
    return Fx.visibleActive(seeker(n))
        .withProfile(Fx.emptySeeker(), 1, Fx.T0)
        .withActive(active, Fx.T0)
        .withVisible(visible, Fx.T0);
  }

  @Test
  @DisplayName("T-BC11-U32 candidates: ABOVE only, active and visible only, best first, ties by id")
  void candidateRanking() {
    Map<JobSeekerId, SeekerMatchingView> seekers = new HashMap<>();
    seekers.put(seeker(1), seekerView(1, true, false));
    seekers.put(seeker(2), seekerView(2, false, true));
    seekers.put(seeker(3), seekerView(3, true, true));
    seekers.put(seeker(4), seekerView(4, true, true));
    seekers.put(seeker(5), seekerView(5, true, true));
    List<RankedCandidate> ranked =
        new CandidateRanker()
            .rankCandidates(
                List.of(
                    match(1, 1, 90, T60),
                    match(2, 1, 85, T60),
                    match(4, 1, 80, T60),
                    match(3, 1, 80, T60),
                    match(5, 1, 55, T60),
                    match(6, 1, 99, T60)),
                seekers,
                Optional.empty());
    assertThat(ranked).extracting(RankedCandidate::id).containsExactly(seeker(3), seeker(4));
  }

  @Test
  void candidateRankingAppliesTheQualificationRequirement() {
    Map<JobSeekerId, SeekerMatchingView> seekers = new HashMap<>();
    seekers.put(
        seeker(1),
        Fx.visibleActive(seeker(1))
            .withProfile(
                new SeekerMatchingProfile(null, Fx.edu(3), null, null, null, null, null),
                1,
                Fx.T0));
    seekers.put(seeker(2), Fx.visibleActive(seeker(2)));
    JobQualificationRequirement req =
        JobQualificationRequirement.restore(
            job(1), Fx.employer(1), Fx.edu(3), null, Set.of(), Fx.T0, Fx.user(1), 1);
    List<Match> matches = List.of(match(1, 1, 80, T60), match(2, 1, 80, T60));
    assertThat(new CandidateRanker().rankCandidates(matches, seekers, Optional.of(req)))
        .extracting(RankedCandidate::id)
        .containsExactly(seeker(1));
    assertThat(
            new CandidateRanker()
                .rankCandidates(
                    matches,
                    seekers,
                    Optional.of(JobQualificationRequirement.none(job(1), Fx.employer(1)))))
        .as("an empty requirement filters nothing, even a seeker without profile")
        .hasSize(2);
  }

  @Test
  @DisplayName("T-BC11-U20 a gender requirement filters nobody and no ranking signature takes one")
  void noGenderFilter() {
    Map<JobSeekerId, SeekerMatchingView> seekers = new HashMap<>();
    seekers.put(seeker(1), seekerView(1, true, true));
    seekers.put(seeker(2), seekerView(2, true, true));
    assertThat(
            new CandidateRanker()
                .rankCandidates(
                    List.of(match(1, 1, 90, T60), match(2, 1, 80, T60)), seekers, Optional.empty()))
        .extracting(RankedCandidate::id)
        .containsExactly(seeker(1), seeker(2));
    for (Class<?> type :
        List.of(
            CandidateRanker.class,
            CandidateSearch.class,
            ShortlistGenerator.class,
            JobRanker.class)) {
      for (Method m : type.getDeclaredMethods()) {
        for (Parameter p : m.getParameters()) {
          assertThat(p.getType()).isNotEqualTo(GenderRequirement.class);
        }
      }
      for (var f : type.getDeclaredFields()) {
        assertThat(f.getType()).isNotEqualTo(GenderRequirement.class);
      }
    }
  }

  @Test
  void shortlistEligibility() {
    List<RankedCandidate> ranked =
        List.of(
            new RankedCandidate(seeker(2), Fx.score(80), null),
            new RankedCandidate(seeker(1), Fx.score(70), null));
    assertThat(new ShortlistGenerator().eligibleRanking(ranked))
        .containsExactly(seeker(2), seeker(1));
  }

  private static RankedJob rankedJob(int job, int percentage, int key) {
    return new RankedJob(
        job(job),
        percentage,
        key,
        org.jobsite.matching.domain.model.OverallFit.GOOD,
        Fx.score(percentage),
        null);
  }

  @Test
  @DisplayName(
      "T-BC11-U44 with consent the collaborative score lifts a job; without it only the content-based order counts")
  void recommender() {
    List<RankedJob> ranked = List.of(rankedJob(1, 70, 70), rankedJob(2, 65, 65));
    Map<JobPostingId, Integer> collab = Map.of(job(2), 100, job(1), 0);
    List<RecommendedJob> with = new JobRecommender().recommend(ranked, collab, true, 10, POLICY);
    assertThat(with).extracting(RecommendedJob::id).containsExactly(job(2), job(1));
    assertThat(with).extracting(RecommendedJob::combinedScore).containsExactly(72, 56);
    assertThat(with.get(0).reason().type()).isEqualTo(ReasonType.COLLABORATIVE);
    assertThat(with.get(1).reason().type()).isEqualTo(ReasonType.CONTENT_BASED);
    List<RecommendedJob> without =
        new JobRecommender().recommend(ranked, collab, false, 10, POLICY);
    assertThat(without).extracting(RecommendedJob::id).containsExactly(job(1), job(2));
    assertThat(without).extracting(RecommendedJob::combinedScore).containsExactly(70, 65);
    assertThat(without).allMatch(j -> j.reason().type() == ReasonType.CONTENT_BASED);
    assertThat(new JobRecommender().recommend(ranked, collab, true, 1, POLICY)).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC11-U45 a job that did not pass the threshold is never added by the collaborative score")
  void recommenderOnlyRanksWhatIsGiven() {
    List<RankedJob> ranked = List.of(rankedJob(1, 70, 70));
    List<RecommendedJob> r =
        new JobRecommender().recommend(ranked, Map.of(job(9), 100), true, 10, POLICY);
    assertThat(r).extracting(RecommendedJob::id).containsExactly(job(1));
  }

  @Test
  void collaborativeReasonBoundaries() {
    assertThat(JobRecommender.combine(100, 100)).isEqualTo(100);
    assertThat(JobRecommender.combine(70, 0)).isEqualTo(56);
    assertThat(JobRecommender.combine(65, 100)).isEqualTo(72);
    assertThat(JobRecommender.isCollaborative(65, 50, 60)).as("floor 50").isTrue();
    assertThat(JobRecommender.isCollaborative(65, 49, 60)).as("below the floor").isFalse();
    assertThat(JobRecommender.isCollaborative(70, 100, 60)).as("2*100 = 200 > 80").isTrue();
    assertThat(JobRecommender.isCollaborative(70, 50, 60)).as("100 > 80").isTrue();
    assertThat(JobRecommender.isCollaborative(100, 50, 60)).as("100 > 320 is false").isFalse();
    assertThat(JobRecommender.isCollaborative(70, 50, 62)).as("2*50=100 > 8*8=64").isTrue();
    assertThat(JobRecommender.isCollaborative(72, 50, 62)).as("100 > 80").isTrue();
    assertThat(JobRecommender.isCollaborative(74, 50, 62)).as("100 > 96").isTrue();
    assertThat(JobRecommender.isCollaborative(75, 50, 62)).as("100 > 104 is false").isFalse();
  }

  @Test
  void topCriteriaAreTheThreeHeaviestContributions() {
    var breakdown =
        new java.util.EnumMap<MatchingCriterion, org.jobsite.matching.domain.model.CriterionResult>(
            MatchingCriterion.class);
    breakdown.put(
        MatchingCriterion.SKILLS,
        org.jobsite.matching.domain.model.CriterionResult.scored(MatchingCriterion.SKILLS, 100));
    breakdown.put(
        MatchingCriterion.EXPERIENCE,
        org.jobsite.matching.domain.model.CriterionResult.scored(
            MatchingCriterion.EXPERIENCE, 100));
    breakdown.put(
        MatchingCriterion.EDUCATION,
        org.jobsite.matching.domain.model.CriterionResult.scored(MatchingCriterion.EDUCATION, 100));
    breakdown.put(
        MatchingCriterion.LOCATION,
        org.jobsite.matching.domain.model.CriterionResult.scored(MatchingCriterion.LOCATION, 100));
    breakdown.put(
        MatchingCriterion.SALARY,
        org.jobsite.matching.domain.model.CriterionResult.scored(MatchingCriterion.SALARY, 0));
    breakdown.put(
        MatchingCriterion.TRAINING,
        org.jobsite.matching.domain.model.CriterionResult.of(
            MatchingCriterion.TRAINING, org.jobsite.matching.domain.model.CriterionStatus.UNKNOWN));
    RankedJob job =
        new RankedJob(
            job(1),
            90,
            90,
            org.jobsite.matching.domain.model.OverallFit.STRONG,
            new org.jobsite.matching.domain.model.MatchScore(90, breakdown),
            null);
    RecommendedJob r =
        new JobRecommender().recommend(List.of(job), Map.of(), false, 5, POLICY).get(0);
    assertThat(r.reason().topCriteria())
        .containsExactly(
            MatchingCriterion.SKILLS, MatchingCriterion.EXPERIENCE, MatchingCriterion.EDUCATION);
  }

  private static BehaviorProfile profile(int seeker, Object... jobsAndWeights) {
    BehaviorProfile p = BehaviorProfile.empty(seeker(seeker));
    for (int i = 0; i < jobsAndWeights.length; i += 2) {
      p =
          p.withSignal(
              job((Integer) jobsAndWeights[i]),
              new java.math.BigDecimal(jobsAndWeights[i + 1].toString()),
              Fx.T0);
    }
    return p;
  }

  @Test
  @DisplayName(
      "T-BC11-U46 neighbours that share an engaged job vote for the jobs the seeker has not engaged")
  void collaborativeScorer() {
    BehaviorProfile self = profile(1, 1, 1);
    BehaviorProfile n1 = profile(2, 1, 1, 2, 3);
    BehaviorProfile n2 = profile(3, 1, 1, 3, 1);
    Map<JobPostingId, Integer> scores =
        new CollaborativeScorer().score(self, List.of(n1, n2, self));
    assertThat(scores).containsOnlyKeys(job(2), job(3));
    assertThat(scores.get(job(2))).isEqualTo(100);
    assertThat(scores.get(job(3))).isEqualTo(33);
    assertThat(new CollaborativeScorer().score(BehaviorProfile.empty(seeker(1)), List.of(n1)))
        .isEmpty();
    assertThat(new CollaborativeScorer().score(self, List.of(profile(4, 7, 5))))
        .as("no shared job")
        .isEmpty();
    assertThat(new CollaborativeScorer().score(self, List.of())).isEmpty();
  }

  @Test
  void behaviorWeightsAccumulate() {
    BehaviorProfile p =
        profile(1, 1, 2).withSignal(job(1), new java.math.BigDecimal("1.5"), Fx.T0.plusSeconds(5));
    var w = p.signals().get(job(1));
    assertThat(w.totalWeight()).isEqualByComparingTo("3.5");
    assertThat(w.count()).isEqualTo(2);
    assertThat(w.lastSignalAt()).isEqualTo(Fx.T0.plusSeconds(5));
    var older =
        p.withSignal(job(1), java.math.BigDecimal.ONE, Fx.T0.minusSeconds(60))
            .signals()
            .get(job(1));
    assertThat(older.lastSignalAt()).as("never moves back").isEqualTo(Fx.T0.plusSeconds(5));
    assertThat(BehaviorProfile.toStoredWeight(1.23456)).isEqualByComparingTo("1.235");
  }

  private static SeekerMatchingView searchable(
      int n,
      boolean active,
      boolean visible,
      Set<String> skills,
      Integer years,
      String governorate) {
    Set<org.jobsite.matching.domain.model.WeightedSkill> ws = new java.util.HashSet<>();
    skills.forEach(s -> ws.add(Fx.skill(s, SkillImportance.PRIMARY)));
    SeekerMatchingProfile p =
        new SeekerMatchingProfile(
            ws,
            Fx.edu(3),
            Set.of(new TrainingProgramCode("T1")),
            years == null
                ? null
                : new org.jobsite.matching.domain.model.ExperienceSummary(years, Map.of()),
            governorate == null ? Set.of() : Set.of(loc(governorate, null)),
            null,
            null);
    return Fx.visibleActive(seeker(n))
        .withProfile(p, 1, Fx.T0)
        .withActive(active, Fx.T0)
        .withVisible(visible, Fx.T0);
  }

  private static CandidateSearchCriteria criteria(Set<String> skills, Integer years) {
    Set<SkillCode> codes = new java.util.HashSet<>();
    skills.forEach(s -> codes.add(new SkillCode(s)));
    return new CandidateSearchCriteria(codes, null, null, years, null, null, null);
  }

  @Test
  @DisplayName(
      "T-BC11-U47 search finds visible, active seekers that meet every filter; unknown experience fails a minimum")
  void search() {
    List<SeekerMatchingView> pool =
        List.of(
            searchable(1, true, true, Set.of("S1", "S2"), 5, "G1"),
            searchable(2, true, false, Set.of("S1", "S2"), 5, "G1"),
            searchable(3, false, true, Set.of("S1", "S2"), 5, "G1"),
            searchable(4, true, true, Set.of("S1"), 5, "G1"),
            searchable(5, true, true, Set.of("S1", "S2"), null, "G1"));
    CandidateSearchResult r =
        new CandidateSearch().search(criteria(Set.of("S1", "S2"), 3), pool, Map.of(), 0, 20);
    assertThat(r.hits()).extracting(CandidateHit::id).containsExactly(seeker(1));
    assertThat(r.totalHits()).isEqualTo(1);
    assertThat(r.hits().get(0).matchedSkillCount()).isEqualTo(2);
    assertThat(r.hits().get(0).matchPercentage()).isNull();
  }

  @Test
  void searchFiltersEducationTrainingAndGovernorate() {
    List<SeekerMatchingView> pool = List.of(searchable(1, true, true, Set.of("S1"), 5, "G1"));
    CandidateSearch s = new CandidateSearch();
    assertThat(
            s.search(
                    new CandidateSearchCriteria(null, Fx.edu(3), null, null, null, null, null),
                    pool,
                    Map.of(),
                    0,
                    5)
                .totalHits())
        .isEqualTo(1);
    assertThat(
            s.search(
                    new CandidateSearchCriteria(null, Fx.edu(4), null, null, null, null, null),
                    pool,
                    Map.of(),
                    0,
                    5)
                .totalHits())
        .isZero();
    assertThat(
            s.search(
                    new CandidateSearchCriteria(
                        null, null, Set.of(new TrainingProgramCode("T1")), null, null, null, null),
                    pool,
                    Map.of(),
                    0,
                    5)
                .totalHits())
        .isEqualTo(1);
    assertThat(
            s.search(
                    new CandidateSearchCriteria(
                        null, null, Set.of(new TrainingProgramCode("T9")), null, null, null, null),
                    pool,
                    Map.of(),
                    0,
                    5)
                .totalHits())
        .isZero();
    assertThat(
            s.search(
                    new CandidateSearchCriteria(
                        null, null, null, null, Set.of("G1", "G2"), null, null),
                    pool,
                    Map.of(),
                    0,
                    5)
                .totalHits())
        .isEqualTo(1);
    assertThat(
            s.search(
                    new CandidateSearchCriteria(null, null, null, null, Set.of("G2"), null, null),
                    pool,
                    Map.of(),
                    0,
                    5)
                .totalHits())
        .isZero();
    assertThat(s.search(criteria(Set.of(), 5), pool, Map.of(), 0, 5).totalHits())
        .as("exactly the minimum years")
        .isEqualTo(1);
    assertThat(s.search(criteria(Set.of(), 6), pool, Map.of(), 0, 5).totalHits()).isZero();
  }

  @Test
  void searchOrdersAndPages() {
    List<SeekerMatchingView> pool =
        List.of(
            searchable(3, true, true, Set.of("S1"), 5, "G1"),
            searchable(1, true, true, Set.of("S1", "S2"), 5, "G1"),
            searchable(2, true, true, Set.of("S1"), 5, "G1"));
    CandidateSearch s = new CandidateSearch();
    CandidateSearchCriteria none =
        new CandidateSearchCriteria(null, Fx.edu(1), null, null, null, null, null);
    CandidateSearchResult all =
        s.search(
            new CandidateSearchCriteria(
                Set.of(new SkillCode("S1"), new SkillCode("S2")),
                null,
                null,
                null,
                null,
                null,
                null),
            pool,
            Map.of(),
            0,
            10);
    assertThat(all.hits()).extracting(CandidateHit::id).containsExactly(seeker(1));
    CandidateSearchResult byId = s.search(none, pool, Map.of(), 0, 2);
    assertThat(byId.hits()).extracting(CandidateHit::id).containsExactly(seeker(1), seeker(2));
    assertThat(byId.totalHits()).isEqualTo(3);
    assertThat(s.search(none, pool, Map.of(), 1, 2).hits())
        .extracting(CandidateHit::id)
        .containsExactly(seeker(3));
    assertThat(s.search(none, pool, Map.of(), 2, 2).hits()).isEmpty();
    // job search: best percentage first, unknown last, then id
    Match m1 = match(2, 1, 90, T60);
    Match m2 = match(3, 1, 70, T60);
    CandidateSearchCriteria forJob =
        new CandidateSearchCriteria(null, Fx.edu(1), null, null, null, null, job(1));
    assertThat(s.search(forJob, pool, Map.of(seeker(2), m1, seeker(3), m2), 0, 10).hits())
        .extracting(CandidateHit::id)
        .containsExactly(seeker(2), seeker(3), seeker(1));
    Match withdrawn = match(2, 1, 90, T60);
    withdrawn.withdraw();
    assertThat(
            s.search(forJob, pool, Map.of(seeker(2), withdrawn), 0, 10)
                .hits()
                .get(0)
                .matchPercentage())
        .isNull();
    SeekerMatchingView noProfile = Fx.visibleActive(seeker(9));
    assertThat(s.search(none, List.of(noProfile), Map.of(), 0, 5).totalHits()).isZero();
  }

  @Test
  @DisplayName("T-BC11-U48 availability is not supported and an empty search is invalid")
  void searchCriteriaValidation() {
    assertThat(
            CandidateSearchCriteria.validated(
                    new CandidateSearchCriteria(
                        Set.of(new SkillCode("S1")), null, null, null, null, "IMMEDIATE", null))
                .error()
                .code())
        .isEqualTo("MATCHING_AVAILABILITY_NOT_SUPPORTED");
    assertThat(
            CandidateSearchCriteria.validated(
                    new CandidateSearchCriteria(null, null, null, null, null, null, job(1)))
                .error()
                .code())
        .isEqualTo("MATCHING_INVALID_SEARCH_CRITERIA");
    assertThat(
            CandidateSearchCriteria.validated(
                    new CandidateSearchCriteria(null, null, null, -1, null, null, null))
                .error()
                .code())
        .isEqualTo("MATCHING_INVALID_SEARCH_CRITERIA");
    assertThat(
            CandidateSearchCriteria.validated(
                    new CandidateSearchCriteria(null, null, null, 0, null, null, null))
                .isSuccess())
        .as("0 years is a filter")
        .isTrue();
    Set<SkillCode> many = new java.util.HashSet<>();
    for (int i = 0; i < 21; i++) {
      many.add(new SkillCode("S" + i));
    }
    assertThat(
            CandidateSearchCriteria.validated(
                    new CandidateSearchCriteria(many, null, null, null, null, null, null))
                .error()
                .code())
        .isEqualTo("MATCHING_INVALID_SEARCH_CRITERIA");
    many.remove(new SkillCode("S0"));
    assertThat(
            CandidateSearchCriteria.validated(
                    new CandidateSearchCriteria(many, null, null, null, null, null, null))
                .isSuccess())
        .isTrue();
    assertThat(
            CandidateSearchCriteria.validated(
                    new CandidateSearchCriteria(null, Fx.edu(1), null, null, null, null, null))
                .isSuccess())
        .isTrue();
    assertThat(
            CandidateSearchCriteria.validated(
                    new CandidateSearchCriteria(
                        null, null, Set.of(new TrainingProgramCode("T1")), null, null, null, null))
                .isSuccess())
        .isTrue();
    assertThat(
            CandidateSearchCriteria.validated(
                    new CandidateSearchCriteria(null, null, null, null, Set.of("G1"), null, null))
                .isSuccess())
        .isTrue();
  }

  @Test
  void candidatePagesAreSlices() {
    List<RankedCandidate> ranked =
        List.of(
            new RankedCandidate(seeker(1), Fx.score(90), null),
            new RankedCandidate(seeker(2), Fx.score(80), null),
            new RankedCandidate(seeker(3), Fx.score(70), null));
    CandidateRecommender r = new CandidateRecommender();
    assertThat(r.recommend(ranked, 0, 2))
        .extracting(RankedCandidate::id)
        .containsExactly(seeker(1), seeker(2));
    assertThat(r.recommend(ranked, 2, 2))
        .extracting(RankedCandidate::id)
        .containsExactly(seeker(3));
    assertThat(r.recommend(ranked, 3, 2)).isEmpty();
    assertThat(r.recommend(ranked, 0, 0)).isEmpty();
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> r.recommend(ranked, -1, 1))
        .isInstanceOf(IllegalArgumentException.class);
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> r.recommend(ranked, 0, -1))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
