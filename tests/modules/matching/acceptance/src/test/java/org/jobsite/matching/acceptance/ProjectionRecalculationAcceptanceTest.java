package org.jobsite.matching.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.jobsite.matching.acceptance.support.MatchingHarness.ON_SEEKER_PROFILE;
import static org.jobsite.matching.acceptance.support.ResultAssertions.assertFailure;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.contracts.events.JobRequirementProfileUpdated;
import org.jobsite.cvjobanalysis.contracts.events.SeekerMatchingProfileUpdated;
import org.jobsite.matching.acceptance.support.Fixtures;
import org.jobsite.matching.acceptance.support.LogCapture;
import org.jobsite.matching.acceptance.support.MatchingHarness;
import org.jobsite.matching.application.MatchingSettings;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.jobsite.matching.domain.model.CriterionStatus;
import org.jobsite.matching.domain.model.GenderRequirement;
import org.jobsite.matching.domain.model.InsightItem;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchState;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.OverallFit;
import org.jobsite.matching.domain.model.ScoringInput;
import org.jobsite.matching.domain.model.SeekerMatchingProfile;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.TaskStatus;
import org.jobsite.matching.domain.model.TaskType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S2: projections #12 / #13 / #6 / #22, the recalculation engine and #14 (AC-BC11-04, 09, 12,
 * 13, 37, 39; T-BC11-A01 ... A04, A49).
 *
 * <p>Percentages are driven through the EXPERIENCE criterion, see {@link Fixtures}: a seeker with
 * 100 years against {@code job().scoring(s)} scores exactly {@code s} under every weight set.
 */
@Tag("BC-11")
class ProjectionRecalculationAcceptanceTest {

  private final MatchingHarness h = new MatchingHarness();
  private final EmployerId employer = h.newEmployer();

  @Test
  @DisplayName(
      "T-BC11-A01 AC-BC11-09 AC-BC11-39 #12 stores the projection (active, public by default, no consent), enqueues one SEEKER task, the worker computes 3 matches (80, 61, 40) and publishes #14 only for the two at or above the threshold")
  void profileUpdateRecalculatesAndPublishesCrossings() {
    JobPostingId j80 = h.newJob();
    JobPostingId j61 = h.newJob();
    JobPostingId j40 = h.newJob();
    h.job(j80, employer, Fixtures.job().scoring(80).build());
    h.job(j61, employer, Fixtures.job().scoring(61).build());
    h.job(j40, employer, Fixtures.job().scoring(40).build());
    h.settle();
    JobSeekerId s = h.newSeeker();

    int version = h.seeker(s, Fixtures.centurion());

    SeekerMatchingView view = h.seekerViews.findById(s).orElseThrow();
    assertThat(view.profileVersion()).isEqualTo(version);
    assertThat(view.profile()).isEqualTo(Fixtures.centurion());
    assertThat(view.active()).isTrue();
    assertThat(view.visibleToEmployers()).as("default visibility PUBLIC (T-BC11-A49)").isTrue();
    assertThat(view.behaviorConsent()).as("opt-in").isFalse();
    assertThat(view.preferenceRevision()).isZero();
    assertThat(h.tasks.pendingFor(TaskType.SEEKER, s.value())).hasSize(1);

    h.settle();

    assertThat(h.tasks.pendingFor(TaskType.SEEKER, s.value())).isEmpty();
    assertThat(h.tasks.count(TaskType.SEEKER, TaskStatus.DONE)).isEqualTo(1);
    assertThat(h.matches.count(s)).isEqualTo(3);
    assertThat(h.match(s, j80).score().overall()).isEqualTo(80);
    assertThat(h.match(s, j61).score().overall()).isEqualTo(61);
    assertThat(h.match(s, j40).score().overall()).isEqualTo(40);
    assertThat(h.match(s, j80).state()).isEqualTo(MatchState.ABOVE_THRESHOLD);
    assertThat(h.match(s, j61).state()).isEqualTo(MatchState.ABOVE_THRESHOLD);
    assertThat(h.match(s, j40).state()).isEqualTo(MatchState.BELOW_THRESHOLD);
    assertThat(h.match(s, j80).computedWith().seekerProfileVersion()).isEqualTo(version);
    assertThat(h.match(s, j80).computedWith().policyVersion().value()).isEqualTo(1);

    List<MatchGenerated> crossings = h.published(MatchGenerated.class);
    assertThat(crossings).hasSize(2);
    assertThat(crossings).extracting(MatchGenerated::matchScore).containsExactlyInAnyOrder(80, 61);
    MatchGenerated first =
        crossings.stream().filter(e -> e.jobPostingId().equals(j80)).findFirst().orElseThrow();
    assertThat(first.jobSeekerId()).isEqualTo(s);
    assertThat(first.matchId()).isEqualTo(s.value() + ":" + j80.value());
    assertThat(first.aggregateId()).isEqualTo(first.matchId());
  }

