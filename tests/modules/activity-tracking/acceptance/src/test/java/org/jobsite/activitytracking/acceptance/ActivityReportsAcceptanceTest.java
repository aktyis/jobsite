package org.jobsite.activitytracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.jobsite.activitytracking.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.jobsite.activitytracking.acceptance.support.ActivityTrackingHarness;
import org.jobsite.activitytracking.contracts.api.TopSearch;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.contracts.events.JobSaved;
import org.jobsite.jobdiscovery.contracts.events.JobSearched;
import org.jobsite.jobdiscovery.contracts.events.JobViewed;
import org.jobsite.jobdiscovery.contracts.events.SearchCriteriaPayload;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S7 — {@code ActivityReportReader} and {@code PurgeRunReader} (K-47 facades over the
 * QueryBus): counts per type and target, top normalised searches, argument checks before the bus
 * (CX-05 pattern). The SQL side of the same queries is covered by the integration tests.
 */
@Tag("BC-10")
class ActivityReportsAcceptanceTest {

  private final ActivityTrackingHarness h = new ActivityTrackingHarness();

  private final Instant from = ActivityTrackingHarness.T0.minus(Duration.ofDays(1));
  private final Instant to = ActivityTrackingHarness.T0.plus(Duration.ofDays(1));

  private static SearchCriteriaPayload search(String keywords) {
    return new SearchCriteriaPayload(
        keywords, null, null, null, null, null, null, null, null, null, null, null, null, null);
  }

  private void searches(String keywords, int times) {
    for (int i = 0; i < times; i++) {
      assertSuccess(h.deliver(new JobSearched(h.newSeeker(), null, search(keywords), 1)));
    }
  }

  @Test
  @DisplayName(
      "T-BC10-A11 AC-BC10-08 topSearches over 3 searches of \"nurse\" (typed Nurse, ' NURSE ', nurse) and 1 of \"driver\": [(nurse, 3), (driver, 1)]; a search before the period and a view are not counted")
  void topSearches() {
    searches("Nurse", 1);
    searches("  NURSE ", 1);
    searches("nurse", 1);
    searches("driver", 1);
    assertSuccess(
        h.deliverAt(
            from.minus(Duration.ofDays(30)),
            new JobSearched(h.newSeeker(), null, search("nurse"), 1)));
    h.clock.set(ActivityTrackingHarness.T0);
    assertSuccess(h.deliver(new JobViewed(h.newSeeker(), null, h.newJob())));

    List<TopSearch> top = h.reportReader.topSearches(from, to, 10);

    assertThat(top).containsExactly(new TopSearch("nurse", 3), new TopSearch("driver", 1));
  }

  @Test
  @DisplayName(
      "FR-46 topSearches orders by count descending then keyword ascending and honours the limit; guest searches count too; a search without keywords is not a query")
  void topSearchesOrderAndLimit() {
    searches("clerk", 1);
    searches("baker", 1);
    searches("nurse", 2);
    searches("driver", 1);
    assertSuccess(h.deliver(new JobSearched(null, h.newId(), search("baker"), 1)));
    assertSuccess(h.deliver(new JobSearched(h.newSeeker(), null, search(null), 1)));

    assertThat(h.reportReader.topSearches(from, to, 10))
        .extracting(TopSearch::normalizedQuery, TopSearch::count)
        .containsExactly(
            tuple("baker", 2L), tuple("nurse", 2L), tuple("clerk", 1L), tuple("driver", 1L));
    assertThat(h.reportReader.topSearches(from, to, 2))
        .extracting(TopSearch::normalizedQuery)
        .containsExactly("baker", "nurse");
  }

  @Test
  @DisplayName(
      "FR-46 G-XQ-35 countByType and countByTypeAndTarget: JOB_VIEWED of the period overall and for one posting (seeker and guest views count, another posting and another type do not)")
  void counts() {
    JobPostingId j = h.newJob();
    JobPostingId other = h.newJob();
    JobSeekerId s = h.newSeeker();
    assertSuccess(h.deliver(new JobViewed(s, null, j)));
    assertSuccess(h.deliver(new JobViewed(null, h.newId(), j)));
    assertSuccess(h.deliver(new JobViewed(s, null, other)));
    assertSuccess(h.deliver(new JobSaved(s, j)));
    assertSuccess(h.deliverAt(from.minus(Duration.ofDays(5)), new JobViewed(s, null, j)));

    assertThat(h.reportReader.countByType("JOB_VIEWED", from, to)).isEqualTo(3);
    assertThat(h.reportReader.countByType("JOB_SAVED", from, to)).isEqualTo(1);
    assertThat(h.reportReader.countByType("JOB_APPLIED", from, to)).isZero();
    assertThat(
            h.reportReader.countByTypeAndTarget(
                "JOB_VIEWED", "JOB_POSTING", j.value().toString(), from, to))
        .isEqualTo(2);
    assertThat(
            h.reportReader.countByTypeAndTarget(
                "JOB_SAVED", "JOB_POSTING", j.value().toString(), from, to))
        .isEqualTo(1);
    assertThat(
            h.reportReader.countByTypeAndTarget(
                "JOB_VIEWED", "JOB_POSTING", other.value().toString(), from, to))
        .isEqualTo(1);
  }

  @Test
  @DisplayName(
      "AC-BC10-08 PurgeRunReader.recentRuns: empty before any run; limit 500 accepted; 0 and 501 are rejected before the bus with IllegalArgumentException")
  void purgeRunReaderLimits() {
    assertThat(h.purgeRunReader.recentRuns(50)).isEmpty();
    assertThat(h.purgeRunReader.recentRuns(500)).isEmpty();

    assertThatThrownBy(() -> h.purgeRunReader.recentRuns(0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> h.purgeRunReader.recentRuns(-1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> h.purgeRunReader.recentRuns(501))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName(
      "CX-05 ACTIVITY_TRACKING_INVALID_PERIOD / INVALID_LIMIT / UNKNOWN_ACTIVITY_TYPE: from after to, a limit below 1, an unknown activityType or targetType name are rejected with IllegalArgumentException; from = to is a valid (empty) period")
  void invalidArguments() {
    assertThatThrownBy(() -> h.reportReader.countByType("JOB_VIEWED", to, from))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> h.reportReader.countByTypeAndTarget("JOB_VIEWED", "JOB_POSTING", "x", to, from))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> h.reportReader.topSearches(to, from, 10))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> h.reportReader.topSearches(from, to, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> h.reportReader.countByType("NOT_A_TYPE", from, to))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> h.reportReader.countByTypeAndTarget("NOT_A_TYPE", "JOB_POSTING", "x", from, to))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> h.reportReader.countByTypeAndTarget("JOB_VIEWED", "NOT_A_TARGET", "x", from, to))
        .isInstanceOf(IllegalArgumentException.class);

    assertThat(h.reportReader.countByType("JOB_VIEWED", from, from)).isZero();
    assertThat(h.reportReader.topSearches(from, from, 1)).isEmpty();
  }
}
