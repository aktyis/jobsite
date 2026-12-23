package org.jobsite.activitytracking.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.time.Instant;
import java.util.UUID;
import org.jobsite.activitytracking.integration.support.ActivityTrackingIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S5 — T-BC10-I07: {@code ActivityPartitionMaintainer} creates the next months' partitions
 * (jobsite.activity.partitions-ahead = 2) idempotently, and skips a month whose range the default
 * partition already holds rows for (Q-BC10-P14). "Now" is the context's MutableClock, moved years
 * ahead so no other test's rows are in the way.
 */
class PartitionMaintainerIT extends ActivityTrackingIntegrationTest {

  private Instant original;

  @BeforeEach
  void remember() {
    original = clock.instant();
  }

  @AfterEach
  void restore() {
    clock.set(original);
  }

  private long partitions() {
    return count(
        "SELECT count(*) FROM pg_inherits WHERE inhparent ="
            + " 'activity_tracking.activity_record'::regclass");
  }

  private void remove(UUID... ids) {
    for (UUID id : ids) {
      jdbc.sql("DELETE FROM activity_tracking.activity_record WHERE id = :id")
          .param("id", id)
          .update();
    }
  }

  @Test
  @DisplayName(
      "T-BC10-I07 on 2035-01-20 the maintainer creates the partitions of February and March 2035; a second run changes nothing and does not fail; rows of both months land in their own partitions, not in the default one")
  void createsNextMonthsIdempotently() {
    clock.set(utc(2035, 1, 20));
    long before = partitions();

    maintainer.runOnce();
    long afterFirst = partitions();
    assertThatCode(maintainer::runOnce).doesNotThrowAnyException();

    assertThat(afterFirst).isGreaterThanOrEqualTo(before + 2);
    assertThat(partitions()).isEqualTo(afterFirst);
    UUID february = insertRecord("JOB_VIEWED", utc(2035, 2, 15));
    UUID march = insertRecord("JOB_VIEWED", utc(2035, 3, 15));
    UUID april = insertRecord("JOB_VIEWED", utc(2035, 4, 15));
    assertThat(partitionOf(february)).isNotEqualTo("activity_record_default");
    assertThat(partitionOf(march)).isNotEqualTo("activity_record_default");
    assertThat(partitionOf(february)).isNotEqualTo(partitionOf(march));
    assertThat(partitionOf(april)).as("not created yet").isEqualTo("activity_record_default");
    remove(february, march, april);
  }

  @Test
  @DisplayName(
      "T-BC10-I07 Q-BC10-P14 the default partition already holds a row of June 2037: on 2037-05-20 the run does not fail, skips June (it cannot be attached) and still creates July; the June row stays in the default partition")
  void skipsAMonthBlockedByTheDefaultPartition() {
    UUID blocking = insertRecord("JOB_VIEWED", utc(2037, 6, 15));
    clock.set(utc(2037, 5, 20));

    assertThatCode(maintainer::runOnce).doesNotThrowAnyException();

    UUID july = insertRecord("JOB_VIEWED", utc(2037, 7, 15));
    assertThat(partitionOf(july)).isNotEqualTo("activity_record_default");
    assertThat(partitionOf(blocking)).isEqualTo("activity_record_default");
    remove(blocking, july);
  }
}
