package org.jobsite.matching.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.matching.application.Stubs;
import org.jobsite.matching.application.Stubs.Call;
import org.jobsite.matching.contracts.events.ShortlistGenerated;
import org.jobsite.matching.domain.model.ComputationStamp;
import org.jobsite.matching.domain.model.CriterionResult;
import org.jobsite.matching.domain.model.CriterionStatus;
import org.jobsite.matching.domain.model.FitInsight;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.JobRequirementProfile;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchId;
import org.jobsite.matching.domain.model.MatchScore;
import org.jobsite.matching.domain.model.MatchThreshold;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.MatchingPolicy;
import org.jobsite.matching.domain.model.MatchingWeights;
import org.jobsite.matching.domain.model.OverallFit;
import org.jobsite.matching.domain.model.PolicyVersionNumber;
import org.jobsite.matching.domain.model.ScoringResult;
import org.jobsite.matching.domain.model.SeekerMatchingProfile;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.Shortlist;
import org.jobsite.matching.domain.model.ShortlistEntry;
import org.jobsite.matching.domain.model.ShortlistSize;
import org.jobsite.matching.domain.repository.JobMatchingViewRepository;
import org.jobsite.matching.domain.repository.JobQualificationRequirementRepository;
import org.jobsite.matching.domain.repository.MatchRepository;
import org.jobsite.matching.domain.repository.MatchingPolicyRepository;
import org.jobsite.matching.domain.repository.SeekerMatchingViewRepository;
import org.jobsite.matching.domain.repository.ShortlistRepository;
import org.junit.jupiter.api.Test;

class GenerateShortlistHandlerTest {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
  private static final JobPostingId JOB = new JobPostingId(new UUID(1, 1));
  private static final EmployerId EMPLOYER = new EmployerId(new UUID(2, 2));
  private static final int PAGE = 500;

  private final List<Call> log = new ArrayList<>();
  private final List<Object> events = new ArrayList<>();
  private final List<Shortlist> saved = new ArrayList<>();

  private static JobSeekerId seeker(int n) {
    return new JobSeekerId(new UUID(0, n));
  }

  private static Match match(int seeker) {
    Map<MatchingCriterion, CriterionResult> breakdown = new EnumMap<>(MatchingCriterion.class);
    for (MatchingCriterion c : MatchingCriterion.values()) {
      breakdown.put(c, CriterionResult.of(c, CriterionStatus.UNKNOWN));
    }
    ScoringResult result =
        new ScoringResult(
            new MatchScore(100, breakdown),
            new FitInsight(List.of(), List.of(), OverallFit.of(100, 50)),
            new ComputationStamp(new PolicyVersionNumber(1), 1, 0, 1));
    return Match.compute(
        new MatchId(seeker(seeker), JOB), EMPLOYER, result, new MatchThreshold(50), NOW);
  }

  private static JobMatchingView job(boolean archived) {
    JobMatchingView v =
        JobMatchingView.unpublished(JOB, NOW)
            .published(EMPLOYER, NOW)
            .withProfile(
                new JobRequirementProfile(null, null, null, null, null, null, null, null, null),
                1,
                EMPLOYER,
                NOW);
    return archived ? v.notRecommendable(true, NOW) : v;
  }

  private static MatchingPolicy policy(int size) {
    Map<MatchingCriterion, BigDecimal> w = new EnumMap<>(MatchingCriterion.class);
    w.put(MatchingCriterion.SKILLS, new BigDecimal("0.40"));
    w.put(MatchingCriterion.EDUCATION, new BigDecimal("0.15"));
    w.put(MatchingCriterion.TRAINING, new BigDecimal("0.05"));
    w.put(MatchingCriterion.LOCATION, new BigDecimal("0.10"));
    w.put(MatchingCriterion.EXPERIENCE, new BigDecimal("0.20"));
    w.put(MatchingCriterion.SALARY, new BigDecimal("0.10"));
    return MatchingPolicy.seed(
        MatchingWeights.of(w).value(), new MatchThreshold(50), new ShortlistSize(size), NOW);
  }

