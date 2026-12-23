package org.jobsite.applicationtracking.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.UUID;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.applicationtracking.integration.support.ApplicationTrackingIntegrationTest;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.jobposting.contracts.events.JobArchived;
import org.jobsite.jobposting.contracts.events.JobExpired;
import org.jobsite.jobposting.contracts.events.JobSuspended;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * System closure through the inbox and the worker on the real database: T-BC13-I06 (K-60 dedupe,
 * INV-BC13-10), the #28 and purged-application variants (A13, A22) and the "#27 is not consumed"
 * half of T-BC13-I10 (G-XQ-42).
 */
class ClosureIT extends ApplicationTrackingIntegrationTest {

  private final EmployerId employer = newEmployer();
  private JobPostingId job;
  private UserAccountId recruiterUser;
  private Actor recruiter;
  private ApplicationId submitted;
  private ApplicationId viewed;
  private ApplicationId shortlisted;
  private JobSeekerId s1;
  private JobSeekerId s2;
  private JobSeekerId s3;

  /** Runs after the base class' cleanSlate, which resets the static upstream fakes. */
  @BeforeEach
  void givenEmployerAndJob() {
    job = givenJob(employer);
    recruiterUser = member(employer, "RECRUITER");
    recruiter = recruiterActor(recruiterUser);
  }

  private void givenThreeApplications() {
    s1 = newSeeker();
    s2 = newSeeker();
    s3 = newSeeker();
    for (JobSeekerId s : List.of(s1, s2, s3)) {
      givenProfile(s);
    }
    submitted = apply(s1, job);
    viewed = apply(s2, job);
    shortlisted = apply(s3, job);
    open(viewed, recruiter);
    open(shortlisted, recruiter);
    change(shortlisted, ApplicationStatus.SHORTLISTED, recruiter);
  }

  private String status(ApplicationId id) {
    return jdbc.sql("SELECT status FROM application_tracking.application WHERE id = ?")
        .param(1, id.value())
        .query(String.class)
        .single();
  }

  private long closedEvents(ApplicationId id) {
    return count(
        "SELECT count(*) FROM application_tracking.outbox WHERE event_type ="
            + " 'ApplicationStatusChanged' AND aggregate_id = ? AND payload->>'newStatus' ="
            + " 'CLOSED'",
        id.value().toString());
  }

