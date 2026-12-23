package org.jobsite.applicationtracking.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.jobsite.applicationtracking.application.command.ApplyToJob;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplyOutcome;
import org.jobsite.applicationtracking.integration.support.ApplicationTrackingIntegrationTest;
import org.jobsite.applicationtracking.integration.support.FakeUpstreamJobPostingReader;
import org.jobsite.applicationtracking.integration.support.FakeUpstreamSeekerProfileReader;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@code ApplyToJob} on the real database with the real adapters of BC-04, BC-05 and BC-07
 * (T-BC13-I03, I04, I05, I09; the adapter mappings of slice plan G1, G5, Q-BC13-P08).
 */
class ApplyToJobIT extends ApplicationTrackingIntegrationTest {

  private final EmployerId employer = newEmployer();
  private final JobSeekerId seeker = newSeeker();

  private long applicationRows(JobSeekerId s) {
    return count(
        "SELECT count(*) FROM application_tracking.application WHERE job_seeker_id = ?", s.value());
  }

  @Test
  @DisplayName(
      "T-BC13-I03 AC-BC13-03 AC-BC13-05 a successful ApplyToJob writes the application row (SUBMITTED, seeker, job, employer, CV, snapshot id, job title and employer name from the real adapters), one history row, the snapshot body, and exactly one JobApplied outbox row with all four ids")
  void successWritesRowsAndOneOutboxRow() throws Exception {
    JobPostingId job = givenJob(employer, "Platform engineer");
    DocumentId cv = givenProfile(seeker);

    ApplicationId id = apply(seeker, job);

    Map<String, Object> row =
        jdbc.sql(
                "SELECT status, job_seeker_id, job_posting_id, employer_id, resume_document_id,"
                    + " snapshot_id, job_title, job_title_language, employer_name, purged"
                    + " FROM application_tracking.application WHERE id = ?")
            .param(1, id.value())
            .query()
            .singleRow();
    assertThat(row.get("status")).isEqualTo("SUBMITTED");
    assertThat(row.get("job_seeker_id")).isEqualTo(seeker.value());
    assertThat(row.get("job_posting_id")).isEqualTo(job.value());
    assertThat(row.get("employer_id")).isEqualTo(employer.value());
    assertThat(row.get("resume_document_id")).isEqualTo(cv.value());
    assertThat(row.get("snapshot_id")).isNotNull();
    assertThat(row.get("job_title")).isEqualTo("Platform engineer");
    assertThat(row.get("job_title_language")).isEqualTo("EN");
    assertThat((String) row.get("employer_name")).startsWith("Employer ");
    assertThat(row.get("purged")).isEqualTo(false);
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.application_status_change WHERE"
                    + " application_id = ? AND sequence = 1 AND from_status IS NULL AND to_status ="
                    + " 'SUBMITTED' AND actor_type = 'APPLICANT' AND actor_user_account_id = ?",
                id.value(),
                seeker.value()))
        .isOne();
    String snapshot =
        jdbc.sql(
                "SELECT profile_json::text FROM application_tracking.profile_snapshot WHERE"
                    + " application_id = ?")
            .param(1, id.value())
            .query(String.class)
            .single();
    assertThat(snapshot)
        .contains(FakeUpstreamSeekerProfileReader.SKILL_MARKER)
        .contains(FakeUpstreamSeekerProfileReader.FIELD_MARKER);
    assertThat(
            count(
                "SELECT profile_revision FROM application_tracking.profile_snapshot WHERE"
                    + " application_id = ?",
                id.value()))
        .isEqualTo(4L);

    assertThat(outboxCount("JobApplied", id.value().toString())).isOne();
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.outbox WHERE payload->>'jobSeekerId' ="
                    + " ?",
                seeker.value().toString()))
        .as("every event of this seeker")
        .isOne();
    JsonNode payload = latestOutboxPayload("JobApplied", id.value().toString());
    assertThat(payload.path("applicationId").asText()).isEqualTo(id.value().toString());
    assertThat(payload.path("jobSeekerId").asText()).isEqualTo(seeker.value().toString());
    assertThat(payload.path("jobPostingId").asText()).isEqualTo(job.value().toString());
    assertThat(payload.path("employerId").asText()).isEqualTo(employer.value().toString());
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.outbox WHERE event_type = 'JobApplied'"
                    + " AND aggregate_type = 'Application' AND aggregate_id = ?",
                id.value().toString()))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC13-I04 AC-BC13-05 when the JobApplied outbox insert fails, the whole ApplyToJob rolls back: no application row, no history row, no snapshot body, no outbox row; once it works again the same apply succeeds")
  void failureAfterTheSaveRollsEverythingBack() {
    JobPostingId job = givenJob(employer);
    givenProfile(seeker);
    // the application id is unknown before the call, so the trigger fails every JobApplied
    Runnable failAll = failAllJobApplied();
    try {
      Result<ApplyOutcome> r = tryApply(seeker, job);

      assertThat(r.isFailure()).isTrue();
      assertThat(applicationRows(seeker)).isZero();
      assertThat(count("SELECT count(*) FROM application_tracking.application_status_change"))
          .isZero();
      assertThat(count("SELECT count(*) FROM application_tracking.profile_snapshot")).isZero();
      assertThat(outboxRowsOfSeeker(seeker)).isZero();
    } finally {
      failAll.run();
    }

    ApplicationId id = apply(seeker, job);
    assertThat(applicationRows(seeker)).isOne();
    assertThat(outboxCount("JobApplied", id.value().toString())).isOne();
  }

  private long outboxRowsOfSeeker(JobSeekerId s) {
    return count(
        "SELECT count(*) FROM application_tracking.outbox WHERE payload->>'jobSeekerId' = ?",
        s.value().toString());
  }

  private Runnable failAllJobApplied() {
    String fn = "it_fail_" + UUID.randomUUID().toString().replace("-", "");
    jdbc.sql(
            "CREATE FUNCTION application_tracking."
                + fn
                + "() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.event_type ="
                + " 'JobApplied' THEN RAISE EXCEPTION 'it: forced rollback'; END IF; RETURN NEW;"
                + " END $$")
        .update();
    jdbc.sql(
            "CREATE TRIGGER "
                + fn
                + " BEFORE INSERT ON application_tracking.outbox FOR EACH ROW EXECUTE FUNCTION"
                + " application_tracking."
                + fn
                + "()")
        .update();
    return () -> {
      jdbc.sql("DROP TRIGGER IF EXISTS " + fn + " ON application_tracking.outbox").update();
      jdbc.sql("DROP FUNCTION IF EXISTS application_tracking." + fn + "()").update();
    };
  }

  private Result<ApplyOutcome> tryApply(JobSeekerId s, JobPostingId job) {
    try {
      return commands.send(new ApplyToJob(job, seekerActor(s)));
    } catch (RuntimeException forcedFailure) {
      return Result.failure(
          org.jobsite.buildingblocks.domain.Error.unavailable(
              "IT_FORCED_FAILURE", String.valueOf(forcedFailure.getMessage())));
    }
  }

  @Test
  @DisplayName(
      "T-BC13-I05 AC-BC13-02 two concurrent ApplyToJob of the same seeker and job: exactly one application row and one JobApplied; the other call fails with APPLICATION_TRACKING_ALREADY_APPLIED (409)")
  void concurrentDuplicateApplication() throws Exception {
    JobPostingId job = givenJob(employer);
    givenProfile(seeker);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    CountDownLatch go = new CountDownLatch(1);
    try {
      List<Future<Result<ApplyOutcome>>> futures = new ArrayList<>();
      for (int i = 0; i < 2; i++) {
        Callable<Result<ApplyOutcome>> call =
            () -> {
              go.await();
              return commands.send(new ApplyToJob(job, seekerActor(seeker)));
            };
        futures.add(pool.submit(call));
      }
      go.countDown();
      List<Result<ApplyOutcome>> results = new ArrayList<>();
      for (Future<Result<ApplyOutcome>> f : futures) {
        results.add(f.get(60, TimeUnit.SECONDS));
      }

      assertThat(results.stream().filter(Result::isSuccess)).hasSize(1);
      Result<ApplyOutcome> failed =
          results.stream().filter(Result::isFailure).findFirst().orElseThrow();
      assertThat(failed.error().code()).isEqualTo("APPLICATION_TRACKING_ALREADY_APPLIED");
    } finally {
      pool.shutdownNow();
    }

    assertThat(applicationRows(seeker)).isOne();
    assertThat(outboxRowsOfSeeker(seeker)).isOne();
  }

  @Test
  @DisplayName(
      "T-BC13-I09 AC-BC13-05 NFR-08 120 ApplyToJob of distinct seekers (8 threads): all succeed, 120 application rows and 120 JobApplied outbox rows, every one PUBLISHED within 60 seconds")
  void throughputSmoke() throws Exception {
    JobPostingId job = givenJob(employer);
    List<JobSeekerId> seekers = new ArrayList<>();
    for (int i = 0; i < 120; i++) {
      JobSeekerId s = newSeeker();
      givenProfile(s);
      seekers.add(s);
    }
    ExecutorService pool = Executors.newFixedThreadPool(8);
    try {
      List<Future<Result<ApplyOutcome>>> futures = new ArrayList<>();
      for (JobSeekerId s : seekers) {
        futures.add(pool.submit(() -> commands.send(new ApplyToJob(job, seekerActor(s)))));
      }
      for (Future<Result<ApplyOutcome>> f : futures) {
        assertThat(f.get(60, TimeUnit.SECONDS).isSuccess()).isTrue();
      }
    } finally {
      pool.shutdownNow();
    }

    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.application WHERE job_posting_id = ?",
                job.value()))
        .isEqualTo(120);
    String ofJob =
        "SELECT count(*) FROM application_tracking.outbox WHERE event_type = 'JobApplied' AND"
            + " payload->>'jobPostingId' = ?";
    assertThat(count(ofJob, job.value().toString())).isEqualTo(120);
    await(Duration.ofSeconds(60))
        .untilAsserted(() ->
            assertThat(count(ofJob + " AND status = 'PUBLISHED'", job.value().toString()))
                .isEqualTo(120));
  }

  @Test
  @DisplayName(
      "T-BC13-A04 T-BC13-A03 the real BC-07 adapter: a PARTNER job answers RedirectToPartner with the backlink and stores nothing; a PAUSED job is APPLICATION_TRACKING_JOB_NOT_OPEN; an unknown job is _JOB_NOT_FOUND")
  void jobAdapterMapping() {
    givenProfile(seeker);
    JobPostingId partner = newJob();
    URI backlink = URI.create("https://partner.example/jobs/it");
    jobsUpstream.put(
        FakeUpstreamJobPostingReader.view(partner, "ACTIVE", "PARTNER", null, backlink, "P", "AR"));
    JobPostingId paused = newJob();
    jobsUpstream.put(
        FakeUpstreamJobPostingReader.view(paused, "PAUSED", "EMPLOYER", employer, null, "P", "EN"));

    Result<ApplyOutcome> redirect = commands.send(new ApplyToJob(partner, seekerActor(seeker)));
    Result<ApplyOutcome> notOpen = commands.send(new ApplyToJob(paused, seekerActor(seeker)));
    Result<ApplyOutcome> unknown = commands.send(new ApplyToJob(newJob(), seekerActor(seeker)));

    assertThat(redirect.value()).isEqualTo(new ApplyOutcome.RedirectToPartner(backlink));
    assertThat(notOpen.error().code()).isEqualTo("APPLICATION_TRACKING_JOB_NOT_OPEN");
    assertThat(unknown.error().code()).isEqualTo("APPLICATION_TRACKING_JOB_NOT_FOUND");
    assertThat(applicationRows(seeker)).isZero();
    assertThat(outboxRowsOfSeeker(seeker)).isZero();
  }

  @Test
  @DisplayName(
      "T-BC13-A06 G1 the real adapters turn a provider that throws into APPLICATION_TRACKING_UPSTREAM_UNAVAILABLE (BC-04 and BC-07 alike): nothing stored, no outbox row; an unparsable title language of the job does the same (Q-BC13-P08)")
  void upstreamOutagesAreMapped() {
    JobPostingId job = givenJob(employer);
    givenProfile(seeker);
    profilesUpstream.outage(true);
    Result<ApplyOutcome> profileDown = commands.send(new ApplyToJob(job, seekerActor(seeker)));
    profilesUpstream.outage(false);
    jobsUpstream.outage(true);
    Result<ApplyOutcome> jobDown = commands.send(new ApplyToJob(job, seekerActor(seeker)));
    jobsUpstream.outage(false);
    JobPostingId odd = newJob();
    jobsUpstream.put(
        FakeUpstreamJobPostingReader.view(odd, "ACTIVE", "EMPLOYER", employer, null, "T", "xx"));
    Result<ApplyOutcome> badLanguage = commands.send(new ApplyToJob(odd, seekerActor(seeker)));

    assertThat(profileDown.error().code()).isEqualTo("APPLICATION_TRACKING_UPSTREAM_UNAVAILABLE");
    assertThat(jobDown.error().code()).isEqualTo("APPLICATION_TRACKING_UPSTREAM_UNAVAILABLE");
    assertThat(badLanguage.error().code()).isEqualTo("APPLICATION_TRACKING_UPSTREAM_UNAVAILABLE");
    assertThat(applicationRows(seeker)).isZero();
    assertThat(outboxRowsOfSeeker(seeker)).isZero();
  }

  @Test
  @DisplayName(
      "T-BC13-A06 the real BC-04 adapter: no confirmed profile is _PROFILE_NOT_FOUND; an account status other than ACTIVE is _SEEKER_NOT_ACTIVE; a profile without a CV submits with resume_document_id NULL; the employer name stays NULL when BC-05 has none")
  void profileAdapterMapping() {
    JobPostingId job = newJob();
    jobsUpstream.put(FakeUpstreamJobPostingReader.employerJob(job, employer, "No name employer"));
    assertThat(commands.send(new ApplyToJob(job, seekerActor(seeker))).error().code())
        .isEqualTo("APPLICATION_TRACKING_PROFILE_NOT_FOUND");
    JobSeekerId inactive = newSeeker();
    profilesUpstream.put(
        FakeUpstreamSeekerProfileReader.profile(inactive, "DEACTIVATED", 1L, null));
    assertThat(commands.send(new ApplyToJob(job, seekerActor(inactive))).error().code())
        .isEqualTo("APPLICATION_TRACKING_SEEKER_NOT_ACTIVE");
    profilesUpstream.put(FakeUpstreamSeekerProfileReader.profile(seeker, "ACTIVE", 2L, null));

    ApplicationId id = apply(seeker, job);

    Map<String, Object> row =
        jdbc.sql(
                "SELECT resume_document_id, employer_name FROM application_tracking.application"
                    + " WHERE id = ?")
            .param(1, id.value())
            .query()
            .singleRow();
    assertThat(row.get("resume_document_id")).isNull();
    assertThat(row.get("employer_name")).isNull();
  }
}
