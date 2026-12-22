package org.jobsite.activitytracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.jobsite.activitytracking.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jobsite.activitytracking.acceptance.support.ActivityTrackingHarness;
import org.jobsite.activitytracking.application.ActivityTrackingSettings;
import org.jobsite.activitytracking.contracts.api.PurgeRunView;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.PurgeRun;
import org.jobsite.activitytracking.domain.model.PurgeRunStatus;
import org.jobsite.activitytracking.domain.policy.RetentionPolicy;
import org.jobsite.activitytracking.domain.policy.SignalWeightingPolicy;
import org.jobsite.applicationtracking.contracts.events.CandidateHired;
import org.jobsite.applicationtracking.contracts.events.JobApplied;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.contracts.events.JobViewed;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.jobsite.matching.contracts.events.CandidateSearchPerformed;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S5 — the retention purge {@code RetentionPurgeProcess.run(asOf)} (Q-BC10-P05): per-type
 * cut-off (INV-BC10-07), business records never purged, a logged run (INV-BC10-08), batches that
 * commit one by one (T-BC10-A10). Old records are seeded by delivering events with the shared clock
 * set back (no domain object is built by a test).
 */
@Tag("BC-10")
class RetentionPurgeAcceptanceTest {

  /** "now" of the purge (T-BC10-A09: fixed clock 2027-12-01). */
  private static final Instant AS_OF = ActivityTrackingHarness.T0;

  private final ActivityTrackingHarness h = new ActivityTrackingHarness();

  private final JobSeekerId s = h.newSeeker();
  private final EmployerId e = h.newEmployer();
  private final JobPostingId j = h.newJob();

  private static Instant daysBefore(long days) {
    return AS_OF.minus(Duration.ofDays(days));
  }

  private void view(Instant at) {
    assertSuccess(h.deliverAt(at, new JobViewed(s, null, j)));
  }

  private PurgeRunView runPurge() {
    h.clock.set(AS_OF);
    return assertSuccess(h.retention.run(AS_OF));
  }

  @Test
  @DisplayName(
      "T-BC10-A09 AC-BC10-07 AC-BC10-08 INV-BC10-07 INV-BC10-08 clock 2027-12-01; JOB_VIEWED 400 d old and 10 d old, JOB_APPLIED 400 d old, CANDIDATE_SEARCHED 400 d old: the old view and the old search are deleted, the recent view and the application kept; one COMPLETED run {JOB_VIEWED: 1, CANDIDATE_SEARCHED: 1}, total 2, started at the clock, finished")
  void purgeDeletesExpiredNonBusiness() {
    view(daysBefore(400));
    view(daysBefore(10));
    assertSuccess(h.deliverAt(daysBefore(400), new JobApplied(h.newId(), s, j, e)));
    assertSuccess(
        h.deliverAt(
            daysBefore(400), new CandidateSearchPerformed(e, h.newAccount(), j, List.of("S1"), 4)));
    assertThat(h.records.size()).isEqualTo(4);

    PurgeRunView run = runPurge();

    assertThat(h.records.ofType(ActivityType.JOB_VIEWED)).hasSize(1);
    assertThat(h.only(ActivityType.JOB_VIEWED).occurredAt()).isEqualTo(daysBefore(10));
    assertThat(h.records.ofType(ActivityType.JOB_APPLIED)).hasSize(1);
    assertThat(h.records.ofType(ActivityType.CANDIDATE_SEARCHED)).isEmpty();
    assertThat(run.status()).isEqualTo("COMPLETED");
    assertThat(run.deletedCounts())
        .containsExactlyInAnyOrderEntriesOf(Map.of("JOB_VIEWED", 1L, "CANDIDATE_SEARCHED", 1L));
    assertThat(run.totalDeleted()).isEqualTo(2);
    assertThat(run.startedAt()).isEqualTo(AS_OF);
    assertThat(run.finishedAt()).isNotNull().isAfterOrEqualTo(run.startedAt());
    assertThat(h.purgeRuns.all()).hasSize(1);
    assertThat(h.purgeRuns.all().get(0).status()).isEqualTo(PurgeRunStatus.COMPLETED);
    assertThat(h.purgeRunReader.recentRuns(10)).containsExactly(run);
  }