  @Test
  @DisplayName(
      "T-BC11-A02 the same #12 delivered again with a new eventId leaves the projection and the matches unchanged and publishes no new #14")
  void redeliveredProfileUpdateIsHarmless() {
    JobPostingId job = h.newJob();
    h.job(job, employer, Fixtures.job().scoring(80).build());
    JobSeekerId s = h.newSeeker();
    int version = h.seeker(s, Fixtures.centurion());
    h.settle();
    int events = h.published(MatchGenerated.class).size();
    int version0 = h.seekerViews.findById(s).orElseThrow().profileVersion();
    Match before = h.match(s, job);

    h.deliverOk(
        ON_SEEKER_PROFILE, h.envelopes.envelope(new SeekerMatchingProfileUpdated(s, version)));
    h.settle();

    assertThat(h.seekerViews.findById(s).orElseThrow().profileVersion()).isEqualTo(version0);
    assertThat(h.match(s, job).computedWith()).isEqualTo(before.computedWith());
    assertThat(h.match(s, job).score()).isEqualTo(before.score());
    assertThat(h.published(MatchGenerated.class)).hasSize(events);
  }

  @Test
  @DisplayName(
      "T-BC11-A03 a #12 for an older profile version arriving after a newer one is stored changes nothing (monotonic)")
  void olderProfileVersionIsIgnored() {
    JobSeekerId s = h.newSeeker();
    SeekerMatchingProfile v1 = Fixtures.seeker().years(10).build();
    SeekerMatchingProfile v2 = Fixtures.seeker().years(20).build();
    int first = h.seeker(s, v1);
    int second = h.seeker(s, v2);
    assertThat(second).isGreaterThan(first);
    h.settle();

    h.profiles.putSeeker(s, v1, first);
    h.deliverOk(
        ON_SEEKER_PROFILE, h.envelopes.envelope(new SeekerMatchingProfileUpdated(s, first)));
    h.settle();

    SeekerMatchingView view = h.seekerViews.findById(s).orElseThrow();
    assertThat(view.profileVersion()).isEqualTo(second);
    assertThat(view.profile()).isEqualTo(v2);
  }

