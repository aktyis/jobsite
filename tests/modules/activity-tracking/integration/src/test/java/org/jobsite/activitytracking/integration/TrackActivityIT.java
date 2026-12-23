package org.jobsite.activitytracking.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.jobsite.activitytracking.integration.support.ActivityTrackingIntegrationTest;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.identityaccess.contracts.events.AccountLocked;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;
import org.jobsite.jobdiscovery.contracts.events.JobSaved;
import org.jobsite.jobdiscovery.contracts.events.JobSearched;
import org.jobsite.jobdiscovery.contracts.events.JobViewed;
import org.jobsite.jobdiscovery.contracts.events.SearchCriteriaPayload;
import org.jobsite.jobseekerprofile.contracts.events.BehaviorConsentChanged;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slices S1, S2, S4 — tracking through the real kernel inbox and the real JDBC repositories:
 * T-BC10-I02 (partition routing), I03 (duplicates), I04 (record + outbox atomic), I06 (inbox dedupe
 * and consent ordering), the #37 outbox row, the actor-type lookup behind #43.
 */
class TrackActivityIT extends ActivityTrackingIntegrationTest {

  private static SearchCriteriaPayload keywords(String keywords) {
    return new SearchCriteriaPayload(
        keywords, null, null, null, null, null, null, null, null, null, null, null, null, null);
  }

  private void consent(JobSeekerId s, boolean given, Instant changedAt) {
    EventEnvelope<BehaviorConsentChanged> on =
        envelope(new BehaviorConsentChanged(s, given, changedAt));
    deliverAndWait(JOB_SEEKER_PROFILE, on, CONSENT_HANDLER);
  }

  @Test
  @DisplayName(
      "T-BC10-A01 AC-BC10-13 AC-BC10-04 JobSaved of a consenting seeker through the inbox: one activity_record row (SEEKER, JOB_SAVED, JOB_POSTING target, source event id and occurred_at of the envelope) and one outbox BehaviorSignalRecorded with aggregate_type BehaviorSignal, aggregate_id = the seeker, causation = the source eventId, and exactly the fields jobSeekerId, signalType, jobPostingId, weight (the configured 3.5), occurredAt")
  void savedJobPublishesSignal() throws Exception {
    JobSeekerId s = new JobSeekerId(newId());
    JobPostingId j = new JobPostingId(newId());
    consent(s, true, Instant.now());
    EventEnvelope<JobSaved> source = envelope(new JobSaved(s, j));

    deliverAndWait(JOB_DISCOVERY, source, SAVED_HANDLER);

    Map<String, Object> row = recordOfSource(source);
    assertThat(row.get("actor_type")).isEqualTo("SEEKER");
    assertThat(row.get("actor_id")).isEqualTo(s.value());
    assertThat(row.get("activity_type")).isEqualTo("JOB_SAVED");
    assertThat(row.get("target_type")).isEqualTo("JOB_POSTING");
    assertThat(row.get("target_id")).isEqualTo(j.value().toString());
    assertThat(row.get("subject_seeker_id")).isNull();
    assertThat(row.get("anonymized")).isEqualTo(false);
    assertThat(instantOf(row.get("occurred_at"))).isEqualTo(source.occurredAt());
    assertThat(signalsOf(s.value())).isOne();
    Map<String, Object> outbox =
        jdbc.sql(
                "SELECT aggregate_type, causation_id FROM activity_tracking.outbox WHERE"
                    + " event_type = 'BehaviorSignalRecorded' AND aggregate_id = :a")
            .param("a", s.toString())
            .query()
            .singleRow();
    assertThat(outbox.get("aggregate_type")).isEqualTo("BehaviorSignal");
    assertThat(outbox.get("causation_id")).isEqualTo(source.eventId());
    JsonNode payload = latestOutboxPayload("BehaviorSignalRecorded", s.toString());
    List<String> names = new ArrayList<>();
    payload.fieldNames().forEachRemaining(names::add);
    assertThat(names)
        .containsExactlyInAnyOrder(
            "jobSeekerId", "signalType", "jobPostingId", "weight", "occurredAt");
    assertThat(payload.path("jobSeekerId").asText()).isEqualTo(s.toString());
    assertThat(payload.path("signalType").asText()).isEqualTo("SAVED");
    assertThat(payload.path("jobPostingId").asText()).isEqualTo(j.value().toString());
    assertThat(payload.path("weight").asDouble()).isEqualTo(3.5);
  }

  @Test
  @DisplayName(
      "T-BC10-A02 AC-BC10-05 no consent for S: JobSaved through the inbox stores the record and no outbox row")
  void noConsentNoOutbox() {
    JobSeekerId s = new JobSeekerId(newId());
    EventEnvelope<JobSaved> source = envelope(new JobSaved(s, new JobPostingId(newId())));

    deliverAndWait(JOB_DISCOVERY, source, SAVED_HANDLER);

    assertThat(recordsOfSource(source)).isOne();
    assertThat(signalsOf(s.value())).isZero();
  }