  @Test
  @DisplayName(
      "INV-BC10-07 the cut-off is strict: a record exactly 365 days old is kept, one second older is deleted; the retention is a duration of days, not a calendar period")
  void cutOffIsStrict() {
    view(AS_OF.minus(Duration.ofDays(365)));
    view(AS_OF.minus(Duration.ofDays(365)).minusSeconds(1));

    PurgeRunView run = runPurge();

    assertThat(h.records.ofType(ActivityType.JOB_VIEWED)).hasSize(1);
    assertThat(h.only(ActivityType.JOB_VIEWED).occurredAt())
        .isEqualTo(AS_OF.minus(Duration.ofDays(365)));
    assertThat(run.deletedCounts()).containsEntry("JOB_VIEWED", 1L);
  }

  @Test
  @DisplayName(
      "AC-BC10-07 INV-BC10-06 business records are never purged: JOB_PUBLISHED, MATCH_GENERATED, JOB_APPLIED and CANDIDATE_HIRED, each 1000 days old, survive a run; the run is COMPLETED with nothing deleted")
  void businessRecordsAreKept() {
    Instant old = daysBefore(1000);
    assertSuccess(
        h.deliverAt(
            old,
            new JobPublished(
                j, e, PostingSourceType.EMPLOYER, old, java.time.LocalDate.parse("2024-12-31"))));
    assertSuccess(h.deliverAt(old, new MatchGenerated("m-1", s, j, 70)));
    assertSuccess(h.deliverAt(old, new JobApplied(h.newId(), s, j, e)));
    assertSuccess(h.deliverAt(old, new CandidateHired(h.newId(), s, j, old)));

    PurgeRunView run = runPurge();

    assertThat(h.records.size()).isEqualTo(4);
    assertThat(run.status()).isEqualTo("COMPLETED");
    assertThat(run.deletedCounts().values()).allMatch(n -> n == 0L);
    assertThat(run.totalDeleted()).isZero();
  }

  @Test
  @DisplayName(
      "U13 INV-BC10-07 per-type override jobsite.activity.retention.JOB_VIEWED = P90D: a 100-day-old JOB_VIEWED is deleted, a 100-day-old CANDIDATE_SEARCHED (default 365 days) is kept")
  void perTypeOverride() {
    ActivityTrackingHarness custom =
        new ActivityTrackingHarness(
            new ActivityTrackingSettings(
                SignalWeightingPolicy.defaults(),
                RetentionPolicy.of(
                    Duration.ofDays(365), Map.of(ActivityType.JOB_VIEWED, Duration.parse("P90D"))),
                ActivityTrackingSettings.defaults().purgeBatchSize()));
    assertSuccess(custom.deliverAt(daysBefore(100), new JobViewed(s, null, j)));
    assertSuccess(
        custom.deliverAt(
            daysBefore(100),
            new CandidateSearchPerformed(e, custom.newAccount(), j, List.of(), 1)));
    custom.clock.set(AS_OF);

    PurgeRunView run = assertSuccess(custom.retention.run(AS_OF));

    assertThat(custom.records.ofType(ActivityType.JOB_VIEWED)).isEmpty();
    assertThat(custom.records.ofType(ActivityType.CANDIDATE_SEARCHED)).hasSize(1);
    assertThat(run.deletedCounts()).containsEntry("JOB_VIEWED", 1L);
  }

  @Test
  @DisplayName(
      "AC-BC10-08 a run with nothing to delete is still logged: COMPLETED, empty counts, total 0; a second run over the same data deletes nothing more; the log keeps both, newest first")
  void emptyAndRepeatedRuns() {
    view(daysBefore(400));
    PurgeRunView first = runPurge();
    h.clock.advance(Duration.ofDays(1));

    PurgeRunView second = assertSuccess(h.retention.run(AS_OF.plus(Duration.ofDays(1))));

    assertThat(first.totalDeleted()).isEqualTo(1);
    assertThat(second.status()).isEqualTo("COMPLETED");
    assertThat(second.totalDeleted()).isZero();
    assertThat(second.runId()).isNotEqualTo(first.runId());
    assertThat(h.purgeRunReader.recentRuns(10)).containsExactly(second, first);
    assertThat(h.purgeRunReader.recentRuns(1)).containsExactly(second);
  }

