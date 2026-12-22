package org.jobsite.system;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.employer.contracts.api.EmployerAdminCommands;
import org.jobsite.jobposting.contracts.api.JobPostingModerationApi;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.jobsite.system.support.JobPostingFixtures;
import org.jobsite.system.support.UpstreamStandIns;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * Wave 3 — BC-07 job-posting with the real BC-05 (membership, #21d), BC-02 (taxonomy, #36) and the
 * BC-12 stand-in consumer of #28, all through the real outbox relay and inbox.
 */
class JobPostingSystemTest extends JobPostingFixtures {

  private static final String EMPLOYER_DEACTIVATED = "job-posting.EmployerDeactivatedSubscriber";
  private static final String TAXONOMY_UPDATED = "job-posting.TaxonomyUpdatedSubscriber";

  @Autowired EmployerAdminCommands employerAdmin;
  @Autowired JobPostingModerationApi moderation;

  @Test
  @DisplayName(
      "T-SYS-60 BC-07<->BC-05/BC-02 the real owner of an ACTIVE employer creates and publishes a posting over REST with codes from the real taxonomy: ACTIVE, #22 JobPublished in the job_posting outbox; another employer's owner gets no access (read, edit, publish); a draft with an unknown skill cannot be published")
  void ownerCreatesAndPublishes() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    Employer other = givenActiveEmployer();

    UUID posting =
        givenActivePosting(acme, postingBody(codes, "Backend Developer", codes.skillA()));

    assertThat(postingStatus(posting)).isEqualTo("ACTIVE");
    assertThat(
            jdbc.sql("SELECT employer_id FROM job_posting.job_posting WHERE id = :i")
                .param("i", posting)
                .query(UUID.class)
                .single())
        .isEqualTo(acme.employerId());
    UUID published = single(outboxEvents("job_posting", "JobPublished", posting));
    await(Duration.ofSeconds(20))
        .until(() ->
            "PUBLISHED"
                .equals(
                    jdbc.sql("SELECT status FROM job_posting.outbox WHERE event_id = :e")
                        .param("e", published)
                        .query(String.class)
                        .single()));

    // The owner reads it; another employer's owner is kept out
    assertThat(get("/api/v1/job-postings/" + posting, acme.stub()).getStatusCode().value())
        .isEqualTo(200);
    for (ResponseEntity<String> denied :
        java.util.List.of(
            get("/api/v1/job-postings/" + posting, other.stub()),
            putWithVersion(
                "/api/v1/job-postings/" + posting,
                postingBody(codes, "Hijack", codes.skillA()),
                other.stub(),
                1),
            postJson("/api/v1/job-postings/" + posting + "/pause", null, other.stub()))) {
      assertThat(denied.getStatusCode().value()).as(denied.getBody()).isIn(403, 404);
    }
    assertThat(postingStatus(posting)).isEqualTo("ACTIVE");

    // A code BC-02 does not know saves as a draft but cannot be published
    UUID unknownDraft = givenDraft(acme, postingBody(codes, "Bad skill", "NO-SUCH-SKILL"));
    ResponseEntity<String> unknown =
        postJson("/api/v1/job-postings/" + unknownDraft + "/publish", null, acme.stub());
    assertThat(unknown.getStatusCode().is4xxClientError()).as(unknown.getBody()).isTrue();
    assertThat(postingStatus(unknownDraft)).isEqualTo("DRAFT");
  }

  @Test
  @DisplayName(
      "T-SYS-61 SAGA-DC-1 deactivating an employer in BC-05 publishes #21d; BC-07's subscriber (inbox PROCESSED) schedules one pause task per ACTIVE posting, the worker pauses them (#25 JobPaused per posting, task DONE), a DRAFT of the same employer and the postings of another employer are untouched")
  void employerDeactivationPausesPostings() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    Employer bystander = givenActiveEmployer();
    UUID active1 = givenActivePosting(acme, postingBody(codes, "Active one", codes.skillA()));
    UUID active2 = givenActivePosting(acme, postingBody(codes, "Active two", codes.skillB()));
    UUID draft = givenDraft(acme, postingBody(codes, "Still a draft", codes.skillA()));
    UUID others = givenActivePosting(bystander, postingBody(codes, "Not affected", codes.skillA()));

    Result<Void> deactivated =
        employerAdmin.deactivate(
            new EmployerId(acme.employerId()), admin(), "system test deactivation");
    assertThat(deactivated.isSuccess()).as("deactivate").isTrue();

    UUID event = single(outboxEvents("employer", "EmployerDeactivated", acme.employerId()));
    await(Duration.ofSeconds(20))
        .until(() -> "PROCESSED".equals(inboxStatus("job_posting", event, EMPLOYER_DEACTIVATED)));
    await(Duration.ofSeconds(30))
        .untilAsserted(() -> {
          assertThat(postingStatus(active1)).isEqualTo("PAUSED");
          assertThat(postingStatus(active2)).isEqualTo("PAUSED");
          assertThat(
                  count(
                      "SELECT count(*) FROM job_posting.employer_pause_task"
                          + " WHERE employer_id = ? AND status = 'DONE'",
                      acme.employerId()))
              .isEqualTo(2);
        });
    assertThat(outboxEvents("job_posting", "JobPaused", active1)).hasSize(1);
    assertThat(outboxEvents("job_posting", "JobPaused", active2)).hasSize(1);
    assertThat(postingStatus(draft)).isEqualTo("DRAFT");
    assertThat(postingStatus(others)).isEqualTo("ACTIVE");
    assertThat(outboxEvents("job_posting", "JobPaused", others)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-SYS-62 BC-07<->BC-02 retiring a skill in a BC-02 release (#36) reaches BC-07's inbox (PROCESSED); the retired-code worker flags the posting that uses it (GET flaggedCodes) and not the one that does not; publishing a new draft that uses the retired skill is refused")
  void retiredSkillFlagsPostings() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    UUID uses = givenActivePosting(acme, postingBody(codes, "Uses A", codes.skillA()));
    UUID clean = givenActivePosting(acme, postingBody(codes, "Uses B", codes.skillB()));

    String admin = adminHeader();
    ResponseEntity<String> retire =
        postJson(
            "/api/v1/taxonomy-change-sets/current/retirements",
            Map.of("itemType", "SKILL", "code", codes.skillA()),
            admin);
    assertThat(retire.getStatusCode().value()).as(retire.getBody()).isEqualTo(201);
    UUID release = publishRelease(admin);

    await(Duration.ofSeconds(20))
        .until(() -> "PROCESSED".equals(inboxStatus("job_posting", release, TAXONOMY_UPDATED)));
    await(Duration.ofSeconds(30))
        .untilAsserted(() -> {
          JsonNode view = body(get("/api/v1/job-postings/" + uses, acme.stub()));
          assertThat(view.path("flaggedCodes").toString()).contains(codes.skillA());
        });
    assertThat(body(get("/api/v1/job-postings/" + clean, acme.stub())).path("flaggedCodes"))
        .isEmpty();

    // A new draft may still carry it; publishing it is refused (BC-07 reads BC-02 as of now)
    UUID draft = givenDraft(acme, postingBody(codes, "Retired skill", codes.skillA()));
    ResponseEntity<String> refused =
        postJson("/api/v1/job-postings/" + draft + "/publish", null, acme.stub());
    assertThat(refused.getStatusCode().is4xxClientError()).as(refused.getBody()).isTrue();
    assertThat(postingStatus(draft)).isEqualTo("DRAFT");
  }

  @Test
  @DisplayName(
      "T-SYS-63 #28 JobSuspended: BC-14's moderation call suspends an ACTIVE posting; the event carries the closed reason code and not the moderator's note, reaches the BC-12 stand-in's inbox (PROCESSED) through the real relay; the owner cannot resume it; reinstate publishes #22 again")
  void suspensionReachesDiscovery() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    UUID posting = givenActivePosting(acme, postingBody(codes, "To be suspended", codes.skillA()));

    Result<Void> suspended =
        moderation.suspend(
            new JobPostingId(posting),
            admin(),
            JobSuspensionReason.POLICY_VIOLATION,
            "SECRET-MODERATOR-NOTE");
    assertThat(suspended.isSuccess()).as("suspend").isTrue();

    assertThat(postingStatus(posting)).isEqualTo("SUSPENDED");
    UUID event = single(outboxEvents("job_posting", "JobSuspended", posting));
    String payload =
        jdbc.sql("SELECT payload::text FROM job_posting.outbox WHERE event_id = :e")
            .param("e", event)
            .query(String.class)
            .single();
    assertThat(payload).contains("POLICY_VIOLATION").doesNotContain("SECRET-MODERATOR-NOTE");
    await(Duration.ofSeconds(20))
        .until(() ->
            "PROCESSED"
                .equals(
                    inboxStatus("job_discovery", event, UpstreamStandIns.JOB_SUSPENDED_HANDLER)));

    ResponseEntity<String> resume =
        postJson("/api/v1/job-postings/" + posting + "/resume", null, acme.stub());
    assertThat(resume.getStatusCode().is4xxClientError()).as(resume.getBody()).isTrue();
    assertThat(postingStatus(posting)).isEqualTo("SUSPENDED");

    assertThat(moderation.reinstate(new JobPostingId(posting), admin()).isSuccess()).isTrue();
    assertThat(postingStatus(posting)).isEqualTo("ACTIVE");
    assertThat(outboxEvents("job_posting", "JobPublished", posting)).hasSize(2);
  }

  private AdminId admin() {
    String header = adminHeader();
    return new AdminId(UUID.fromString(header.substring(0, header.indexOf(';'))));
  }

  private static <T> T single(java.util.List<T> list) {
    assertThat(list).hasSize(1);
    return list.get(0);
  }
}