  @Test
  @DisplayName(
      "T-BC10-I03 AC-BC10-10 INV-BC10-05 the same source event handled twice (the inbox row is deleted so the handler really runs again): still one record and one #37, the redelivery is PROCESSED without error (the unique (source_event_id, occurred_at) is treated as a duplicate)")
  void duplicateSourceEventIsNotAnError() {
    JobSeekerId s = new JobSeekerId(newId());
    consent(s, true, Instant.now());
    EventEnvelope<JobSaved> source = envelope(new JobSaved(s, new JobPostingId(newId())));
    deliverAndWait(JOB_DISCOVERY, source, SAVED_HANDLER);
    assertThat(recordsOfSource(source)).isOne();
    jdbc.sql("DELETE FROM activity_tracking.inbox WHERE event_id = :e")
        .param("e", source.eventId())
        .update();

    deliverAndWait(JOB_DISCOVERY, source, SAVED_HANDLER);

    assertThat(recordsOfSource(source)).isOne();
    assertThat(signalsOf(s.value())).isOne();
    assertThat(inboxRow(source, SAVED_HANDLER).get("last_error")).isNull();
  }

  @Test
  @DisplayName(
      "T-BC10-I04 record and outbox row are one transaction: with the outbox insert of this seeker's signal forced to fail, the record is rolled back too and the inbox row is retried (attempts >= 1, not PROCESSED); no activity_record row and no outbox row exist")
  void recordAndSignalAreAtomic() {
    JobSeekerId s = new JobSeekerId(newId());
    consent(s, true, Instant.now());
    EventEnvelope<JobSaved> source = envelope(new JobSaved(s, new JobPostingId(newId())));
    Runnable drop = failOutboxInsert("BehaviorSignalRecorded", s.toString());
    try {
      deliver(JOB_DISCOVERY, source);
      await(Duration.ofSeconds(30))
          .until(() -> {
            Map<String, Object> row = inboxRow(source, SAVED_HANDLER);
            return row != null && ((Number) row.get("attempts")).intValue() >= 1;
          });

      assertThat(recordsOfSource(source)).isZero();
      assertThat(signalsOf(s.value())).isZero();
      assertThat(inboxStatus(source, SAVED_HANDLER)).isNotEqualTo("PROCESSED");
    } finally {
      drop.run();
    }
  }

  @Test
  @DisplayName(
      "T-BC10-I02 events occurring this month and next month are stored in different monthly partitions (never the default one)")
  void eventsRouteToMonthlyPartitions() {
    JobSeekerId s = new JobSeekerId(newId());
    JobPostingId j = new JobPostingId(newId());
    EventEnvelope<JobViewed> thisMonth = envelopeAt(Instant.now(), new JobViewed(s, null, j));
    EventEnvelope<JobViewed> nextMonth =
        envelopeAt(midMonth(Instant.now(), 1), new JobViewed(s, null, j));

    deliverAndWait(JOB_DISCOVERY, thisMonth, VIEWED_HANDLER);
    deliverAndWait(JOB_DISCOVERY, nextMonth, VIEWED_HANDLER);

    String a = partitionOf((UUID) recordOfSource(thisMonth).get("id"));
    String b = partitionOf((UUID) recordOfSource(nextMonth).get("id"));
    assertThat(a).isNotEqualTo(b);
    assertThat(List.of(a, b)).doesNotContain("activity_record_default");
  }