  @Test
  @DisplayName(
      "Q-BC10-P05 batch size 2: 5 expired JOB_VIEWED are deleted in batches of 2, 4 expired ones too (the last full batch is followed by an empty one); one COMPLETED run counts them all")
  void batches() {
    ActivityTrackingHarness batched = batched(2);
    for (int i = 0; i < 5; i++) {
      assertSuccess(batched.deliverAt(daysBefore(400 + i), new JobViewed(s, null, j)));
    }
    batched.clock.set(AS_OF);

    PurgeRunView five = assertSuccess(batched.retention.run(AS_OF));

    assertThat(batched.records.size()).isZero();
    assertThat(five.deletedCounts()).containsEntry("JOB_VIEWED", 5L);
    assertThat(five.totalDeleted()).isEqualTo(5);

    for (int i = 0; i < 4; i++) {
      assertSuccess(batched.deliverAt(daysBefore(400 + i), new JobViewed(s, null, j)));
    }
    batched.clock.set(AS_OF.plus(Duration.ofDays(1)));

    PurgeRunView four = assertSuccess(batched.retention.run(batched.clock.instant()));

    assertThat(batched.records.size()).isZero();
    assertThat(four.deletedCounts()).containsEntry("JOB_VIEWED", 4L);
    assertThat(four.status()).isEqualTo("COMPLETED");
  }

  @Test
  @DisplayName(
      "T-BC10-A10 Saga Catalog 'Activity retention' batch size 2, 5 expired JOB_VIEWED, the database fails on the third batch: the run is stored FAILED with a non-empty error (at most 1000 characters) and a finish time, the first two batches stay committed (1 record left), nothing is thrown to the scheduler; the next daily run retries, deletes the rest and is COMPLETED")
  void failureKeepsEarlierBatchesAndNextRunRetries() {
    ActivityTrackingHarness batched = batched(2);
    for (int i = 0; i < 5; i++) {
      assertSuccess(batched.deliverAt(daysBefore(400 + i), new JobViewed(s, null, j)));
    }
    batched.clock.set(AS_OF);
    batched.records.failDeleteExpired(ActivityType.JOB_VIEWED, 3);

    assertThatCode(() -> batched.retention.run(AS_OF)).doesNotThrowAnyException();

    assertThat(batched.records.ofType(ActivityType.JOB_VIEWED)).hasSize(1);
    assertThat(batched.purgeRuns.all()).hasSize(1);
    PurgeRun failed = batched.purgeRuns.all().get(0);
    assertThat(failed.status()).isEqualTo(PurgeRunStatus.FAILED);
    assertThat(failed.error()).isNotBlank().hasSizeLessThanOrEqualTo(1000);
    assertThat(failed.finishedAt()).isNotNull();
    assertThat(batched.purgeRunReader.recentRuns(5))
        .extracting(PurgeRunView::status)
        .containsExactly("FAILED");

    batched.records.healDeleteExpired();
    batched.clock.set(AS_OF.plus(Duration.ofDays(1)));
    PurgeRunView retry = assertSuccess(batched.retention.run(batched.clock.instant()));

    assertThat(batched.records.ofType(ActivityType.JOB_VIEWED)).isEmpty();
    assertThat(retry.status()).isEqualTo("COMPLETED");
    assertThat(retry.deletedCounts()).containsEntry("JOB_VIEWED", 1L);
    assertThat(batched.purgeRunReader.recentRuns(5))
        .extracting(PurgeRunView::status)
        .containsExactly("COMPLETED", "FAILED");
  }

  private static ActivityTrackingHarness batched(int size) {
    return new ActivityTrackingHarness(
        new ActivityTrackingSettings(
            SignalWeightingPolicy.defaults(), RetentionPolicy.defaults(), size));
  }
}
