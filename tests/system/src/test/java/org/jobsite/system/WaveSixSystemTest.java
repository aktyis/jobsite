package org.jobsite.system;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.contracts.api.JobPostingModerationApi;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.jobsite.system.support.CvFiles;
import org.jobsite.system.support.JobPostingFixtures;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestTemplate;

/**
 * Wave 6a: BC-13 application tracking running for real in the host. Applications are made and
 * reviewed over REST with the real security filter chain; #40/#41/#42 travel through the real relay
 * to the real BC-10 and BC-11 inboxes; the CV link is signed by the real BC-03 DocumentStore; the
 * seeker lifecycle (#9, #48, #8) reaches the real BC-13 inbox. BC-12 is not built, so its stand-in
 * still acks the deletion saga.
 */
class WaveSixSystemTest extends JobPostingFixtures {

  private static final String APPLICATIONS = "/api/v1/job-seekers/me/applications";
  private static final String EMPLOYER_APPLICATIONS = "/api/v1/employer-applications";

  @Autowired JobPostingModerationApi moderation;

  // ---------------------------------------------------------------- apply -> BC-10 / BC-11

  @Test
  @DisplayName(
      "T-SYS-84 BC-13 -> BC-10 -> BC-11 a matchable, consenting seeker applies over REST (201 SUBMITTED, a second apply is 409); #40 JobApplied is PROCESSED by BC-10 (JOB_APPLIED activity, job-bound #37 APPLIED) and by BC-11 (match_outcome with applied_at, one behaviour signal); the seeker lists and reads the application, an employer and an anonymous caller cannot apply (403/401)")
  void applyReachesActivityAndMatching() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    UUID job = givenActivePosting(acme, postingBody(codes, "Applied Engineer", codes.skillA()));
    Login seeker = givenMatchableSeeker(codes);
    UUID seekerId = seeker.id().value();
    consent(seeker, true);
    awaitMatch(seekerId, job);

    ResponseEntity<String> applied = apply(seeker, job);
    assertThat(applied.getStatusCode().value()).as(applied.getBody()).isEqualTo(201);
    JsonNode created = body(applied);
    assertThat(created.path("outcome").asText()).isEqualTo("SUBMITTED");
    UUID application = UUID.fromString(created.path("applicationId").asText());
    assertThat(applicationStatus(application)).isEqualTo("SUBMITTED");
    assertThat(apply(seeker, job).getStatusCode().value()).as("second apply").isEqualTo(409);