  @Test
  @DisplayName(
      "T-BC11-A04 BC-09 unavailable: #12 and #13 fail UNAVAILABLE (MATCHING_UPSTREAM_UNAVAILABLE, inbox retry), nothing is stored and no task is enqueued; after recovery the same event succeeds")
  void upstreamOutageStoresNothing() {
    JobSeekerId s = h.newSeeker();
    JobPostingId job = h.newJob();
    h.profiles.putSeeker(s, Fixtures.centurion(), 1);
    h.profiles.putJob(job, employer, Fixtures.job().scoring(80).build(), 1);
    h.profiles.unavailable(true);

    Result<Void> seeker =
        h.deliver(ON_SEEKER_PROFILE, h.envelopes.envelope(new SeekerMatchingProfileUpdated(s, 1)));
    Result<Void> jobResult =
        h.deliver(
            MatchingHarness.ON_JOB_PROFILE,
            h.envelopes.envelope(new JobRequirementProfileUpdated(job, 1)));

    assertFailure(seeker, "MATCHING_UPSTREAM_UNAVAILABLE", ErrorKind.UNAVAILABLE);
    assertFailure(jobResult, "MATCHING_UPSTREAM_UNAVAILABLE", ErrorKind.UNAVAILABLE);
    assertThat(h.seekerViews.has(s)).isFalse();
    assertThat(h.jobViews.findById(job)).isEmpty();
    assertThat(h.tasks.all()).isEmpty();

    h.profiles.unavailable(false);
    h.deliverOk(ON_SEEKER_PROFILE, h.envelopes.envelope(new SeekerMatchingProfileUpdated(s, 1)));
    assertThat(h.seekerViews.has(s)).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC11-A04 a #12 or #13 for a profile BC-09 does not know (not built, seeker purged) is a Success no-op: no projection, no task")
  void unknownProfileIsANoOp() {
    JobSeekerId s = h.newSeeker();
    JobPostingId job = h.newJob();

    h.deliverOk(ON_SEEKER_PROFILE, h.envelopes.envelope(new SeekerMatchingProfileUpdated(s, 1)));
    h.deliverOk(
        MatchingHarness.ON_JOB_PROFILE,
        h.envelopes.envelope(new JobRequirementProfileUpdated(job, 1)));

    assertThat(h.seekerViews.has(s)).isFalse();
    assertThat(h.jobViews.findById(job)).isEmpty();
    assertThat(h.tasks.all()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC11-A02 AC-BC11-39 #14 only on a crossing: a recalculation that stays above (70 -> 75) publishes nothing, falling below (50) publishes nothing, rising above again (90) publishes one")
  void matchGeneratedOnlyOnCrossings() {
    JobSeekerId s = h.newSeeker();
    JobPostingId job = h.newJob();
    h.job(job, employer, Fixtures.job().scoring(70).build());
    h.seeker(s, Fixtures.centurion());
    h.settle();
    assertThat(h.published(MatchGenerated.class)).hasSize(1);

    h.jobProfileChanged(job, employer, Fixtures.job().scoring(75).build());
    h.settle();
    assertThat(h.match(s, job).score().overall()).isEqualTo(75);
    assertThat(h.published(MatchGenerated.class)).as("stays above").hasSize(1);

    h.jobProfileChanged(job, employer, Fixtures.job().scoring(50).build());
    h.settle();
    assertThat(h.match(s, job).state()).isEqualTo(MatchState.BELOW_THRESHOLD);
    assertThat(h.published(MatchGenerated.class)).as("falls below").hasSize(1);

    h.jobProfileChanged(job, employer, Fixtures.job().scoring(90).build());
    h.settle();
    assertThat(h.match(s, job).state()).isEqualTo(MatchState.ABOVE_THRESHOLD);
    assertThat(h.published(MatchGenerated.class)).as("crosses again").hasSize(2);
    assertThat(h.published(MatchGenerated.class).get(1).matchScore()).isEqualTo(90);
  }

  @Test
  @DisplayName(
      "T-BC11-A01 INV-BC11-35 a seeker with 450 recommendable jobs is recalculated in chunks of 200, 200 and 50 matches; every match is computed and 450 crossings are published")
  void recalculationIsChunked() {
    List<JobPostingId> jobs = new ArrayList<>();
    for (int i = 0; i < 450; i++) {
      JobPostingId j = h.newJob();
      jobs.add(j);
      h.job(j, employer, Fixtures.job().scoring(70).build());
    }
    h.settle();
    int savesBefore = h.matches.saveAllSizes().size();
    JobSeekerId s = h.newSeeker();

    h.seeker(s, Fixtures.centurion());
    h.settle();

    assertThat(h.matches.count(s)).isEqualTo(450);
    List<Integer> chunks =
        h.matches.saveAllSizes().subList(savesBefore, h.matches.saveAllSizes().size());
    assertThat(chunks).containsExactly(200, 200, 50);
    assertThat(h.published(MatchGenerated.class)).hasSize(450);
    assertThat(jobs).allSatisfy(j -> assertThat(h.match(s, j).score().overall()).isEqualTo(70));
  }

  @Test
  @DisplayName(
      "T-BC11-A01 the chunk size is configuration: 50 gives chunks of 50; a value above 200 is rejected at startup, 200 is accepted")
  void chunkSizeIsBoundedAtStartup() {
    MatchingSettings defaults = MatchingSettings.defaults();
    MatchingSettings fifty =
        new MatchingSettings(
            50,
            defaults.defaultVisible(),
            defaults.weeklyBatch(),
            defaults.workerMaxAttempts(),
            defaults.workerLease());
    MatchingHarness small = new MatchingHarness(fifty);
    EmployerId e = small.newEmployer();
    for (int i = 0; i < 120; i++) {
      small.job(small.newJob(), e, Fixtures.job().scoring(70).build());
    }
    small.settle();
    int before = small.matches.saveAllSizes().size();
    small.seeker(small.newSeeker(), Fixtures.centurion());
    small.settle();
    List<Integer> chunks =
        small.matches.saveAllSizes().subList(before, small.matches.saveAllSizes().size());
    assertThat(chunks).containsExactly(50, 50, 20);

    assertThatThrownBy(() ->
            new MatchingHarness(
                new MatchingSettings(
                    201,
                    defaults.defaultVisible(),
                    defaults.weeklyBatch(),
                    defaults.workerMaxAttempts(),
                    defaults.workerLease())))
        .isInstanceOf(IllegalArgumentException.class);
    MatchingSettings max =
        new MatchingSettings(
            200,
            defaults.defaultVisible(),
            defaults.weeklyBatch(),
            defaults.workerMaxAttempts(),
            defaults.workerLease());
    assertThat(new MatchingHarness(max)).isNotNull();
  }

  @Test
  @DisplayName(
      "T-BC11-A02 duplicate SEEKER tasks while one is pending are one task (debounce): five profile updates before the worker runs leave one pending SEEKER task")
  void tasksAreDebounced() {
    JobSeekerId s = h.newSeeker();
    for (int i = 0; i < 5; i++) {
      h.seeker(s, Fixtures.seeker().years(10 + i).build());
    }

    assertThat(h.tasks.pendingFor(TaskType.SEEKER, s.value())).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC11-A15 AC-BC11-07 a #6 is last-writer-wins by envelope time: an older or equal one is ignored (revision stays), a newer one raises the revision by 1 and enqueues a SEEKER task")
  void preferencesAreLastWriterWins() {
    JobSeekerId s = h.newSeeker();
    h.seeker(s, Fixtures.centurion());
    h.settle();
    h.clock.advance(Duration.ofHours(1));

    assertThat(h.preferences(s, MatchingHarness.preferredLocations("NABLUS")).isSuccess()).isTrue();
    SeekerMatchingView first = h.seekerViews.findById(s).orElseThrow();
    assertThat(first.preferenceRevision()).isEqualTo(1);
    assertThat(first.preference().locations()).containsExactly(Fixtures.NABLUS);
    assertThat(first.preferenceChangedAt()).isEqualTo(h.clock.instant());
    assertThat(h.tasks.pendingFor(TaskType.SEEKER, s.value())).hasSize(1);
    h.settle();

    // equal occurredAt: ignored
    assertThat(h.preferences(s, MatchingHarness.preferredLocations("HEBRON")).isSuccess()).isTrue();
    assertThat(h.seekerViews.findById(s).orElseThrow().preferenceRevision()).isEqualTo(1);
    assertThat(h.seekerViews.findById(s).orElseThrow().preference().locations())
        .containsExactly(Fixtures.NABLUS);

    // older occurredAt: ignored
    h.clock.advance(Duration.ofMinutes(-30));
    assertThat(h.preferences(s, MatchingHarness.preferredLocations("HEBRON")).isSuccess()).isTrue();
    assertThat(h.seekerViews.findById(s).orElseThrow().preferenceRevision()).isEqualTo(1);

    // newer: applied
    h.clock.advance(Duration.ofHours(2));
    assertThat(h.preferences(s, MatchingHarness.preferredLocations("HEBRON")).isSuccess()).isTrue();
    SeekerMatchingView third = h.seekerViews.findById(s).orElseThrow();
    assertThat(third.preferenceRevision()).isEqualTo(2);
    assertThat(third.preference().locations()).containsExactly(Fixtures.HEBRON);
  }

  @Test
  @DisplayName(
      "T-BC11-A15 a #6 for a seeker without a profile creates the projection with the preference only; no match is computed")
  void preferencesBeforeTheProfile() {
    JobSeekerId s = h.newSeeker();
    h.job(h.newJob(), employer, Fixtures.job().scoring(80).build());
    h.settle();

    assertThat(h.preferences(s, MatchingHarness.preferredSalary(3000, 4000)).isSuccess()).isTrue();
    h.settle();

    SeekerMatchingView view = h.seekerViews.findById(s).orElseThrow();
    assertThat(view.profile()).isNull();
    assertThat(view.profileVersion()).isZero();
    assertThat(view.preferenceRevision()).isEqualTo(1);
    assertThat(h.matches.count(s)).isZero();
  }

  @Test
  @DisplayName(
      "T-BC11-A15 G-XQ-30 a #6 changes the percentage through the overlay: a seeker's profile salary 5000-6000 against a job 3000-4000 gives SALARY 75 -> after the #6 (3500-4500) the recalculation scores SALARY 100 and the stamp carries preferenceRevision 1")
  void preferenceOverlayFeedsScoring() {
    JobSeekerId s = h.newSeeker();
    JobPostingId job = h.newJob();
    h.job(job, employer, Fixtures.job().salary(3000, 4000).build());
    h.seeker(s, Fixtures.seeker().salary(5000, 6000).build());
    h.settle();
    Match before = h.match(s, job);
    assertThat(before.score().breakdown().get(MatchingCriterion.SALARY).score()).isEqualTo(75);
    assertThat(before.computedWith().preferenceRevision()).isZero();

    h.clock.advance(Duration.ofMinutes(5));
    h.preferences(s, MatchingHarness.preferredSalary(3500, 4500));
    h.settle();

    Match after = h.match(s, job);
    assertThat(after.score().breakdown().get(MatchingCriterion.SALARY).score()).isEqualTo(100);
    assertThat(after.score().overall()).isEqualTo(100);
    assertThat(after.computedWith().preferenceRevision()).isEqualTo(1);
  }

  @Test
  @DisplayName(
      "T-BC11-A02 INV-BC11-12 a recalculation with the same policy, profile, preference and job versions changes nothing: a second SEEKER task leaves score, stamp and computedAt as they were")
  void sameStampIsSkipped() {
    JobSeekerId s = h.newSeeker();
    JobPostingId job = h.newJob();
    h.job(job, employer, Fixtures.job().scoring(80).build());
    h.seeker(s, Fixtures.centurion());
    h.settle();
    Match before = h.match(s, job);
    h.clock.advance(Duration.ofHours(3));

    h.tasks.enqueue(TaskType.SEEKER, s.value(), h.clock.instant());
    h.settle();

    Match after = h.match(s, job);
    assertThat(after.computedAt()).isEqualTo(before.computedAt());
    assertThat(after.computedWith()).isEqualTo(before.computedWith());
    assertThat(after.score()).isEqualTo(before.score());
  }

  @Test
  @DisplayName(
      "T-BC11-A01 AC-BC11-04 the match carries the breakdown of all six criteria and the insight; overall = round half up of the weighted mean of the SCORED criteria (78 here), fit GOOD (78 < 80)")
  void breakdownOfAllSixCriteria() {
    JobSeekerId s = h.newSeeker();
    JobPostingId job = h.newJob();
    h.job(
        job,
        employer,
        Fixtures.job()
            .required("S1")
            .preferred("S3")
            .education(Fixtures.MASTER)
            .minYears(4)
            .location(Fixtures.RAMALLAH_BIREH)
            .salary(3000, 4000)
            .build());
    h.seeker(
        s,
        Fixtures.seeker()
            .skills("S1", "S2")
            .education(Fixtures.BACHELOR)
            .years(5)
            .locations(Fixtures.RAMALLAH)
            .salary(3500, 5000)
            .build());
    h.settle();

    Match m = h.match(s, job);

    assertThat(m.score().breakdown().keySet())
        .containsExactlyInAnyOrder(MatchingCriterion.values());
    assertThat(m.score().breakdown().get(MatchingCriterion.SKILLS).score()).isEqualTo(67);
    assertThat(m.score().breakdown().get(MatchingCriterion.EDUCATION).score()).isEqualTo(50);
    assertThat(m.score().breakdown().get(MatchingCriterion.LOCATION).score()).isEqualTo(100);
    assertThat(m.score().breakdown().get(MatchingCriterion.EXPERIENCE).score()).isEqualTo(100);
    assertThat(m.score().breakdown().get(MatchingCriterion.SALARY).score()).isEqualTo(100);
    assertThat(m.score().breakdown().get(MatchingCriterion.TRAINING).status())
        .isEqualTo(CriterionStatus.NOT_APPLICABLE);
    assertThat(m.score().breakdown().get(MatchingCriterion.TRAINING).score()).isNull();
    assertThat(m.score().overall()).isEqualTo(78);
    assertThat(m.fitInsight().overallFit()).isEqualTo(OverallFit.GOOD);
    assertThat(m.fitInsight().strengths())
        .containsExactlyInAnyOrder(
            new InsightItem(MatchingCriterion.SKILLS, Fixtures.skill("S1"), null),
            new InsightItem(MatchingCriterion.LOCATION, null, null),
            new InsightItem(MatchingCriterion.EXPERIENCE, null, null),
            new InsightItem(MatchingCriterion.SALARY, null, null));
    assertThat(m.fitInsight().gaps())
        .containsExactly(new InsightItem(MatchingCriterion.EDUCATION, null, null));
  }

  @Test
  @DisplayName(
      "T-BC11-A01 AC-BC11-12 a criterion the seeker left empty is UNKNOWN, not 0: without a salary expectation SALARY is UNKNOWN with no score and no insight item, and the overall ignores it")
  void unknownCriteriaAreExcluded() {
    JobSeekerId s = h.newSeeker();
    JobPostingId job = h.newJob();
    h.job(job, employer, Fixtures.job().required("S1").salary(3000, 4000).minYears(3).build());
    h.seeker(s, Fixtures.seeker().skills("S1").build());
    h.settle();

    Match m = h.match(s, job);

    assertThat(m.score().breakdown().get(MatchingCriterion.SALARY).status())
        .isEqualTo(CriterionStatus.UNKNOWN);
    assertThat(m.score().breakdown().get(MatchingCriterion.SALARY).score()).isNull();
    assertThat(m.score().breakdown().get(MatchingCriterion.EXPERIENCE).status())
        .isEqualTo(CriterionStatus.UNKNOWN);
    assertThat(m.score().breakdown().get(MatchingCriterion.SKILLS).score()).isEqualTo(100);
    assertThat(m.score().overall()).isEqualTo(100);
    assertThat(m.fitInsight().strengths())
        .extracting(InsightItem::criterion)
        .doesNotContain(MatchingCriterion.SALARY);
    assertThat(m.fitInsight().gaps())
        .extracting(InsightItem::criterion)
        .doesNotContain(MatchingCriterion.SALARY);
  }

  @Test
  @DisplayName(
      "T-BC11-A01 AC-BC11-13 two otherwise identical jobs, one with a gender requirement, give identical scores and insight; the scoring input types have no gender component")
  void genderIsNotAScoringInput() {
    JobSeekerId s = h.newSeeker();
    JobPostingId plain = h.newJob();
    JobPostingId female = h.newJob();
    var common =
        Fixtures.job()
            .required("S1", "S2")
            .education(Fixtures.BACHELOR)
            .minYears(3)
            .location(Fixtures.RAMALLAH);
    h.job(plain, employer, common.build());
    h.job(female, employer, common.gender(GenderRequirement.FEMALE).build());
    h.seeker(
        s,
        Fixtures.seeker()
            .skills("S1")
            .education(Fixtures.DIPLOMA)
            .years(5)
            .locations(Fixtures.NABLUS)
            .build());
    h.settle();

    Match a = h.match(s, plain);
    Match b = h.match(s, female);

    assertThat(b.score()).isEqualTo(a.score());
    assertThat(b.fitInsight()).isEqualTo(a.fitInsight());
    for (Class<?> type : List.of(SeekerMatchingProfile.class, ScoringInput.class)) {
      assertThat(
              java.util.Arrays.stream(type.getRecordComponents())
                  .map(c -> c.getName().toLowerCase(java.util.Locale.ROOT)))
          .noneMatch(n -> n.contains("gender"));
    }
  }

  @Test
  @DisplayName(
      "T-BC11-A01 NFR-39 the log carries IDs and codes only: values of the profile, the preferences and the job never appear in any log line during projection and recalculation")
  void logsCarryNoProfileValues() {
    JobSeekerId s = h.newSeeker();
    JobPostingId job = h.newJob();
    try (LogCapture logs = new LogCapture()) {
      h.job(job, employer, Fixtures.job().required("S-SECRET-JOB").salary(7771, 7772).build());
      h.seeker(s, Fixtures.seeker().skills("S-SECRET-SKILL").salary(8881, 8882).build());
      h.preferences(s, MatchingHarness.preferredSalary(9991, 9992));
      h.settle();
      h.profiles.unavailable(true);
      h.deliver(ON_SEEKER_PROFILE, h.envelopes.envelope(new SeekerMatchingProfileUpdated(s, 99)));

      for (String line : logs.texts()) {
        assertThat(line)
            .doesNotContain(
                "S-SECRET-JOB", "S-SECRET-SKILL", "7771", "7772", "8881", "8882", "9991", "9992");
      }
    }
  }

  @Test
  @DisplayName(
      "T-BC11-A02 matches are keyed by the pair (seeker, job): a second job adds a match, a repeated #22 for a known job adds none")
  void matchesAreKeyedByThePair() {
    JobSeekerId s = h.newSeeker();
    JobPostingId a = h.newJob();
    JobPostingId b = h.newJob();
    h.job(a, employer, Fixtures.job().scoring(80).build());
    h.seeker(s, Fixtures.centurion());
    h.settle();
    assertThat(h.matches.count(s)).isEqualTo(1);

    h.job(b, employer, Fixtures.job().scoring(70).build());
    h.settle();
    h.republished(a, employer);
    h.settle();

    assertThat(h.matches.count(s)).isEqualTo(2);
    Map<JobPostingId, Integer> scores = h.percentages(s, a, b);
    assertThat(scores).containsEntry(a, 80).containsEntry(b, 70);
  }
}
