package org.jobsite.applicationtracking.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.integration.support.ApplicationTrackingIntegrationTest;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * The seeker purge on the real database: T-BC13-I11, I10 (the #46 outbox row), the atomicity of
 * purge, tombstone and acknowledgement (INV-BC13-11, INV-BC13-12, INV-BC13-17), and the tombstone's
 * effect (T-SAGA-AccountDeletion-17 and -23 on the real database).
 */
class SeekerPurgeIT extends ApplicationTrackingIntegrationTest {

  private final EmployerId employer = newEmployer();
  private final JobSeekerId seeker = newSeeker();
  private final JobSeekerId bystander = newSeeker();
  private UserAccountId memberUser;
  private Actor member;
  private JobPostingId j1;
  private JobPostingId j2;
  private ApplicationId viewed;
  private ApplicationId submitted;
  private ApplicationId others;

  /** Runs after the base class' cleanSlate, which resets the static upstream fakes. */
  @BeforeEach
  void givenMember() {
    memberUser = member(employer, "RECRUITER");
    member = recruiterActor(memberUser);
  }

  private static final String COLUMNS =
      "id, status, submitted_at, last_status_change_at, job_posting_id, employer_id, job_title";

  /**
   * S: a VIEWED application (member in the history), a SUBMITTED one, hidden; a bystander's one.
   */
  private void givenSeekerData() {
    j1 = givenJob(employer, "First");
    j2 = givenJob(employer, "Second");
    givenProfile(seeker);
    givenProfile(bystander);
    viewed = apply(seeker, j1);
    submitted = apply(seeker, j2);
    others = apply(bystander, j1);
    open(viewed, member);
    clock.advance(Duration.ofMinutes(1));
    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelope(new JobSeekerDeactivated(seeker, "USER_REQUEST", false)),
        ON_DEACTIVATED);
  }

  private Map<String, Object> businessColumns(ApplicationId id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM application_tracking.application WHERE id = ?")
        .param(1, id.value())
        .query()
        .singleRow();
  }

  private EventEnvelope<AccountDeletionRequested> deletion() {
    return envelope(new AccountDeletionRequested(seeker, clock.instant()));
  }

  @Test
  @DisplayName(
      "T-BC13-I11 AC-BC13-13 INV-BC13-11 #8 for S with 2 applications (one with an employer member in the history): job_seeker_id, resume_document_id and snapshot_id are NULL and purged is true; profile_snapshot rows of S are gone, the bystander's stays; APPLICANT actor ids are NULL, the member's entry stays; status, times, job, employer, title and the history size are unchanged; the visibility row is gone, the tombstone is written; one #46 row (SeekerDataPurged, aggregate_type JobSeeker, context APP)")
  void purgeAnonymises() throws Exception {
    givenSeekerData();
    Map<String, Object> viewedBefore = businessColumns(viewed);
    Map<String, Object> submittedBefore = businessColumns(submitted);
    long historyBefore =
        count(
            "SELECT count(*) FROM application_tracking.application_status_change WHERE"
                + " application_id IN (?, ?)",
            viewed.value(),
            submitted.value());
    EventEnvelope<AccountDeletionRequested> request = deletion();

    deliverAndWait(JOB_SEEKER_PROFILE, request, ON_DELETION);

    for (ApplicationId id : List.of(viewed, submitted)) {
      assertThat(
              count(
                  "SELECT count(*) FROM application_tracking.application WHERE id = ? AND purged"
                      + " AND job_seeker_id IS NULL AND resume_document_id IS NULL AND snapshot_id"
                      + " IS NULL",
                  id.value()))
          .isOne();
      assertThat(
              count(
                  "SELECT count(*) FROM application_tracking.profile_snapshot WHERE application_id"
                      + " = ?",
                  id.value()))
          .isZero();
      assertThat(
              count(
                  "SELECT count(*) FROM application_tracking.application_status_change WHERE"
                      + " application_id = ? AND actor_type = 'APPLICANT' AND actor_user_account_id"
                      + " IS NOT NULL",
                  id.value()))
          .isZero();
    }
    assertThat(businessColumns(viewed)).isEqualTo(viewedBefore);
    assertThat(businessColumns(submitted)).isEqualTo(submittedBefore);
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.application_status_change WHERE"
                    + " application_id IN (?, ?)",
                viewed.value(),
                submitted.value()))
        .isEqualTo(historyBefore);
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.application_status_change WHERE"
                    + " application_id = ? AND actor_type = 'EMPLOYER_MEMBER' AND"
                    + " actor_user_account_id = ?",
                viewed.value(),
                memberUser.value()))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.application WHERE id = ? AND"
                    + " job_seeker_id = ? AND NOT purged",
                others.value(),
                bystander.value()))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.profile_snapshot WHERE application_id ="
                    + " ?",
                others.value()))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.applicant_visibility WHERE"
                    + " job_seeker_id = ?",
                seeker.value()))
        .isZero();
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.purged_seeker WHERE job_seeker_id = ?",
                seeker.value()))
        .isOne();

    assertThat(outboxCount("SeekerDataPurged", seeker.value().toString())).isOne();
    JsonNode payload = latestOutboxPayload("SeekerDataPurged", seeker.value().toString());
    assertThat(payload.path("context").asText()).isEqualTo("APP");
    assertThat(payload.path("jobSeekerId").asText()).isEqualTo(seeker.value().toString());
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.outbox WHERE event_type ="
                    + " 'SeekerDataPurged' AND aggregate_type = 'JobSeeker' AND aggregate_id = ?",
                seeker.value().toString()))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC13-I11 INV-BC13-12 the purge, the tombstone and the #46 outbox row are one transaction: while the outbox insert fails nothing is anonymised, no tombstone exists and the visibility row is still there; once it works again (the test clock moved past the retry backoff) the retry purges")
  void purgeAndAckAreAtomic() {
    givenSeekerData();
    EventEnvelope<AccountDeletionRequested> request = deletion();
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
              count(
                  "SELECT count(*) FROM application_tracking.application WHERE job_seeker_id = ?"
                      + " AND NOT purged",
                  seeker.value()))
          .isEqualTo(2);
      assertThat(
              count(
                  "SELECT count(*) FROM application_tracking.profile_snapshot WHERE application_id"
                      + " IN (?, ?)",
                  viewed.value(),
                  submitted.value()))
          .isEqualTo(2);
      assertThat(
              count(
                  "SELECT count(*) FROM application_tracking.purged_seeker WHERE job_seeker_id = ?",
                  seeker.value()))
          .isZero();
      assertThat(
              count(
                  "SELECT count(*) FROM application_tracking.applicant_visibility WHERE"
                      + " job_seeker_id = ?",
                  seeker.value()))
          .isOne();
      assertThat(outboxCount("SeekerDataPurged", seeker.value().toString())).isZero();
    } finally {
      cleanup.run();
    }

    // the shared test clock stands still: move it past the retry backoff so the processor retries
    clock.advance(Duration.ofMinutes(10));
    await(Duration.ofSeconds(120))
        .until(() -> "PROCESSED".equals(inboxStatus(request, ON_DELETION)));

    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.application WHERE job_seeker_id = ?",
                seeker.value()))
        .isZero();
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.purged_seeker WHERE job_seeker_id = ?",
                seeker.value()))
        .isOne();
    assertThat(outboxCount("SeekerDataPurged", seeker.value().toString())).isOne();
  }

  @Test
  @DisplayName(
      "T-BC13-A26 T-BC13-A27 T-SAGA-AccountDeletion-17 T-SAGA-AccountDeletion-23 after the purge: ApplyToJob by S over REST is 404 APPLICATION_TRACKING_NOT_FOUND and stores nothing; a late #9 and #48 are PROCESSED and write no applicant_visibility row; a second #8 with a new eventId is PROCESSED and acknowledged again (a second #46 row) without any other change")
  void tombstoneEffects() throws Exception {
    givenSeekerData();
    deliverAndWait(JOB_SEEKER_PROFILE, deletion(), ON_DELETION);
    JobPostingId fresh = givenJob(employer, "After the purge");
    long applicationsBefore = count("SELECT count(*) FROM application_tracking.application");
    long snapshotsBefore = count("SELECT count(*) FROM application_tracking.profile_snapshot");

    MockHttpServletResponse apply =
        mvc.perform(
                post("/api/v1/job-seekers/me/applications")
                    .header(STUB_HEADER, stubUser(seeker.value(), "JOB_SEEKER"))
                    .contentType("application/json")
                    .content("{\"jobPostingId\":\"" + fresh.value() + "\"}"))
            .andReturn()
            .getResponse();
    clock.advance(Duration.ofMinutes(1));
    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelope(new JobSeekerDeactivated(seeker, "USER_REQUEST", false)),
        ON_DEACTIVATED);
    clock.advance(Duration.ofMinutes(1));
    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelope(new JobSeekerReactivated(seeker, false, clock.instant())),
        ON_REACTIVATED);
    deliverAndWait(JOB_SEEKER_PROFILE, deletion(), ON_DELETION);

    assertProblem(apply, 404, "APPLICATION_TRACKING_NOT_FOUND");
    assertThat(count("SELECT count(*) FROM application_tracking.application"))
        .isEqualTo(applicationsBefore);
    assertThat(count("SELECT count(*) FROM application_tracking.profile_snapshot"))
        .isEqualTo(snapshotsBefore);
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.applicant_visibility WHERE"
                    + " job_seeker_id = ?",
                seeker.value()))
        .isZero();
    assertThat(outboxCount("SeekerDataPurged", seeker.value().toString())).isEqualTo(2);
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.outbox WHERE event_type ="
                    + " 'JobApplied' AND payload->>'jobSeekerId' = ? AND payload->>'jobPostingId'"
                    + " = ?",
                seeker.value().toString(),
                fresh.value().toString()))
        .isZero();
  }

  @Test
  @DisplayName(
      "T-BC13-A27 T-SAGA-AccountDeletion-17 a seeker BC-13 never knew: #8 is PROCESSED, writes the tombstone and one #46 row")
  void unknownSeekerIsAcknowledged() throws Exception {
    JobSeekerId stranger = newSeeker();

    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelope(new AccountDeletionRequested(stranger, clock.instant())),
        ON_DELETION);

    assertThat(outboxCount("SeekerDataPurged", stranger.value().toString())).isOne();
    assertThat(
            latestOutboxPayload("SeekerDataPurged", stranger.value().toString())
                .path("context")
                .asText())
        .isEqualTo("APP");
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.purged_seeker WHERE job_seeker_id = ?",
                stranger.value()))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC13-A15 AC-BC13-15 INV-BC13-13 on the real SQL a purged application is invisible to its employer: the list has only the bystander's application, and open answers 404 APPLICATION_TRACKING_NOT_FOUND")
  void purgedApplicationsAreInvisibleToTheEmployer() throws Exception {
    givenSeekerData();
    clock.advance(Duration.ofMinutes(1));
    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelope(new JobSeekerReactivated(seeker, false, clock.instant())),
        ON_REACTIVATED);
    String stub = stubUser(memberUser, "EMPLOYER_RECRUITER");
    MockHttpServletResponse before =
        mvc.perform(get("/api/v1/employer-applications?page=0&size=50").header(STUB_HEADER, stub))
            .andReturn()
            .getResponse();
    assertThat(body(before).path("items").findValuesAsText("applicationId"))
        .containsExactlyInAnyOrder(
            viewed.value().toString(), submitted.value().toString(), others.value().toString());
    deliverAndWait(JOB_SEEKER_PROFILE, deletion(), ON_DELETION);

    MockHttpServletResponse list =
        mvc.perform(get("/api/v1/employer-applications?page=0&size=50").header(STUB_HEADER, stub))
            .andReturn()
            .getResponse();
    MockHttpServletResponse open =
        mvc.perform(
                post("/api/v1/employer-applications/" + viewed.value() + "/open")
                    .header(STUB_HEADER, stub))
            .andReturn()
            .getResponse();

    assertThat(list.getStatus()).isEqualTo(200);
    List<String> ids = body(list).path("items").findValuesAsText("applicationId");
    assertThat(ids).containsExactly(others.value().toString());
    assertProblem(open, 404, "APPLICATION_TRACKING_NOT_FOUND");
  }
}