  /** The handler against {@code matchCount} matches (seekers 1..n, all above the threshold). */
  private GenerateShortlistHandler handler(
      int policySize, int matchCount, JobMatchingView job, Shortlist existing) {
    List<Match> all = new ArrayList<>();
    for (int i = 1; i <= matchCount; i++) {
      all.add(match(i));
    }
    CommandDependencies d =
        new CommandDependencies(
            Stubs.of(MatchingPolicyRepository.class, log, c -> policy(policySize)),
            Stubs.of(
                MatchRepository.class,
                log,
                c -> {
                  if (!c.method().equals("findAboveThresholdByJob")) {
                    return Stubs.DEFAULT;
                  }
                  int offset = (int) c.args().get(1);
                  int limit = (int) c.args().get(2);
                  return all.subList(
                      Math.min(offset, all.size()), Math.min(offset + limit, all.size()));
                }),
            Stubs.of(
                ShortlistRepository.class,
                log,
                c -> {
                  if (c.method().equals("save")) {
                    saved.add((Shortlist) c.args().get(0));
                    return Stubs.DEFAULT;
                  }
                  return c.method().equals("findById")
                      ? Optional.ofNullable(existing)
                      : Stubs.DEFAULT;
                }),
            null,
            Stubs.of(JobQualificationRequirementRepository.class, log, c -> Optional.empty()),
            null,
            Stubs.of(
                SeekerMatchingViewRepository.class,
                log,
                c -> {
                  if (!c.method().equals("findByIds")) {
                    return Stubs.DEFAULT;
                  }
                  List<SeekerMatchingView> views = new ArrayList<>();
                  for (Object id : (java.util.Collection<?>) c.args().get(0)) {
                    views.add(
                        SeekerMatchingView.initial((JobSeekerId) id, true, NOW)
                            .withProfile(
                                new SeekerMatchingProfile(null, null, null, null, null, null, null),
                                1,
                                NOW));
                  }
                  return views;
                }),
            Stubs.of(
                JobMatchingViewRepository.class,
                log,
                c -> c.method().equals("findById") ? Optional.ofNullable(job) : Stubs.DEFAULT),
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            200,
            true,
            Clock.fixed(NOW, ZoneOffset.UTC),
            null,
            Stubs.of(
                EventPublisher.class,
                log,
                c -> {
                  if (c.method().equals("publish")) {
                    events.add(c.args().get(0));
                  }
                  return Stubs.DEFAULT;
                }));
    return new GenerateShortlistHandler(d);
  }

  private List<Integer> offsets() {
    return log.stream()
        .filter(c -> c.name().equals("MatchRepository.findAboveThresholdByJob"))
        .map(c -> (Integer) c.args().get(1))
        .toList();
  }

  @Test
  void nothingHappensForAJobWithoutProjectionEmployerOrProfile() {
    assertThat(handler(10, 5, null, null).handle(new GenerateShortlist(JOB)).value()).isEmpty();
    JobMatchingView noEmployer = JobMatchingView.unpublished(JOB, NOW);
    assertThat(handler(10, 5, noEmployer, null).handle(new GenerateShortlist(JOB)).value())
        .isEmpty();
    JobMatchingView noProfile = JobMatchingView.unpublished(JOB, NOW).published(EMPLOYER, NOW);
    assertThat(handler(10, 5, noProfile, null).handle(new GenerateShortlist(JOB)).value())
        .isEmpty();
    assertThat(saved).isEmpty();
    assertThat(events).isEmpty();
  }