  @Test
  @DisplayName(
      "T-BC13-I06 AC-BC13-12 the same JobExpired envelope delivered twice to the inbox leaves one inbox row for application-tracking.OnJobExpired (PROCESSED, one attempt), one pending_job_closure row, and after the worker one closure and one #41 per open application; the SHORTLISTED application is untouched")
  void sameEnvelopeTwiceClosesOnce() {
    givenThreeApplications();
    EventEnvelope<JobExpired> expired = envelope(new JobExpired(job, clock.instant()));

    deliverAndWait(JOB_POSTING, expired, ON_JOB_EXPIRED);
    deliver(JOB_POSTING, expired);
    awaitQuiet();

    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.inbox WHERE event_id = ? AND"
                    + " handler_name = ?",
                expired.eventId(),
                ON_JOB_EXPIRED))
        .isOne();
    assertThat(((Number) inboxRow(expired, ON_JOB_EXPIRED).get("attempts")).intValue())
        .isEqualTo(1);
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.pending_job_closure WHERE"
                    + " job_posting_id = ? AND reason = 'JOB_EXPIRED'",
                job.value()))
        .isOne();
    assertThat(status(submitted))
        .as("nothing closes before the worker runs")
        .isEqualTo("SUBMITTED");

    runClosure();

    assertThat(status(submitted)).isEqualTo("CLOSED");
    assertThat(status(viewed)).isEqualTo("CLOSED");
    assertThat(status(shortlisted)).isEqualTo("SHORTLISTED");
    assertThat(closedEvents(submitted)).isOne();
    assertThat(closedEvents(viewed)).isOne();
    assertThat(closedEvents(shortlisted)).isZero();
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.application_status_change WHERE"
                    + " application_id = ? AND to_status = 'CLOSED' AND actor_type = 'SYSTEM' AND"
                    + " actor_user_account_id IS NULL AND closure_reason = 'JOB_EXPIRED'",
                viewed.value()))
        .isOne();
    assertThat(count("SELECT count(*) FROM application_tracking.pending_job_closure")).isZero();

    deliver(JOB_POSTING, expired);
    awaitQuiet();
    runClosure();
    assertThat(closedEvents(submitted)).isOne();
    assertThat(closedEvents(viewed)).isOne();
  }

  @Test
  @DisplayName(
      "T-BC13-A13 AC-BC13-12 #28 JobSuspended through the inbox closes the open applications with closure_reason JOB_SUSPENDED")
  void suspensionThroughTheInbox() {
    givenThreeApplications();
    EventEnvelope<JobSuspended> suspended =
        envelope(
            new JobSuspended(
                job,
                JobSuspensionReason.POLICY_VIOLATION,
                new org.jobsite.buildingblocks.sharedkernel.AdminId(UUID.randomUUID())));

    deliverAndWait(JOB_POSTING, suspended, ON_JOB_SUSPENDED);
    runClosure();

    assertThat(status(submitted)).isEqualTo("CLOSED");
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.application_status_change WHERE"
                    + " application_id = ? AND to_status = 'CLOSED' AND closure_reason ="
                    + " 'JOB_SUSPENDED'",
                submitted.value()))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC13-A22 INV-BC13-15 a purged application is still closed, and its #41 outbox payload has no jobSeekerId but carries jobPostingId and employerId")
  void purgedApplicationIsClosedWithANullSeeker() throws Exception {
    givenThreeApplications();
    Application a = applicationRepository.findById(viewed).orElseThrow();
    a.purgeApplicantData(clock.instant());
    tx.executeWithoutResult(s -> applicationRepository.save(a));
    EventEnvelope<JobExpired> expired = envelope(new JobExpired(job, clock.instant()));

    deliverAndWait(JOB_POSTING, expired, ON_JOB_EXPIRED);
    runClosure();

    assertThat(status(viewed)).isEqualTo("CLOSED");
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.application WHERE id = ? AND purged AND"
                    + " job_seeker_id IS NULL",
                viewed.value()))
        .isOne();
    JsonNode closedPayload = closedPayload(viewed);
    assertThat(closedPayload.hasNonNull("jobSeekerId")).isFalse();
    assertThat(closedPayload.path("jobPostingId").asText()).isEqualTo(job.value().toString());
    assertThat(closedPayload.path("employerId").asText()).isEqualTo(employer.value().toString());
    assertThat(closedPayload.path("oldStatus").asText()).isEqualTo("VIEWED");
  }

  private JsonNode closedPayload(ApplicationId id) throws Exception {
    String json =
        jdbc.sql(
                "SELECT payload::text FROM application_tracking.outbox WHERE event_type ="
                    + " 'ApplicationStatusChanged' AND aggregate_id = ? AND payload->>'newStatus' ="
                    + " 'CLOSED'")
            .param(1, id.value().toString())
            .query(String.class)
            .single();
    return objectMapper.readTree(json);
  }

  @Test
  @DisplayName(
      "T-BC13-I10 G-XQ-42 JobArchived (#27) is not consumed: after it was relayed no inbox row exists for it, no work item is written and no application changes")
  void archivedJobIsNotConsumed() {
    givenThreeApplications();
    EventEnvelope<JobArchived> archived = envelope(new JobArchived(job));

    deliver(JOB_POSTING, archived);
    awaitQuiet();
    runClosure();

    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.inbox WHERE event_type = 'JobArchived'"))
        .isZero();
    assertThat(count("SELECT count(*) FROM application_tracking.pending_job_closure")).isZero();
    assertThat(status(submitted)).isEqualTo("SUBMITTED");
    assertThat(status(viewed)).isEqualTo("VIEWED");
  }

  @Test
  @DisplayName(
      "T-BC13-A13 a worker tick with an empty work table does nothing, and the work item of a job without open applications is removed")
  void emptyAndNoOpTicks() {
    runClosure();
    JobPostingId idle = newJob();
    EventEnvelope<JobExpired> expired = envelope(new JobExpired(idle, clock.instant()));
    deliverAndWait(JOB_POSTING, expired, ON_JOB_EXPIRED);
    assertThat(count("SELECT count(*) FROM application_tracking.pending_job_closure")).isOne();

    runClosure();

    assertThat(count("SELECT count(*) FROM application_tracking.pending_job_closure")).isZero();
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.outbox WHERE payload->>'jobPostingId' ="
                    + " ?",
                idle.value().toString()))
        .isZero();
  }
}
