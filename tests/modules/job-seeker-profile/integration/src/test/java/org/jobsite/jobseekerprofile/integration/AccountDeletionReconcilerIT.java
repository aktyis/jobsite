package org.jobsite.jobseekerprofile.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.application.process.AccountDeletionReconciler;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.integration.support.AccountDeletionItSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Slice S8 — {@code AccountDeletionReconciler.run()} on PostgreSQL with the {@code MutableClock}
 * (the scheduler interval is 24 h, so only the test triggers it): an overdue process becomes
 * STALLED and re-publishes #8 into the outbox under the origin correlation with causation = the
 * original #8 eventId (Q-BC04-PL-04, Q-BC01-P02; T-SAGA-AccountDeletion-07, -08; AC-BC04-46).
 */
class AccountDeletionReconcilerIT extends AccountDeletionItSupport {

  @Autowired AccountDeletionReconciler reconciler;

  @Test
  @DisplayName(
      "T-SAGA-AccountDeletion-07 AC-BC04-35 AC-BC04-46 5 acks, clock at deadline + 1 min, reconciler run: STALLED, retry_count 1, last_retry_at = now; a new #8 outbox row with a new eventId, the original requestedAt, causation_id = original #8 event_id and the original correlation_id; a second run within 24 h adds nothing")
  void stalledRepublish() {
    JobSeekerId id = givenDeletionStarted(givenActiveSeeker());
    givenAcks(
        id,
        EnumSet.of(
            PurgeContext.CVA,
            PurgeContext.MR,
            PurgeContext.JD,
            PurgeContext.ACT,
            PurgeContext.DLS));
    List<Map<String, Object>> requested = outbox(id, "AccountDeletionRequested");
    assertThat(requested).hasSize(1);
    Map<String, Object> origin = requested.get(0);

    clock.advance(Duration.ofHours(72).plusMinutes(1));
    reconciler.run();

    Map<String, Object> process =
        jdbc.sql(
                "SELECT state, retry_count, last_retry_at, origin_event_id, origin_correlation_id"
                    + " FROM job_seeker_profile.account_deletion WHERE job_seeker_id = :id")
            .param("id", id.value())
            .query()
            .singleRow();
    assertThat(process.get("state")).isEqualTo("STALLED");
    assertThat(((Number) process.get("retry_count")).intValue()).isEqualTo(1);
    assertThat(((Timestamp) process.get("last_retry_at")).toInstant()).isEqualTo(clock.instant());
    assertThat(process.get("origin_event_id")).isEqualTo(origin.get("event_id"));
    assertThat(process.get("origin_correlation_id")).isEqualTo(origin.get("correlation_id"));

    List<Map<String, Object>> after = outbox(id, "AccountDeletionRequested");
    assertThat(after).hasSize(2);
    Map<String, Object> republished = after.get(1);
    assertThat(republished.get("event_id")).isNotEqualTo(origin.get("event_id"));
    assertThat(republished.get("causation_id")).isEqualTo(origin.get("event_id"));
    assertThat(republished.get("correlation_id")).isEqualTo(origin.get("correlation_id"));
    assertThat(republished.get("payload")).isEqualTo(origin.get("payload"));

    clock.advance(Duration.ofHours(2));
    reconciler.run();
    assertThat(outbox(id, "AccountDeletionRequested")).hasSize(2);
    assertThat(processState(id)).isEqualTo("STALLED");
  }
}
