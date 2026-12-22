package org.jobsite.matching.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.activitytracking.contracts.events.BehaviorSignalRecorded;
import org.jobsite.applicationtracking.contracts.events.JobApplied;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.cvjobanalysis.contracts.events.SeekerMatchingProfileUpdated;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.BehaviorConsentChanged;
import org.jobsite.jobseekerprofile.contracts.events.JobPreferencesChanged;
import org.jobsite.jobseekerprofile.contracts.events.PreferencesPayload;
import org.jobsite.matching.application.command.AddCandidateToTalentPool;
import org.jobsite.matching.application.command.MarkRecommendationViewed;
import org.jobsite.matching.application.command.RemoveFromShortlist;
import org.jobsite.matching.integration.support.MatchingIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The seeker purge on the real database: T-BC11-I08, I18 (INV-BC11-30, INV-BC11-36,
 * P3-BC11-DEFAULTS P07, P3-OUTBOX-PII).
 *
 * <p>I08 as worded in the package ("no row with the seeker id in any matching table") cannot hold
 * literally: the #8 inbox row, the #46 outbox row and the tombstone legitimately carry the seeker
 * id. It is scoped to the business tables (every table of the schema but {@code purged_seeker},
 * {@code inbox}, {@code outbox}) plus the P07 rule for the inbox rows of #37 and #6.
 */
class SeekerPurgeIT extends MatchingIntegrationTest {

  private static final String ON_CONSENT = "matching.OnBehaviorConsentChanged";
  private static final String ON_APPLIED = "matching.OnJobApplied";

  private final EmployerId employer = newEmployer();

  private void deliverWait(
      EventEnvelope<?> envelope,
      String handler,
      org.jobsite.buildingblocks.application.ModuleId source) {
    deliverAndWait(source, envelope, handler);
  }

  private long seededInboxRows;

  private void insertInboxRow(
      JobSeekerId seeker,
      String type,
      String handler,
      String source,
      String status,
      boolean future) {
    jdbc.sql(
            "INSERT INTO matching.inbox (event_id, handler_name, source_module, source_position,"
                + " event_type, event_version, aggregate_type, aggregate_id, occurred_at,"
                + " correlation_id, payload, status, attempts, next_attempt_at, received_at,"
                + " processed_at) VALUES (?, ?, ?, ?, ?, 1, 'JobSeeker', ?, now(), ?,"
                + " CAST(? AS jsonb), ?, 0, ?, now(), ?)")
        .param(1, UUID.randomUUID())
        .param(2, handler)
        .param(3, source)
        .param(4, 9_000_000_000L + seededInboxRows++)
        .param(5, type)
        .param(6, seeker.value().toString())
        .param(7, UUID.randomUUID())
        .param(8, "{\"jobSeekerId\":\"" + seeker.value() + "\"}")
        .param(9, status)
        .param(10, future ? Timestamp.from(Instant.now().plus(Duration.ofDays(3650))) : null)
        .param(11, "RECEIVED".equals(status) ? null : Timestamp.from(Instant.now()))
        .update();
  }

  private void givenSeekerData(
      JobSeekerId seeker, JobPostingId j1, JobPostingId j2, UserAccountId owner) {
    seedJob(j1, employer, 1);
    seedJob(j2, employer, 1);
    seedSeeker(seeker, 100);
    settle();
    deliverWait(
        envelope(new BehaviorConsentChanged(seeker, true, Instant.now())),
        ON_CONSENT,
        JOB_SEEKER_PROFILE);
    deliverWait(
        envelope(new BehaviorSignalRecorded(seeker, "SAVED", j1, 2.0, Instant.now())),
        ON_SIGNAL,
        ACTIVITY_TRACKING);
    deliverWait(
        envelope(new JobApplied(UUID.randomUUID(), seeker, j1, employer)),
        ON_APPLIED,
        APPLICATION_TRACKING);
    deliverWait(
        envelope(
            new JobPreferencesChanged(
                seeker, new PreferencesPayload(List.of(), List.of(), List.of(), null, List.of()))),
        ON_PREFERENCES,
        JOB_SEEKER_PROFILE);
    settle();
    assertSuccess(commands.send(new MarkRecommendationViewed(seekerActor(seeker), j1)));
    assertSuccess(commands.send(new RemoveFromShortlist(ownerActor(owner), j2, seeker)));
    assertSuccess(commands.send(new AddCandidateToTalentPool(ownerActor(owner), seeker)));
  }