  @Test
  void theFirstGenerationFillsUpToTheSizeSavesAndPublishesOnce() {
    var result = handler(3, 10, job(false), null).handle(new GenerateShortlist(JOB));
    assertThat(result.value()).contains(3);
    assertThat(saved).hasSize(1);
    assertThat(saved.get(0).entries())
        .extracting(ShortlistEntry::jobSeekerId)
        .containsExactly(seeker(1), seeker(2), seeker(3));
    assertThat(saved.get(0).activeView()).isTrue();
    assertThat(events).containsExactly(new ShortlistGenerated(JOB.value(), JOB, EMPLOYER, 3));
  }

  @Test
  void anArchivedJobKeepsItsShortlistOutOfTheActiveView() {
    handler(3, 10, job(true), null).handle(new GenerateShortlist(JOB));
    assertThat(saved.get(0).activeView()).isFalse();
  }

  @Test
  void regeneratingTheSameRankingPublishesNothing() {
    Shortlist existing = Shortlist.open(JOB, EMPLOYER);
    existing.regenerate(
        List.of(seeker(1), seeker(2), seeker(3)),
        new ShortlistSize(3),
        new PolicyVersionNumber(1),
        NOW.minusSeconds(60));
    existing.pullDomainEvents();
    var result = handler(3, 10, job(false), existing).handle(new GenerateShortlist(JOB));
    assertThat(result.value()).contains(3);
    assertThat(events).isEmpty();
    assertThat(saved).hasSize(1);
  }

  @Test
  void readsOnePageAtATimeUntilEnoughSeekersAreEligible() {
    // size 600: the first full page (500) is not enough, the second one (200) is
    var result = handler(600, 700, job(false), null).handle(new GenerateShortlist(JOB));
    assertThat(result.value()).contains(600);
    assertThat(offsets()).containsExactly(0, PAGE);
  }

  @Test
  void aFullPageIsFollowedByAnotherReadAndAShortPageEndsTheScan() {
    handler(600, PAGE, job(false), null).handle(new GenerateShortlist(JOB));
    assertThat(offsets())
        .as("exactly one full page: ask for the next, which is empty")
        .containsExactly(0, PAGE);

    log.clear();
    handler(600, PAGE - 1, job(false), null).handle(new GenerateShortlist(JOB));
    assertThat(offsets()).as("a short page is the last").containsExactly(0);
  }

  @Test
  void theScanWantsTheSizePlusManualEntriesPlusRemovedSeekers() {
    // size 500 and nothing else: the first page is enough
    handler(500, 600, job(false), null).handle(new GenerateShortlist(JOB));
    assertThat(offsets()).containsExactly(0);

    // one manual entry: 501 are wanted, so the second page is read as well
    log.clear();
    Shortlist withManual = Shortlist.open(JOB, EMPLOYER);
    withManual.addManual(seeker(900), new UserAccountId(new UUID(3, 3)), NOW);
    handler(500, 600, job(false), withManual).handle(new GenerateShortlist(JOB));
    assertThat(offsets()).containsExactly(0, PAGE);

    // one manually removed seeker counts the same
    log.clear();
    Shortlist withRemoved = Shortlist.open(JOB, EMPLOYER);
    withRemoved.addManual(seeker(901), new UserAccountId(new UUID(3, 3)), NOW);
    withRemoved.removeManual(seeker(901));
    handler(500, 600, job(false), withRemoved).handle(new GenerateShortlist(JOB));
    assertThat(offsets()).containsExactly(0, PAGE);
  }

  @Test
  void manualEntriesAndRemovedSeekersAreNotGeneratedAgain() {
    Shortlist existing = Shortlist.open(JOB, EMPLOYER);
    existing.addManual(seeker(1), new UserAccountId(new UUID(3, 3)), NOW);
    existing.addManual(seeker(2), new UserAccountId(new UUID(3, 3)), NOW);
    existing.removeManual(seeker(2));
    handler(2, 10, job(false), existing).handle(new GenerateShortlist(JOB));
    assertThat(saved.get(0).entries())
        .extracting(ShortlistEntry::jobSeekerId)
        .containsExactly(seeker(1), seeker(3), seeker(4));
  }
}