    // #40 is PROCESSED by BC-10 and BC-11
    UUID jobApplied = single(outboxEvents("application_tracking", "JobApplied", application));
    await(Duration.ofSeconds(30))
        .untilAsserted(() -> allProcessed("activity_tracking", jobApplied));
    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("matching", jobApplied));
    assertThat(
            rows(
                "SELECT actor_id, subject_seeker_id, activity_type FROM"
                    + " activity_tracking.activity_record WHERE source_event_id = ?",
                jobApplied))
        .as("BC-10 activity of #40")
        .hasSize(1);
    // BC-10's job-bound #37 APPLIED reaches BC-11 as a behaviour signal
    await(Duration.ofSeconds(30))
        .until(() ->
            count("SELECT count(*) FROM matching.behavior_signal WHERE job_seeker_id = ?", seekerId)
                == 1);
    assertThat(
            count(
                "SELECT count(*) FROM matching.behavior_signal WHERE job_seeker_id = ?"
                    + " AND job_posting_id = ? AND signal_count = 1",
                seekerId,
                job))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM matching.match_outcome WHERE job_seeker_id = ?"
                    + " AND job_posting_id = ? AND application_id = ? AND applied_at IS NOT NULL",
                seekerId,
                job,
                application))
        .isOne();

    // REST: list and detail of the seeker's own application
    ResponseEntity<String> list = get(APPLICATIONS, seekerHeader(seeker));
    assertThat(list.getStatusCode().value()).as(list.getBody()).isEqualTo(200);
    assertThat(body(list).path("items")).hasSize(1);
    ResponseEntity<String> detail = get(APPLICATIONS + "/" + application, seekerHeader(seeker));
    assertThat(detail.getStatusCode().value()).as(detail.getBody()).isEqualTo(200);
    assertThat(body(detail).path("status").asText()).isEqualTo("SUBMITTED");
    assertThat(body(detail).path("jobPostingId").asText()).isEqualTo(job.toString());

    // Authz
    assertThat(
            postJson(APPLICATIONS, Map.of("jobPostingId", job), acme.stub())
                .getStatusCode()
                .value())
        .isEqualTo(403);
    assertThat(postJson(APPLICATIONS, Map.of("jobPostingId", job), null).getStatusCode().value())
        .isEqualTo(401);
    assertNoBadInboxRows(List.of(application, seekerId, job));
  }

  // ---------------------------------------------------------------- employer review

  @Test
  @DisplayName(
      "T-SYS-85 BC-13 employer review: the owner lists the applications of the own posting, opens one (SUBMITTED to VIEWED, #41 PROCESSED by BC-10) and gets the frozen profile without name or contact plus a CV link that the real DocumentStore serves (the uploaded PDF); SHORTLISTED publishes #41, HIRED publishes #41 then #42 CandidateHired which BC-11 stores as score_at_hire; the seeker sees the status HIRED; a seeker cannot read the employer view (403), another employer gets 404, an anonymous caller 401")
  void employerOpensShortlistsAndHires() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    Employer other = givenActiveEmployer();
    UUID job = givenActivePosting(acme, postingBody(codes, "Hired Engineer", codes.skillA()));
    Login seeker = givenMatchableSeeker(codes);
    UUID seekerId = seeker.id().value();
    byte[] pdf = CvFiles.englishCv();
    uploadCv(seeker, pdf);
    consent(seeker, true);
    awaitMatch(seekerId, job);
    UUID application = applicationOf(apply(seeker, job));

    // list (own posting), authz
    ResponseEntity<String> listed =
        get(EMPLOYER_APPLICATIONS + "?jobPostingId=" + job, acme.stub());
    assertThat(listed.getStatusCode().value()).as(listed.getBody()).isEqualTo(200);
    assertThat(ids(body(listed), "applicationId")).containsExactly(application);
    assertThat(listed.getBody()).doesNotContain("Lina").doesNotContain("Haddad");
    assertThat(get(EMPLOYER_APPLICATIONS, seekerHeader(seeker)).getStatusCode().value())
        .isEqualTo(403);
    assertThat(get(EMPLOYER_APPLICATIONS, null).getStatusCode().value()).isEqualTo(401);
    String openPath = EMPLOYER_APPLICATIONS + "/" + application + "/open";
    assertThat(postJson(openPath, null, seekerHeader(seeker)).getStatusCode().value())
        .isEqualTo(403);
    assertThat(postJson(openPath, null, other.stub()).getStatusCode().value())
        .as("another employer")
        .isEqualTo(404);
    assertThat(applicationStatus(application)).isEqualTo("SUBMITTED");

    // open: VIEWED, frozen profile, CV link
    ResponseEntity<String> opened = postJson(openPath, null, acme.stub());
    assertThat(opened.getStatusCode().value()).as(opened.getBody()).isEqualTo(200);
    JsonNode view = body(opened);
    assertThat(view.path("status").asText()).isEqualTo("VIEWED");
    assertThat(view.path("jobSeekerId").asText()).isEqualTo(seekerId.toString());
    assertThat(view.path("profileSnapshot").path("skills")).isNotEmpty();
    assertThat(opened.getBody())
        .doesNotContain("Lina")
        .doesNotContain("Haddad")
        .doesNotContain(seeker.email())
        .doesNotContain(seeker.mobile());
    String link = view.path("resumeUrl").asText(null);
    assertThat(link).as("resumeUrl in %s", opened.getBody()).isNotBlank();
    // BC-03 signs a storage URL (MinIO presigned GET); fetch it as given, without re-encoding
    URI uri = URI.create(link);
    ResponseEntity<byte[]> cv = new RestTemplate().getForEntity(uri, byte[].class);
    assertThat(cv.getStatusCode().value()).as("GET %s", link).isEqualTo(200);
    assertThat(cv.getBody()).isEqualTo(pdf);
    assertThat(statusEvents(application)).hasSize(1); // SUBMITTED -> VIEWED
    UUID viewedEvent = statusEvents(application).get(0);
    await(Duration.ofSeconds(30))
        .untilAsserted(() -> allProcessed("activity_tracking", viewedEvent));
    assertThat(postJson(openPath, null, acme.stub()).getStatusCode().value())
        .as("open is idempotent")
        .isEqualTo(200);
    assertThat(statusEvents(application)).as("no second #41 for the same open").hasSize(1);

    // SHORTLISTED then HIRED
    assertThat(changeStatus(application, "SHORTLISTED", acme).getStatusCode().value())
        .isEqualTo(204);
    assertThat(statusEvents(application)).hasSize(2);
    assertThat(changeStatus(application, "HIRED", acme).getStatusCode().value()).isEqualTo(204);
    assertThat(statusEvents(application)).hasSize(3);
    UUID hired = single(outboxEvents("application_tracking", "CandidateHired", application));
    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("matching", hired));
    assertThat(
            count(
                "SELECT count(*) FROM matching.match_outcome WHERE job_seeker_id = ?"
                    + " AND job_posting_id = ? AND hired_at IS NOT NULL"
                    + " AND score_at_hire IS NOT NULL",
                seekerId,
                job))
        .isOne();
    for (UUID event : statusEvents(application)) {
      await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("activity_tracking", event));
    }
    ResponseEntity<String> mine = get(APPLICATIONS + "/" + application, seekerHeader(seeker));
    assertThat(body(mine).path("status").asText()).isEqualTo("HIRED");
    assertThat(changeStatus(application, "REJECTED", acme).getStatusCode().is4xxClientError())
        .as("HIRED is final")
        .isTrue();
    assertNoBadInboxRows(List.of(application, seekerId, job));
  }

  // ---------------------------------------------------------------- closure (#28)

  @Test
  @DisplayName(
      "T-SYS-86 BC-07 -> BC-13 #28 JobSuspended: moderation suspends the job, the real BC-13 inbox handler registers the closure, the closure worker closes the open application (SUBMITTED to CLOSED) and publishes #41 which BC-10 PROCESSES; the seeker sees CLOSED; an application already HIRED or WITHDRAWN would stay untouched")
  void suspendedJobClosesOpenApplications() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    UUID job = givenActivePosting(acme, postingBody(codes, "Suspended Engineer", codes.skillA()));
    Login seeker = givenMatchableSeeker(codes);
    Login withdrawer = givenMatchableSeeker(codes);
    UUID open = applicationOf(apply(seeker, job));
    UUID withdrawn = applicationOf(apply(withdrawer, job));
    ResponseEntity<String> w =
        postJson(APPLICATIONS + "/" + withdrawn + "/withdrawal", null, seekerHeader(withdrawer));
    assertThat(w.getStatusCode().value()).as(w.getBody()).isEqualTo(204);

    Result<Void> suspended =
        moderation.suspend(
            new JobPostingId(job), admin(), JobSuspensionReason.POLICY_VIOLATION, "note");
    assertThat(suspended.isSuccess()).as("suspend").isTrue();
    UUID event = single(outboxEvents("job_posting", "JobSuspended", job));
    await(Duration.ofSeconds(30))
        .until(() ->
            "PROCESSED"
                .equals(
                    inboxStatus(
                        "application_tracking", event, "application-tracking.OnJobSuspended")));
    await(Duration.ofSeconds(30)).until(() -> "CLOSED".equals(applicationStatus(open)));
    assertThat(applicationStatus(withdrawn)).isEqualTo("WITHDRAWN");
    UUID closed = single(statusEvents(open));
    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("activity_tracking", closed));
    assertThat(statusEvents(withdrawn)).as("#41 of the withdrawal only").hasSize(1);
    ResponseEntity<String> mine = get(APPLICATIONS + "/" + open, seekerHeader(seeker));
    assertThat(body(mine).path("status").asText()).isEqualTo("CLOSED");
    assertNoBadInboxRows(List.of(open, withdrawn, job));
  }

  // ---------------------------------------------------------------- hide / show (#9, #48)

  @Test
  @DisplayName(
      "T-SYS-87 BC-04 -> BC-13 #9/#48: a deactivated seeker's applications vanish for the employer (list is empty, open is 404) and show again after the reactivation; both events are PROCESSED by the real BC-13 inbox handlers")
  void deactivationHidesApplicationsAndReactivationShowsThem() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    UUID job = givenActivePosting(acme, postingBody(codes, "Hidden Engineer", codes.skillA()));
    Login seeker = givenMatchableSeeker(codes);
    UUID seekerId = seeker.id().value();
    UUID application = applicationOf(apply(seeker, job));
    String list = EMPLOYER_APPLICATIONS + "?jobPostingId=" + job;
    assertThat(ids(body(get(list, acme.stub())), "applicationId")).containsExactly(application);

    ResponseEntity<String> deactivated =
        postJson(
            "/api/v1/job-seekers/me/deactivation",
            Map.of("confirmed", true, "reason", "taking a break"),
            seekerHeader(seeker));
    assertThat(deactivated.getStatusCode().value()).as(deactivated.getBody()).isEqualTo(204);
    UUID hide = single(outboxEvents("job_seeker_profile", "JobSeekerDeactivated", seekerId));
    await(Duration.ofSeconds(30))
        .until(() ->
            "PROCESSED"
                .equals(
                    inboxStatus(
                        "application_tracking",
                        hide,
                        "application-tracking.OnJobSeekerDeactivated")));
    assertThat(ids(body(get(list, acme.stub())), "applicationId")).isEmpty();
    assertThat(
            postJson(EMPLOYER_APPLICATIONS + "/" + application + "/open", null, acme.stub())
                .getStatusCode()
                .value())
        .isEqualTo(404);

    // The kernel clock is frozen in system tests; #48 must be strictly newer than #9 (guard)
    clock.advance(Duration.ofSeconds(5));
    ResponseEntity<String> reactivated =
        postJson("/api/v1/job-seekers/me/reactivation", null, seekerHeader(seeker));
    assertThat(reactivated.getStatusCode().value()).as(reactivated.getBody()).isEqualTo(204);
    UUID show = single(outboxEvents("job_seeker_profile", "JobSeekerReactivated", seekerId));
    await(Duration.ofSeconds(30))
        .until(() ->
            "PROCESSED"
                .equals(
                    inboxStatus(
                        "application_tracking",
                        show,
                        "application-tracking.OnJobSeekerReactivated")));
    assertThat(ids(body(get(list, acme.stub())), "applicationId")).containsExactly(application);
    assertThat(
            postJson(EMPLOYER_APPLICATIONS + "/" + application + "/open", null, acme.stub())
                .getStatusCode()
                .value())
        .isEqualTo(200);
    assertNoBadInboxRows(List.of(application, seekerId, job));
  }

  // ---------------------------------------------------------------- AccountDeletion (#8 -> #46
  // APP)

  @Test
  @DisplayName(
      "T-SYS-88 T-SAGA-AccountDeletion-17/23 #8 with the real BC-13: the seeker's applications are anonymised (no seeker id, snapshot or CV reference, purged flag), the snapshot rows are gone, the tombstone exists, #46(APP) is published once from the BC-13 outbox and the saga completes with 7 acks; the employer no longer lists or opens the application; a control seeker's application is untouched")
  void seekerPurgeInBcThirteen() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    UUID job = givenActivePosting(acme, postingBody(codes, "Purged Engineer", codes.skillA()));
    Login seeker = givenMatchableSeeker(codes);
    Login control = givenMatchableSeeker(codes);
    UUID seekerId = seeker.id().value();
    UUID application = applicationOf(apply(seeker, job));
    UUID kept = applicationOf(apply(control, job));
    UUID snapshot =
        jdbc.sql("SELECT snapshot_id FROM application_tracking.application WHERE id = :a")
            .param("a", application)
            .query(UUID.class)
            .single();
    assertThat(snapshot).isNotNull();

    ResponseEntity<String> accepted =
        postJson(
            "/api/v1/job-seekers/me/deletion-request",
            Map.of("confirmed", true),
            seekerHeader(seeker));
    assertThat(accepted.getStatusCode().value()).as(accepted.getBody()).isEqualTo(202);
    await(Duration.ofSeconds(30)).until(() -> ackContexts(seekerId).contains("APP"));
    clock.advance(Duration.ofMinutes(61));
    await(Duration.ofSeconds(40))
        .untilAsserted(() -> {
          assertThat(seekerStatus(seeker.id())).isEqualTo("DELETED");
          assertThat(ackContexts(seekerId))
              .containsExactlyInAnyOrder("CVA", "MR", "JD", "ACT", "APP", "DLS", "IAM");
        });

    Map<String, Object> row =
        rows(
                "SELECT job_seeker_id, snapshot_id, resume_document_id, purged"
                    + " FROM application_tracking.application WHERE id = ?",
                application)
            .get(0);
    assertThat(row.get("job_seeker_id")).isNull();
    assertThat(row.get("snapshot_id")).isNull();
    assertThat(row.get("resume_document_id")).isNull();
    assertThat(row.get("purged")).isEqualTo(true);
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.profile_snapshot WHERE id = ?",
                snapshot))
        .isZero();
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.purged_seeker WHERE job_seeker_id = ?",
                seekerId))
        .isOne();
    assertThat(outboxEvents("application_tracking", "SeekerDataPurged", seekerId)).hasSize(1);
    assertThat(
            ids(
                body(get(EMPLOYER_APPLICATIONS + "?jobPostingId=" + job, acme.stub())),
                "applicationId"))
        .containsExactly(kept);
    assertThat(
            postJson(EMPLOYER_APPLICATIONS + "/" + application + "/open", null, acme.stub())
                .getStatusCode()
                .value())
        .isEqualTo(404);

    // The control seeker keeps snapshot and seeker id
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.application WHERE id = ?"
                    + " AND job_seeker_id IS NOT NULL AND snapshot_id IS NOT NULL AND NOT purged",
                kept))
        .isOne();
    assertNoBadInboxRows(List.of(application, kept, seekerId, job));
  }

  // ---------------------------------------------------------------- helpers

  /** A seeker whose level 2 (education, skills, address) is complete, so BC-09 publishes #12. */
  private Login givenMatchableSeeker(Codes codes) throws Exception {
    Login seeker = givenActiveSeeker();
    String h = seekerHeader(seeker);
    section(
        h,
        "EDUCATION",
        Map.of(
            "entries",
            List.of(
                Map.of(
                    "educationLevel", codes.education(),
                    "fieldOfStudy", "Computer Science",
                    "institution", "Birzeit University",
                    "startDate", "2015-09-01",
                    "endDate", "2019-06-30"))));
    section(
        h,
        "SKILLS",
        Map.of(
            "entries",
            List.of(
                Map.of(
                    "skillCode", codes.skillA(), "importance", "PRIMARY", "skillType", "HARD"))));
    section(
        h,
        "EXPERIENCE",
        Map.of(
            "entries",
            List.of(
                Map.of(
                    "company",
                    "Acme",
                    "occupationCode",
                    codes.occupation(),
                    "roleTitle",
                    "Developer",
                    "from",
                    "2019-07",
                    "to",
                    "2024-07"))));
    section(
        h,
        "ADDRESSES",
        Map.of(
            "current",
            Map.of(
                "governorate", "PS-RBH", "locality", codes.locality(), "line", "Main street 1")));
    ResponseEntity<String> level2 =
        postJson("/api/v1/job-seekers/me/onboarding-levels/2/completion", null, h);
    assertThat(level2.getStatusCode().value()).as(level2.getBody()).isEqualTo(200);
    assertThat(body(level2).path("eligibleForMatching").asBoolean()).isTrue();
    return seeker;
  }

  private void section(String header, String name, Object body) {
    ResponseEntity<String> r = putJson("/api/v1/job-seekers/me/sections/" + name, body, header);
    assertThat(r.getStatusCode().value()).as("%s: %s", name, r.getBody()).isEqualTo(200);
  }

  private void consent(Login seeker, boolean given) {
    ResponseEntity<String> r =
        putJson(
            "/api/v1/job-seekers/me/behavior-consent",
            Map.of("consentGiven", given),
            seekerHeader(seeker));
    assertThat(r.getStatusCode().value()).as(r.getBody()).isEqualTo(200);
  }

  private ResponseEntity<String> apply(Login seeker, UUID job) {
    return postJson(APPLICATIONS, Map.of("jobPostingId", job), seekerHeader(seeker));
  }

  private UUID applicationOf(ResponseEntity<String> applied) throws Exception {
    assertThat(applied.getStatusCode().value()).as(applied.getBody()).isEqualTo(201);
    return UUID.fromString(body(applied).path("applicationId").asText());
  }

  private ResponseEntity<String> changeStatus(UUID application, String status, Employer employer) {
    return putJson(
        EMPLOYER_APPLICATIONS + "/" + application + "/status",
        Map.of("status", status),
        employer.stub());
  }

  private String applicationStatus(UUID application) {
    List<String> s =
        jdbc.sql("SELECT status FROM application_tracking.application WHERE id = :a")
            .param("a", application)
            .query(String.class)
            .list();
    return s.isEmpty() ? null : s.get(0);
  }

  /** The #41 events of the application in raise order. */
  private List<UUID> statusEvents(UUID application) {
    return outboxEvents("application_tracking", "ApplicationStatusChanged", application);
  }

  private static List<UUID> ids(JsonNode page, String field) {
    List<UUID> out = new ArrayList<>();
    for (JsonNode n : page.path("items")) {
      out.add(UUID.fromString(n.path(field).asText()));
    }
    return out;
  }

  private void awaitMatch(UUID seekerId, UUID job) {
    await(Duration.ofSeconds(40))
        .untilAsserted(() ->
            assertThat(
                    jdbc.sql(
                            "SELECT state FROM matching.match WHERE job_seeker_id = :s"
                                + " AND job_posting_id = :j")
                        .param("s", seekerId)
                        .param("j", job)
                        .query(String.class)
                        .list())
                .containsExactly("ABOVE_THRESHOLD"));
    await(Duration.ofSeconds(30))
        .until(() ->
            count(
                    "SELECT count(*) FROM matching.seeker_matching_view"
                        + " WHERE job_seeker_id = ? AND behavior_consent",
                    seekerId)
                == 1);
  }

  private void uploadCv(Login seeker, byte[] pdf) {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.MULTIPART_FORM_DATA);
    headers.set(STUB_HEADER, seekerHeader(seeker));
    HttpHeaders fileHeaders = new HttpHeaders();
    fileHeaders.setContentType(MediaType.APPLICATION_PDF);
    fileHeaders.setContentDispositionFormData("file", "cv.pdf");
    LinkedMultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
    form.add("file", new HttpEntity<>(pdf, fileHeaders));
    ResponseEntity<String> uploaded =
        http.exchange(
            "/api/v1/job-seekers/me/resume",
            HttpMethod.POST,
            new HttpEntity<>(form, headers),
            String.class);
    assertThat(uploaded.getStatusCode().value()).as(uploaded.getBody()).isEqualTo(201);
  }

  private AdminId admin() {
    String header = adminHeader();
    return new AdminId(UUID.fromString(header.substring(0, header.indexOf(';'))));
  }

  /** No module's inbox holds a REJECTED/FAILED/DEAD row of these aggregates (other tests may). */
  private void assertNoBadInboxRows(List<UUID> aggregates) {
    String in =
        aggregates.stream()
            .map(id -> "'" + id + "'")
            .collect(java.util.stream.Collectors.joining(","));
    for (String schema :
        List.of("application_tracking", "activity_tracking", "matching", "job_seeker_profile")) {
      assertThat(
              count(
                  "SELECT count(*) FROM "
                      + schema
                      + ".inbox WHERE status IN ('REJECTED', 'FAILED', 'DEAD')"
                      + " AND aggregate_id IN ("
                      + in
                      + ")"))
          .as("%s inbox rows REJECTED/FAILED/DEAD of %s", schema, aggregates)
          .isZero();
    }
  }

  /** At least one consumer row for the event in the schema, and every row PROCESSED. */
  private void allProcessed(String schema, UUID eventId) {
    List<String> statuses =
        jdbc.sql("SELECT status FROM " + schema + ".inbox WHERE event_id = :e")
            .param("e", eventId)
            .query(String.class)
            .list();
    assertThat(statuses).as("%s inbox rows of %s", schema, eventId).isNotEmpty();
    assertThat(statuses).as("%s inbox rows of %s", schema, eventId).containsOnly("PROCESSED");
  }

  private List<String> ackContexts(UUID seekerId) {
    return jdbc.sql(
            "SELECT context FROM job_seeker_profile.account_deletion_ack WHERE job_seeker_id = :s")
        .param("s", seekerId)
        .query(String.class)
        .list();
  }

  private static <T> T single(List<T> list) {
    assertThat(list).hasSize(1);
    return list.get(0);
  }
}
