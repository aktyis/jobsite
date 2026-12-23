package org.jobsite.system;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.contracts.events.CandidateAddedToTalentPool;
import org.jobsite.system.support.CvFiles;
import org.jobsite.system.support.JobPostingFixtures;
import org.jobsite.system.support.SampleFiles;
import org.jobsite.system.support.UpstreamStandIns.PublishAsMatching;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;

/**
 * Wave 4: BC-09 cv-job-analysis and BC-10 activity-tracking running for real in the host, with
 * BC-04, BC-07, BC-03 and the kernel relay and inbox. Every consumer is asserted PROCESSED (never
 * merely present), so a REJECTED or DEAD row cannot hide.
 */
class WaveFourSystemTest extends JobPostingFixtures {

  // ---------------------------------------------------------------- BC-04 -> BC-09 -> BC-04

  @Test
  @DisplayName(
      "T-SYS-70 BC-04->BC-09->BC-04 a seeker uploads a PDF CV over REST: #3 ResumeUploaded is PROCESSED by the real BC-09 (text extracted by BC-03), a PARSED parsed_resume with extracted SKILL fields, #10 ResumeParsed in the BC-09 outbox; BC-04 processes #10 (PROCESSED) and GET /me/parse-suggestions lists the pending suggestions of the current resume")
  void uploadedCvIsParsedIntoPendingSuggestions() throws Exception {
    Login seeker = givenActiveSeeker();
    UUID seekerId = seeker.id().value();

    uploadCv(seeker, CvFiles.englishCv());

    UUID uploaded = single(outboxEvents("job_seeker_profile", "ResumeUploaded", seekerId));
    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("cv_job_analysis", uploaded));
    await(Duration.ofSeconds(30))
        .untilAsserted(
            () -> assertThat(parsedResumeStatus(seekerId)).as("parsed_resume").isEqualTo("PARSED"));
    assertThat(
            count(
                "SELECT count(*) FROM cv_job_analysis.extracted_field f JOIN"
                    + " cv_job_analysis.parsed_resume p ON p.id = f.parsed_resume_id"
                    + " WHERE p.job_seeker_id = ? AND f.section = 'SKILL'",
                seekerId))
        .isGreaterThanOrEqualTo(3);