  @Test
  @DisplayName(
      "T-BC11-I08 #8 through the inbox: no business table holds a uuid equal to the seeker id any more, no inbox row of #37 or #6 about the seeker survives in any status (RECEIVED with a far-future retry, PROCESSED, REJECTED, DEAD), the tombstone and exactly one #46 outbox row (context MR) are committed, and a bystander keeps its rows")
  void purgeLeavesNoRowOfTheSeeker() throws Exception {
    JobSeekerId seeker = newSeeker();
    JobSeekerId bystander = newSeeker();
    JobPostingId j1 = newJob();
    JobPostingId j2 = newJob();
    UserAccountId owner = member(employer, "OWNER");
    givenSeekerData(seeker, j1, j2, owner);
    seedSeeker(bystander, 100);
    settle();
    insertInboxRow(
        seeker, "BehaviorSignalRecorded", ON_SIGNAL, "activity-tracking", "RECEIVED", true);
    insertInboxRow(
        seeker, "BehaviorSignalRecorded", ON_SIGNAL, "activity-tracking", "PROCESSED", false);
    insertInboxRow(
        seeker, "BehaviorSignalRecorded", ON_SIGNAL, "activity-tracking", "REJECTED", false);
    insertInboxRow(seeker, "BehaviorSignalRecorded", ON_SIGNAL, "activity-tracking", "DEAD", false);
    insertInboxRow(
        seeker, "JobPreferencesChanged", ON_PREFERENCES, "job-seeker-profile", "RECEIVED", true);
    insertInboxRow(
        seeker, "JobPreferencesChanged", ON_PREFERENCES, "job-seeker-profile", "PROCESSED", false);
    insertInboxRow(
        seeker, "JobPreferencesChanged", ON_PREFERENCES, "job-seeker-profile", "REJECTED", false);
    insertInboxRow(
        seeker, "JobPreferencesChanged", ON_PREFERENCES, "job-seeker-profile", "DEAD", false);
    assertThat(count("SELECT count(*) FROM matching.match WHERE job_seeker_id = ?", seeker.value()))
        .isEqualTo(2);
    assertThat(
            count(
                "SELECT count(*) FROM matching.behavior_signal WHERE job_seeker_id = ?",
                seeker.value()))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM matching.match_outcome WHERE job_seeker_id = ?",
                seeker.value()))
        .isOne();
    EventEnvelope<AccountDeletionRequested> request =
        envelope(new AccountDeletionRequested(seeker, Instant.now()));

    deliverAndWait(JOB_SEEKER_PROFILE, request, ON_DELETION);

    List<Map<String, Object>> uuidColumns =
        jdbc.sql(
                "SELECT table_name, column_name FROM information_schema.columns WHERE"
                    + " table_schema = 'matching' AND data_type = 'uuid' AND table_name NOT IN"
                    + " ('purged_seeker', 'inbox', 'outbox') AND table_name IN (SELECT table_name"
                    + " FROM information_schema.tables WHERE table_schema = 'matching' AND"
                    + " table_type = 'BASE TABLE')")
            .query()
            .listOfRows();
    assertThat(uuidColumns).as("the scan covers the business tables").hasSizeGreaterThan(15);
    for (Map<String, Object> c : uuidColumns) {
      String sql =
          "SELECT count(*) FROM matching.\""
              + c.get("table_name")
              + "\" WHERE \""
              + c.get("column_name")
              + "\" = ?";
      assertThat(count(sql, seeker.value()))
          .as("%s.%s", c.get("table_name"), c.get("column_name"))
          .isZero();
    }
    assertThat(
            count(
                "SELECT count(*) FROM matching.inbox WHERE aggregate_id = ? AND event_type IN"
                    + " ('BehaviorSignalRecorded', 'JobPreferencesChanged')",
                seeker.value().toString()))
        .as("P07: #37 and #6 inbox rows of the seeker in any status")
        .isZero();
    assertThat(
            count(
                "SELECT count(*) FROM matching.purged_seeker WHERE job_seeker_id = ?",
                seeker.value()))
        .isOne();
    assertThat(outboxCount("SeekerDataPurged", seeker.value().toString())).isOne();
    assertThat(
            latestOutboxPayload("SeekerDataPurged", seeker.value().toString())
                .path("context")
                .asText())
        .isEqualTo("MR");
    assertThat(
            count("SELECT count(*) FROM matching.match WHERE job_seeker_id = ?", bystander.value()))
        .isEqualTo(2);
    assertThat(
            count(
                "SELECT count(*) FROM matching.seeker_matching_view WHERE job_seeker_id = ?",
                bystander.value()))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC11-I08 the purge, the tombstone and the #46 outbox row are one transaction: while the outbox insert fails nothing is deleted and no tombstone exists, and once it works again the retry purges")
  void purgeAndAckAreAtomic() {
    JobSeekerId seeker = newSeeker();
    JobPostingId j1 = newJob();
    JobPostingId j2 = newJob();
    UserAccountId owner = member(employer, "OWNER");
    givenSeekerData(seeker, j1, j2, owner);
    EventEnvelope<AccountDeletionRequested> request =
        envelope(new AccountDeletionRequested(seeker, Instant.now()));
    Runnable cleanup = failOutboxInsert("SeekerDataPurged", seeker.value().toString());
    try {
      deliver(JOB_SEEKER_PROFILE, request);
      await(Duration.ofSeconds(20))
          .until(() -> {
            var row = inboxRow(request, ON_DELETION);
            return row != null && ((Number) row.get("attempts")).intValue() > 0;
          });

      assertThat(inboxStatus(request, ON_DELETION)).isNotEqualTo("PROCESSED");
      assertThat(
              count("SELECT count(*) FROM matching.match WHERE job_seeker_id = ?", seeker.value()))
          .isEqualTo(2);
      assertThat(
              count(
                  "SELECT count(*) FROM matching.seeker_matching_view WHERE job_seeker_id = ?",
                  seeker.value()))
          .isOne();
      assertThat(
              count(
                  "SELECT count(*) FROM matching.purged_seeker WHERE job_seeker_id = ?",
                  seeker.value()))
          .isZero();
      assertThat(outboxCount("SeekerDataPurged", seeker.value().toString())).isZero();
    } finally {
      cleanup.run();
    }

    await(Duration.ofSeconds(120))
        .until(() -> "PROCESSED".equals(inboxStatus(request, ON_DELETION)));
    assertThat(count("SELECT count(*) FROM matching.match WHERE job_seeker_id = ?", seeker.value()))
        .isZero();
    assertThat(
            count(
                "SELECT count(*) FROM matching.purged_seeker WHERE job_seeker_id = ?",
                seeker.value()))
        .isOne();
    assertThat(outboxCount("SeekerDataPurged", seeker.value().toString())).isOne();
  }

  @Test
  @DisplayName(
      "T-BC11-I18 INV-BC11-36 after the purge a #12 for the same seeker from BC-09's outbox (another source module) is PROCESSED and creates no seeker_matching_view, match or task row")
  void lateProfileUpdateAfterPurgeCreatesNothing() {
    JobSeekerId seeker = newSeeker();
    JobPostingId job = newJob();
    seedJob(job, employer, 1);
    seedSeeker(seeker, 100);
    settle();
    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelope(new AccountDeletionRequested(seeker, Instant.now())),
        ON_DELETION);
    assertThat(
            count(
                "SELECT count(*) FROM matching.purged_seeker WHERE job_seeker_id = ?",
                seeker.value()))
        .isOne();
    profiles.put(seekerView(seeker, 2, 50));
    EventEnvelope<SeekerMatchingProfileUpdated> late =
        envelope(new SeekerMatchingProfileUpdated(seeker, 2));

    deliverAndWait(CV_JOB_ANALYSIS, late, ON_SEEKER_PROFILE);
    settle();

    assertThat(inboxStatus(late, ON_SEEKER_PROFILE)).isEqualTo("PROCESSED");
    assertThat(
            count(
                "SELECT count(*) FROM matching.seeker_matching_view WHERE job_seeker_id = ?",
                seeker.value()))
        .isZero();
    assertThat(count("SELECT count(*) FROM matching.match WHERE job_seeker_id = ?", seeker.value()))
        .isZero();
    assertThat(
            count(
                "SELECT count(*) FROM matching.recalculation_task WHERE target_id = ?",
                seeker.value()))
        .isZero();
  }
}
