package org.jobsite.activitytracking.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jobsite.activitytracking.integration.support.ActivityTrackingIntegrationTest;
import org.jobsite.applicationtracking.contracts.events.JobApplied;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.jobdiscovery.contracts.events.JobViewed;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.BehaviorConsentChanged;
import org.jobsite.matching.contracts.events.CandidateAddedToTalentPool;
import org.jobsite.matching.contracts.events.CandidateSearchPerformed;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S6 (SAGA) — T-BC10-I05: the seeker purge on the real database, across partitions, and its
 * atomicity with the #46 outbox row (INV-BC10-03, INV-BC10-10, INV-BC10-12).
 */
class SeekerPurgeIT extends ActivityTrackingIntegrationTest {

  private final EmployerId employer = new EmployerId(newId());
  private final JobPostingId job = new JobPostingId(newId());

  private long involving(JobSeekerId s) {
    return count(
        "SELECT count(*) FROM activity_tracking.activity_record WHERE actor_id = ? OR"
            + " subject_seeker_id = ?",
        s.value(),
        s.value());
  }

  private void seed(JobSeekerId s) {
    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelope(new BehaviorConsentChanged(s, true, Instant.now())),
        CONSENT_HANDLER);
    // three views in three different partitions: this month, next month, default (old)
    deliverAndWait(
        JOB_DISCOVERY, envelopeAt(Instant.now(), new JobViewed(s, null, job)), VIEWED_HANDLER);
    deliverAndWait(
        JOB_DISCOVERY,
        envelopeAt(midMonth(Instant.now(), 1), new JobViewed(s, null, job)),
        VIEWED_HANDLER);
    deliverAndWait(
        JOB_DISCOVERY, envelopeAt(utc(2020, 3, 3), new JobViewed(s, null, job)), VIEWED_HANDLER);
    // business records: actor (applied) and subject (match)
    deliverAndWait(
        APPLICATION_TRACKING,
        envelopeAt(utc(2020, 3, 4), new JobApplied(newId(), s, job, employer)),
        APPLIED_HANDLER);
    deliverAndWait(
        MATCHING,
        envelopeAt(Instant.now(), new MatchGenerated("m-" + s, s, job, 88)),
        MATCH_HANDLER);
    // non-business record as subject
    deliverAndWait(
        MATCHING,
        envelopeAt(Instant.now(), new CandidateAddedToTalentPool(newId(), employer, s)),
        POOL_HANDLER);
  }

  @Test
  @DisplayName(
      "T-BC10-I05 AC-BC10-09 INV-BC10-03 #8 through the inbox: S's non-business rows are deleted in every partition (current, next month, default), the 2 business rows are anonymised in place (actor_id and subject_seeker_id null, anonymized = true, type, time and job target kept), the consent row is deleted, the tombstone is written, and one outbox row SeekerDataPurged (aggregate_type JobSeeker, aggregate_id S, causation = the #8 eventId) with payload context \"ACT\" is committed with it")
  void purgeAcrossPartitions() throws Exception {
    JobSeekerId s = new JobSeekerId(newId());
    JobSeekerId other = new JobSeekerId(newId());
    seed(s);
    deliverAndWait(
        JOB_DISCOVERY, envelopeAt(Instant.now(), new JobViewed(other, null, job)), VIEWED_HANDLER);
    EventEnvelope<CandidateSearchPerformed> search =
        envelope(
            new CandidateSearchPerformed(
                employer, new UserAccountId(newId()), job, List.of("S1"), 3));
    deliverAndWait(MATCHING, search, "activity-tracking.OnCandidateSearchPerformed");
    assertThat(involving(s)).isEqualTo(6);
    EventEnvelope<AccountDeletionRequested> request =
        envelope(new AccountDeletionRequested(s, Instant.now()));

    deliverAndWait(JOB_SEEKER_PROFILE, request, DELETION_HANDLER);

    assertThat(involving(s)).isZero();
    assertThat(
            count(
                "SELECT count(*) FROM activity_tracking.activity_record WHERE anonymized AND"
                    + " activity_type IN ('JOB_APPLIED', 'MATCH_GENERATED') AND actor_id IS NULL"
                    + " AND subject_seeker_id IS NULL AND target_type = 'JOB_POSTING' AND target_id"
                    + " = ?",
                job.value().toString()))
        .as("two anonymised business rows keep type and job target")
        .isEqualTo(2);
    assertThat(
            count(
                "SELECT count(*) FROM activity_tracking.activity_record WHERE activity_type ="
                    + " 'JOB_APPLIED' AND occurred_at = ? AND target_id = ?",
                java.sql.Timestamp.from(utc(2020, 3, 4)),
                job.value().toString()))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM activity_tracking.activity_record WHERE actor_id = ?",
                other.value()))
        .as("another seeker's rows stay")
        .isOne();
    assertThat(recordsOfSource(search)).as("INV-BC10-12").isOne();
    assertThat(
            count(
                "SELECT count(*) FROM activity_tracking.seeker_consent WHERE job_seeker_id = ?",
                s.value()))
        .isZero();
    assertThat(
            count(
                "SELECT count(*) FROM activity_tracking.purged_seeker WHERE job_seeker_id = ?",
                s.value()))
        .isOne();

    Map<String, Object> outbox =
        jdbc.sql(
                "SELECT aggregate_type, causation_id, event_version FROM"
                    + " activity_tracking.outbox WHERE event_type = 'SeekerDataPurged' AND"
                    + " aggregate_id = :a")
            .param("a", s.toString())
            .query()
            .singleRow();
    assertThat(outbox.get("aggregate_type")).isEqualTo("JobSeeker");
    assertThat(outbox.get("causation_id")).isEqualTo(request.eventId());
    assertThat(((Number) outbox.get("event_version")).intValue()).isEqualTo(1);
    JsonNode payload = latestOutboxPayload("SeekerDataPurged", s.toString());
    assertThat(payload.path("context").asText()).isEqualTo("ACT");
    assertThat(payload.path("jobSeekerId").asText()).isEqualTo(s.toString());
    assertThat(payload.path("purgedAt").asText()).isNotBlank();
  }

  @Test
  @DisplayName(
      "T-BC10-I05 INV-BC10-03 the purge and the #46 outbox row are one transaction: with the outbox insert forced to fail, none of the deletes, the anonymisation, the consent delete or the tombstone is committed and the inbox row is retried")
  void purgeIsAtomic() {
    JobSeekerId s = new JobSeekerId(newId());
    seed(s);
    long before = involving(s);
    EventEnvelope<AccountDeletionRequested> request =
        envelope(new AccountDeletionRequested(s, Instant.now()));
    Runnable drop = failOutboxInsert("SeekerDataPurged", s.toString());
    try {
      deliver(JOB_SEEKER_PROFILE, request);
      await(Duration.ofSeconds(30))
          .until(() -> {
            Map<String, Object> row = inboxRow(request, DELETION_HANDLER);
            return row != null && ((Number) row.get("attempts")).intValue() >= 1;
          });

      assertThat(involving(s)).isEqualTo(before);
      assertThat(
              count(
                  "SELECT count(*) FROM activity_tracking.seeker_consent WHERE job_seeker_id = ?",
                  s.value()))
          .isOne();
      assertThat(
              count(
                  "SELECT count(*) FROM activity_tracking.purged_seeker WHERE job_seeker_id = ?",
                  s.value()))
          .isZero();
      assertThat(
              count(
                  "SELECT count(*) FROM activity_tracking.activity_record WHERE anonymized AND"
                      + " target_id = ?",
                  job.value().toString()))
          .isZero();
      assertThat(inboxStatus(request, DELETION_HANDLER)).isNotEqualTo("PROCESSED");
    } finally {
      drop.run();
    }
  }

  @Test
  @DisplayName(
      "T-BC10-A07 T-SAGA-AccountDeletion-16 a second #8 for the same seeker (new eventId) and a #8 for a seeker this module never saw: both PROCESSED, one tombstone each, one more SeekerDataPurged outbox row for the repeated seeker; no activity row changes")
  void repeatedAndUnknownSeekers() {
    JobSeekerId s = new JobSeekerId(newId());
    JobSeekerId unknown = new JobSeekerId(newId());
    seed(s);
    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelope(new AccountDeletionRequested(s, Instant.now())),
        DELETION_HANDLER);
    long rows = count("SELECT count(*) FROM activity_tracking.activity_record");

    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelope(new AccountDeletionRequested(s, Instant.now())),
        DELETION_HANDLER);
    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelope(new AccountDeletionRequested(unknown, Instant.now())),
        DELETION_HANDLER);

    assertThat(count("SELECT count(*) FROM activity_tracking.activity_record")).isEqualTo(rows);
    assertThat(
            count(
                "SELECT count(*) FROM activity_tracking.outbox WHERE event_type ="
                    + " 'SeekerDataPurged' AND aggregate_id = ?",
                s.toString()))
        .isEqualTo(2);
    assertThat(
            count(
                "SELECT count(*) FROM activity_tracking.outbox WHERE event_type ="
                    + " 'SeekerDataPurged' AND aggregate_id = ?",
                unknown.toString()))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM activity_tracking.purged_seeker WHERE job_seeker_id IN (?,"
                    + " ?)",
                s.value(),
                unknown.value()))
        .isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC10-A08 INV-BC10-10 after the purge a late JobViewed and a late #47 of S are handled (PROCESSED) and dropped: no activity row, no consent row, no signal")
  void lateEventsAreDropped() {
    JobSeekerId s = new JobSeekerId(newId());
    seed(s);
    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelope(new AccountDeletionRequested(s, Instant.now())),
        DELETION_HANDLER);
    EventEnvelope<JobViewed> lateView = envelope(new JobViewed(s, null, job));
    EventEnvelope<BehaviorConsentChanged> lateConsent =
        envelope(new BehaviorConsentChanged(s, true, Instant.now().plusSeconds(5)));

    deliverAndWait(JOB_DISCOVERY, lateView, VIEWED_HANDLER);
    deliverAndWait(JOB_SEEKER_PROFILE, lateConsent, CONSENT_HANDLER);

    assertThat(recordsOfSource(lateView)).isZero();
    assertThat(
            count(
                "SELECT count(*) FROM activity_tracking.seeker_consent WHERE job_seeker_id = ?",
                s.value()))
        .isZero();
    assertThat(signalsOf(s.value())).isZero();
  }
}