    UUID parsed = single(outboxEvents("cv_job_analysis", "ResumeParsed", seekerId));
    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("job_seeker_profile", parsed));
    await(Duration.ofSeconds(30))
        .untilAsserted(() ->
            assertThat(
                    count(
                        "SELECT count(*) FROM job_seeker_profile.profile_suggestion"
                            + " WHERE job_seeker_id = ?",
                        seekerId))
                .isGreaterThanOrEqualTo(3));

    ResponseEntity<String> suggestions =
        get("/api/v1/job-seekers/me/parse-suggestions", seekerHeader(seeker));
    assertThat(suggestions.getStatusCode().value()).as(suggestions.getBody()).isEqualTo(200);
    JsonNode body = body(suggestions);
    assertThat(body.path("parseFailed").asBoolean()).isFalse();
    List<String> sections = new java.util.ArrayList<>();
    body.path("fields").forEach(f -> sections.add(f.path("section").asText()));
    assertThat(sections).contains("SKILL", "EXPERIENCE", "EDUCATION");
  }

  @Test
  @DisplayName(
      "T-SYS-71 whole-system effect of the real BC-09: a CV without any section heading (the T-SYS-33 one-word PDF) is parsed to a terminal state (no field, no dead letter): every BC-09 and BC-04 inbox row of the #3/#10/#11 journey is PROCESSED")
  void headinglessCvEndsCleanly() {
    Login seeker = givenActiveSeeker();
    UUID seekerId = seeker.id().value();

    uploadCv(seeker, SampleFiles.pdf("cv"));

    UUID uploaded = single(outboxEvents("job_seeker_profile", "ResumeUploaded", seekerId));
    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("cv_job_analysis", uploaded));
    await(Duration.ofSeconds(30))
        .untilAsserted(() -> assertThat(parsedResumeStatus(seekerId)).isIn("PARSED", "FAILED"));
    List<UUID> results =
        jdbc.sql(
                "SELECT event_id FROM cv_job_analysis.outbox WHERE aggregate_id = :a"
                    + " AND event_type IN ('ResumeParsed', 'ResumeParsingFailed')")
            .param("a", seekerId.toString())
            .query(UUID.class)
            .list();
    assertThat(results).hasSize(1);
    await(Duration.ofSeconds(30))
        .untilAsserted(() -> allProcessed("job_seeker_profile", results.get(0)));
  }

  // ---------------------------------------------------------------- BC-07 -> BC-10, BC-09

  @Test
  @DisplayName(
      "T-SYS-72 BC-07->BC-10/BC-09 one published posting: #22 JobPublished is PROCESSED by BC-10 (an activity_record JOB_PUBLISHED with source_event_id = the #22 id) and by BC-09 (job_analysis row for the posting, #13 JobRequirementProfileUpdated in the BC-09 outbox); redelivery records nothing twice")
  void publishedPostingIsTrackedAndAnalysed() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    UUID posting =
        givenActivePosting(acme, postingBody(codes, "Backend Developer", codes.skillA()));
    UUID published = single(outboxEvents("job_posting", "JobPublished", posting));

    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("activity_tracking", published));
    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("cv_job_analysis", published));
    assertThat(
            count(
                "SELECT count(*) FROM activity_tracking.activity_record"
                    + " WHERE source_event_id = ? AND activity_type = 'JOB_PUBLISHED'",
                published))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM cv_job_analysis.job_analysis WHERE job_posting_id = ?",
                posting))
        .isOne();
    UUID analysed =
        single(outboxEvents("cv_job_analysis", "JobRequirementProfileUpdated", posting));
    assertThat(analysed).isNotNull();

    // The real relay and inbox deduplicate a redelivered #22: still one effect per module
    jdbc.sql(
            "UPDATE job_posting.outbox SET status = 'PENDING', next_attempt_at = NULL,"
                + " published_at = NULL WHERE event_id = :e")
        .param("e", published)
        .update();
    await(Duration.ofSeconds(20))
        .until(() ->
            "PUBLISHED"
                .equals(
                    jdbc.sql("SELECT status FROM job_posting.outbox WHERE event_id = :e")
                        .param("e", published)
                        .query(String.class)
                        .single()));
    org.awaitility.Awaitility.await()
        .during(Duration.ofSeconds(2))
        .atMost(Duration.ofSeconds(6))
        .until(() ->
            count(
                    "SELECT count(*) FROM activity_tracking.activity_record"
                        + " WHERE source_event_id = ?",
                    published)
                == 1);
    assertThat(outboxEvents("cv_job_analysis", "JobRequirementProfileUpdated", posting)).hasSize(1);
  }

  // ---------------------------------------------------------------- consent -> signal -> purge

  @Test
  @DisplayName(
      "T-SYS-73 T-SAGA-AccountDeletion-13/16/20 consent #47 -> behaviour signal #37 -> AccountDeletion with the real CVA and ACT: consent reaches BC-10 (PROCESSED); a talent-pool event creates one queued #37 for the consenting seeker only; after the deletion request and the IAM grace, BC-09 and BC-10 both ack #46 (7 acks, process COMPLETED), BC-09 holds no row of the seeker but a tombstone, BC-10 holds no identifying activity and its queued #37 rows are deleted from its outbox, a control seeker keeps all of it; a late signal for the purged seeker creates nothing")
  void consentedSignalAndCvArePurged() throws Exception {
    Login seeker = givenActiveSeeker();
    Login control = givenActiveSeeker();
    UUID seekerId = seeker.id().value();
    UUID controlId = control.id().value();
    for (Login l : List.of(seeker, control)) {
      uploadCv(l, CvFiles.englishCv());
      ResponseEntity<String> consent =
          putJson(
              "/api/v1/job-seekers/me/behavior-consent",
              Map.of("consentGiven", true),
              seekerHeader(l));
      assertThat(consent.getStatusCode().value()).as(consent.getBody()).isEqualTo(200);
    }
    for (Login l : List.of(seeker, control)) {
      UUID changed =
          single(outboxEvents("job_seeker_profile", "BehaviorConsentChanged", l.id().value()));
      await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("activity_tracking", changed));
      await(Duration.ofSeconds(30))
          .untilAsserted(() -> assertThat(parsedResumeStatus(l.id().value())).isEqualTo("PARSED"));
      publish(
          new PublishAsMatching(
              new CandidateAddedToTalentPool(
                  UUID.randomUUID(), new EmployerId(UUID.randomUUID()), jobSeekerId(l))),
          UUID.randomUUID());
    }
    for (Login l : List.of(seeker, control)) {
      await(Duration.ofSeconds(30))
          .untilAsserted(() -> assertThat(queuedSignals(l.id().value())).isEqualTo(1));
      assertThat(
              count(
                  "SELECT count(*) FROM activity_tracking.activity_record"
                      + " WHERE subject_seeker_id = ?",
                  l.id().value()))
          .isGreaterThanOrEqualTo(1);
    }

    // When the seeker confirms the deletion and the IAM grace passes
    ResponseEntity<String> accepted =
        postJson(
            "/api/v1/job-seekers/me/deletion-request",
            Map.of("confirmed", true),
            seekerHeader(seeker));
    assertThat(accepted.getStatusCode().value()).as(accepted.getBody()).isEqualTo(202);
    await(Duration.ofSeconds(30))
        .until(() -> ackContexts(seekerId).containsAll(List.of("CVA", "ACT")));
    clock.advance(Duration.ofMinutes(61));
    await(Duration.ofSeconds(40))
        .untilAsserted(() -> {
          assertThat(seekerStatus(seeker.id())).isEqualTo("DELETED");
          assertThat(ackContexts(seekerId))
              .containsExactlyInAnyOrder("CVA", "MR", "JD", "ACT", "APP", "DLS", "IAM");
        });

    // Then the real BC-09 purge: no seeker data, a tombstone, the ack from its own outbox
    assertThat(
            count(
                "SELECT count(*) FROM cv_job_analysis.parsed_resume WHERE job_seeker_id = ?",
                seekerId))
        .isZero();
    assertThat(
            count(
                "SELECT count(*) FROM cv_job_analysis.seeker_analysis WHERE job_seeker_id = ?",
                seekerId))
        .isZero();
    assertThat(
            count(
                "SELECT count(*) FROM cv_job_analysis.purged_seeker WHERE job_seeker_id = ?",
                seekerId))
        .isOne();
    assertThat(outboxEvents("cv_job_analysis", "SeekerDataPurged", seekerId)).hasSize(1);

    // ... and the real BC-10 purge: queued #37 rows deleted, no identifying activity, one ack
    assertThat(queuedSignals(seekerId)).isZero();
    assertThat(
            count(
                "SELECT count(*) FROM activity_tracking.activity_record"
                    + " WHERE (actor_id = ? OR subject_seeker_id = ?) AND NOT anonymized",
                seekerId,
                seekerId))
        .isZero();
    assertThat(outboxEvents("activity_tracking", "SeekerDataPurged", seekerId)).hasSize(1);

    // The control seeker is untouched
    assertThat(queuedSignals(controlId)).isEqualTo(1);
    assertThat(
            count(
                "SELECT count(*) FROM cv_job_analysis.parsed_resume WHERE job_seeker_id = ?",
                controlId))
        .isOne();

    // A late signal for the purged seeker is dropped by both tombstones (T-SAGA-AccountDeletion-20)
    publish(
        new PublishAsMatching(
            new CandidateAddedToTalentPool(
                UUID.randomUUID(), new EmployerId(UUID.randomUUID()), jobSeekerId(seeker))),
        UUID.randomUUID());
    UUID late = latestEvent("matching");
    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("activity_tracking", late));
    org.awaitility.Awaitility.await()
        .during(Duration.ofSeconds(3))
        .atMost(Duration.ofSeconds(8))
        .until(() ->
            queuedSignals(seekerId) == 0
                && count(
                        "SELECT count(*) FROM activity_tracking.activity_record"
                            + " WHERE subject_seeker_id = ? AND NOT anonymized",
                        seekerId)
                    == 0);
    assertThat(
            count(
                "SELECT count(*) FROM activity_tracking.inbox WHERE status NOT IN"
                    + " ('PROCESSED', 'PENDING', 'IN_PROGRESS')"))
        .as("no REJECTED/FAILED/DEAD row in BC-10's inbox")
        .isZero();
  }

  // ---------------------------------------------------------------- helpers

  private static JobSeekerId jobSeekerId(Login l) {
    return JobSeekerId.forUserAccount(l.id());
  }

  private UUID latestEvent(String schema) {
    return jdbc.sql("SELECT event_id FROM " + schema + ".outbox ORDER BY position DESC LIMIT 1")
        .query(UUID.class)
        .single();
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

  private String parsedResumeStatus(UUID seekerId) {
    List<String> s =
        jdbc.sql("SELECT status FROM cv_job_analysis.parsed_resume WHERE job_seeker_id = :s")
            .param("s", seekerId)
            .query(String.class)
            .list();
    return s.isEmpty() ? null : s.get(0);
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

  private long queuedSignals(UUID seekerId) {
    return count(
        "SELECT count(*) FROM activity_tracking.outbox"
            + " WHERE event_type = 'BehaviorSignalRecorded' AND aggregate_id = ?",
        seekerId.toString());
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