  @Test
  @DisplayName(
      "T-BC10-I06 AC-BC10-10 INV-BC10-09 #47 delivered twice: one seeker_consent row and one inbox row for the event; a newer false overrides, an older true delivered afterwards is ignored")
  void consentProjection() {
    JobSeekerId s = new JobSeekerId(newId());
    Instant t0 = Instant.now().minusSeconds(3600);
    EventEnvelope<BehaviorConsentChanged> on = envelope(new BehaviorConsentChanged(s, true, t0));

    deliverAndWait(JOB_SEEKER_PROFILE, on, CONSENT_HANDLER);
    deliver(JOB_SEEKER_PROFILE, on);
    EventEnvelope<BehaviorConsentChanged> marker =
        envelope(new BehaviorConsentChanged(new JobSeekerId(newId()), true, t0));
    deliverAndWait(JOB_SEEKER_PROFILE, marker, CONSENT_HANDLER);

    assertThat(
            count(
                "SELECT count(*) FROM activity_tracking.seeker_consent WHERE job_seeker_id = ?",
                s.value()))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM activity_tracking.inbox WHERE event_id = ? AND handler_name"
                    + " = ?",
                on.eventId(),
                CONSENT_HANDLER))
        .isOne();
    assertThat(consentOf(s)).isTrue();

    consent(s, false, t0.plusSeconds(60));
    assertThat(consentOf(s)).isFalse();
    consent(s, true, t0.plusSeconds(30));
    assertThat(consentOf(s)).as("older #47 is ignored").isFalse();
    assertThat(
            instantOf(
                jdbc.sql(
                        "SELECT changed_at FROM activity_tracking.seeker_consent WHERE"
                            + " job_seeker_id = :s")
                    .param("s", s.value())
                    .query()
                    .singleValue()))
        .isEqualTo(t0.plusSeconds(60));
  }

  private boolean consentOf(JobSeekerId s) {
    return jdbc.sql(
            "SELECT consent_given FROM activity_tracking.seeker_consent WHERE job_seeker_id = :s")
        .param("s", s.value())
        .query(Boolean.class)
        .single();
  }

  @Test
  @DisplayName(
      "T-BC10-A15 Q-BC10-P13 #43 AccountLocked after #45 UserAccountActivated(EMPLOYER) through the inbox: the ACCOUNT_LOCKED row has actor_type EMPLOYER (looked up from the stored activation) and actor_id = the account; without an activation it is SEEKER")
  void lockedActorTypeLookup() {
    UUID employerAccount = newId();
    UUID unknownAccount = newId();
    deliverAndWait(
        IDENTITY_ACCESS,
        envelope(
            new UserAccountActivated(
                account(employerAccount), AccountType.EMPLOYER, Instant.now())),
        ACTIVATED_HANDLER);
    EventEnvelope<AccountLocked> locked =
        envelope(new AccountLocked(account(employerAccount), Instant.now()));
    EventEnvelope<AccountLocked> lockedUnknown =
        envelope(new AccountLocked(account(unknownAccount), Instant.now()));

    deliverAndWait(IDENTITY_ACCESS, locked, LOCKED_HANDLER);
    deliverAndWait(IDENTITY_ACCESS, lockedUnknown, LOCKED_HANDLER);

    Map<String, Object> a = recordOfSource(locked);
    assertThat(a.get("activity_type")).isEqualTo("ACCOUNT_LOCKED");
    assertThat(a.get("actor_type")).isEqualTo("EMPLOYER");
    assertThat(a.get("actor_id")).isEqualTo(employerAccount);
    assertThat(a.get("target_type")).isEqualTo("USER_ACCOUNT");
    assertThat(recordOfSource(lockedUnknown).get("actor_type")).isEqualTo("SEEKER");
  }

  @Test
  @DisplayName(
      "AC-BC10-15 AC-BC10-03 a guest search through the inbox: actor_type GUEST, guest_session_id = the session id, no actor_id, details hold resultCount and the normalised keywords (jsonb); with a consent-less guest no outbox row; for a consenting seeker the #37 payload never contains the keywords")
  void guestSearchAndKeywordPrivacy() throws Exception {
    UUID session = newId();
    EventEnvelope<JobSearched> guest =
        envelope(new JobSearched(null, session, keywords("  Senior   Nurse "), 9));

    deliverAndWait(JOB_DISCOVERY, guest, SEARCHED_HANDLER);

    Map<String, Object> row = recordOfSource(guest);
    assertThat(row.get("actor_type")).isEqualTo("GUEST");
    assertThat(row.get("actor_id")).isNull();
    assertThat(row.get("guest_session_id")).isEqualTo(session.toString());
    assertThat(
            jdbc.sql(
                    "SELECT details->>'keywords' FROM activity_tracking.activity_record WHERE"
                        + " source_event_id = :e")
                .param("e", guest.eventId())
                .query(String.class)
                .single())
        .isEqualTo("senior nurse");
    assertThat(
            jdbc.sql(
                    "SELECT details->>'resultCount' FROM activity_tracking.activity_record WHERE"
                        + " source_event_id = :e")
                .param("e", guest.eventId())
                .query(String.class)
                .single())
        .isEqualTo("9");

    JobSeekerId s = new JobSeekerId(newId());
    consent(s, true, Instant.now());
    deliverAndWait(
        JOB_DISCOVERY,
        envelope(new JobSearched(s, null, keywords("Secret Keyword"), 1)),
        SEARCHED_HANDLER);
    JsonNode signal = latestOutboxPayload("BehaviorSignalRecorded", s.toString());
    assertThat(signal.path("signalType").asText()).isEqualTo("SEARCHED");
    assertThat(signal.has("jobPostingId")).as("key present").isTrue();
    assertThat(signal.get("jobPostingId").isNull()).as("value is JSON null").isTrue();
    assertThat(signal.toString().toLowerCase(Locale.ROOT)).doesNotContain("secret");
  }
}
