package org.jobsite.system;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.activitytracking.contracts.events.BehaviorSignalRecorded;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.system.support.JobPostingFixtures;
import org.jobsite.system.support.UpstreamStandIns.PublishAsActivityTracking;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

/**
 * Wave 5: BC-11 matching running for real in the host, fed by the real BC-04 (#6, #7, #47), BC-09
 * (#12, #13), BC-07 (#22) and BC-10 (#37) through the real relay and inbox, and read over REST with
 * the real security filter chain. BC-13 runs for real (applications are made over REST); BC-12 is
 * not built, so its events are not driven. The one remaining {@link PublishAsActivityTracking} use
 * is a LATE #37 for an already purged seeker, which the real producers can no longer yield.
 */
class WaveFiveSystemTest extends JobPostingFixtures {

  private static final String JOB_RECOMMENDATIONS = "/api/v1/job-seekers/me/job-recommendations";

  // ---------------------------------------------------------------- projections -> match -> REST

  @Test
  @DisplayName(
      "T-SYS-80 BC-04/BC-07 -> BC-09 -> BC-11 a seeker finishing onboarding level 2 (#12) and a published posting (#22 -> #13) are both PROCESSED by BC-11; the worker computes one ABOVE_THRESHOLD match and publishes #14 MatchGenerated; the seeker reads the job over REST with its percentage, marks it viewed (recommendation VIEWED) and dismisses it (gone from the list); an employer and an anonymous caller are refused")
  void projectionsYieldMatchAndRecommendation() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    UUID job = givenActivePosting(acme, postingBody(codes, "Backend Developer", codes.skillA()));
    Login seeker = givenMatchableSeeker(codes);
    UUID seekerId = seeker.id().value();

    // #22, #13 and #12 reach BC-11 and are PROCESSED, never merely present
    UUID published = single(outboxEvents("job_posting", "JobPublished", job));
    UUID jobProfile = single(outboxEvents("cv_job_analysis", "JobRequirementProfileUpdated", job));
    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("matching", published));
    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("matching", jobProfile));
    await(Duration.ofSeconds(30))
        .untilAsserted(() -> {
          UUID profile =
              outboxEvents("cv_job_analysis", "SeekerMatchingProfileUpdated", seekerId).stream()
                  .reduce((a, b) -> b)
                  .orElseThrow();
          allProcessed("matching", profile);
        });

    // The worker computes the match
    await(Duration.ofSeconds(40))
        .untilAsserted(() ->
            assertThat(matchState(seekerId, job)).as("match state").isEqualTo("ABOVE_THRESHOLD"));
    assertThat(
            count(
                "SELECT overall_score FROM matching.match WHERE job_seeker_id = ?"
                    + " AND job_posting_id = ?",
                seekerId,
                job))
        .isGreaterThanOrEqualTo(60);
    String matchId = seekerId + ":" + job;
    UUID generated = single(outboxEvents("matching", "MatchGenerated", matchId));
    await(Duration.ofSeconds(20)).until(() -> relayed("matching", generated));

    // REST with real auth: the seeker sees the job with its percentage
    JsonNode item = await30(() -> recommendationOf(seeker, job));
    assertThat(item.path("matchPercentage").asInt()).isGreaterThanOrEqualTo(60);

    ResponseEntity<String> viewed =
        sendJson(
            HttpMethod.POST,
            JOB_RECOMMENDATIONS + "/" + job + "/view",
            null,
            seekerHeader(seeker),
            null);
    assertThat(viewed.getStatusCode().value()).as(viewed.getBody()).isEqualTo(204);
    assertThat(
            jdbc.sql(
                    "SELECT state FROM matching.recommendation WHERE job_seeker_id = :s"
                        + " AND job_posting_id = :j AND channel = 'IN_APP'")
                .param("s", seekerId)
                .param("j", job)
                .query(String.class)
                .single())
        .isEqualTo("VIEWED");

    ResponseEntity<String> dismissed =
        sendJson(
            HttpMethod.POST,
            JOB_RECOMMENDATIONS + "/" + job + "/dismissal",
            null,
            seekerHeader(seeker),
            null);
    assertThat(dismissed.getStatusCode().value()).as(dismissed.getBody()).isEqualTo(204);
    assertThat(recommendationOf(seeker, job)).as("dismissed job is not listed").isNull();

    // Authz
    assertThat(get(JOB_RECOMMENDATIONS, acme.stub()).getStatusCode().value()).isEqualTo(403);
    assertThat(get(JOB_RECOMMENDATIONS, null).getStatusCode().value()).isEqualTo(401);
  }

  // ---------------------------------------------------------------- employer reads and authz

  @Test
  @DisplayName(
      "T-SYS-81 BC-11 employer REST: the ranked candidates of an own posting list the seeker without name or contact; another employer, a seeker and an anonymous caller are refused (403/403/401); the shortlist add (201), duplicate (409) and removal (204) work; a candidate search finds the seeker and publishes #52 which BC-10 PROCESSES; adding to the talent pool publishes #17 which BC-10 PROCESSES and, for the consenting seeker, BC-10's #37 is PROCESSED by BC-11")
  void employerReadsAndAuthz() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    Employer other = givenActiveEmployer();
    UUID job = givenActivePosting(acme, postingBody(codes, "Data Engineer", codes.skillA()));
    Login seeker = givenMatchableSeeker(codes);
    UUID seekerId = seeker.id().value();
    consent(seeker, true);
    await(Duration.ofSeconds(40))
        .untilAsserted(() ->
            assertThat(matchState(seekerId, job)).as("match state").isEqualTo("ABOVE_THRESHOLD"));
    await(Duration.ofSeconds(30))
        .until(() ->
            count(
                    "SELECT count(*) FROM matching.seeker_matching_view"
                        + " WHERE job_seeker_id = ? AND behavior_consent",
                    seekerId)
                == 1);

    // Ranked candidates: the seeker, no identity
    String candidates = "/api/v1/job-postings/" + job + "/candidates";
    ResponseEntity<String> ranked = get(candidates, acme.stub());
    assertThat(ranked.getStatusCode().value()).as(ranked.getBody()).isEqualTo(200);
    JsonNode card = cardOf(body(ranked), seekerId);
    assertThat(card).as("candidate card of the seeker in %s", ranked.getBody()).isNotNull();
    assertThat(card.path("matchPercentage").asInt()).isGreaterThanOrEqualTo(60);
    assertThat(ranked.getBody())
        .doesNotContain("Lina", "Haddad", seeker.email(), seeker.mobile(), "firstName", "email");

    // Authz: not the owner, wrong role, anonymous
    assertThat(get(candidates, other.stub()).getStatusCode().value()).isEqualTo(403);
    assertThat(get(candidates, seekerHeader(seeker)).getStatusCode().value()).isEqualTo(403);
    assertThat(get(candidates, null).getStatusCode().value()).isEqualTo(401);
    assertThat(
            get("/api/v1/job-postings/" + job + "/shortlist", other.stub()).getStatusCode().value())
        .isEqualTo(403);
    assertThat(
            postJson(
                    "/api/v1/job-postings/" + job + "/shortlist/entries",
                    Map.of("jobSeekerId", seekerId),
                    other.stub())
                .getStatusCode()
                .value())
        .isEqualTo(403);

    // Shortlist: add, duplicate, read, remove
    String entries = "/api/v1/job-postings/" + job + "/shortlist/entries";
    ResponseEntity<String> added = postJson(entries, Map.of("jobSeekerId", seekerId), acme.stub());
    assertThat(added.getStatusCode().value()).as(added.getBody()).isEqualTo(201);
    assertThat(added.getBody()).contains(seekerId.toString());
    assertThat(
            postJson(entries, Map.of("jobSeekerId", seekerId), acme.stub()).getStatusCode().value())
        .isEqualTo(409);
    ResponseEntity<String> shortlist =
        get("/api/v1/job-postings/" + job + "/shortlist", acme.stub());
    assertThat(shortlist.getStatusCode().value()).as(shortlist.getBody()).isEqualTo(200);
    assertThat(shortlist.getBody()).contains(seekerId.toString());
    ResponseEntity<String> removed =
        sendJson(HttpMethod.DELETE, entries + "/" + seekerId, null, acme.stub(), null);
    assertThat(removed.getStatusCode().value()).as(removed.getBody()).isEqualTo(204);

    // Candidate search: finds the seeker, #52 carries no seeker data and BC-10 consumes it
    long searches =
        count("SELECT count(*) FROM matching.outbox WHERE event_type = 'CandidateSearchPerformed'");
    ResponseEntity<String> found =
        postJson(
            "/api/v1/candidate-searches",
            Map.of("skillCodes", List.of(codes.skillA())),
            acme.stub());
    assertThat(found.getStatusCode().value()).as(found.getBody()).isEqualTo(200);
    assertThat(cardOf(body(found), seekerId)).isNotNull();
    assertThat(
            count(
                "SELECT count(*) FROM matching.outbox WHERE event_type = 'CandidateSearchPerformed'"))
        .isEqualTo(searches + 1);
    UUID searched = latestOfType("matching", "CandidateSearchPerformed");
    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("activity_tracking", searched));
    assertThat(
            jdbc.sql("SELECT payload::text FROM matching.outbox WHERE event_id = :e")
                .param("e", searched)
                .query(String.class)
                .single())
        .doesNotContain(seekerId.toString());
    assertThat(
            postJson("/api/v1/candidate-searches", Map.of(), seekerHeader(seeker))
                .getStatusCode()
                .value())
        .isEqualTo(403);

    // Talent pool: #17 is PROCESSED by BC-10, whose #37 reaches BC-11
    ResponseEntity<String> pooled =
        postJson(
            "/api/v1/employers/me/talent-pool/members",
            Map.of("jobSeekerId", seekerId),
            acme.stub());
    assertThat(pooled.getStatusCode().value()).as(pooled.getBody()).isEqualTo(201);
    UUID poolEvent = latestOfType("matching", "CandidateAddedToTalentPool");
    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("activity_tracking", poolEvent));
    ResponseEntity<String> pool = get("/api/v1/employers/me/talent-pool", acme.stub());
    assertThat(pool.getStatusCode().value()).as(pool.getBody()).isEqualTo(200);
    assertThat(cardOf(body(pool), seekerId)).isNotNull();
    UUID signal = single(outboxEvents("activity_tracking", "BehaviorSignalRecorded", seekerId));
    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("matching", signal));
    assertThat(inboxStatus("matching", signal, "matching.OnBehaviorSignalRecorded"))
        .isEqualTo("PROCESSED");
  }

  // ---------------------------------------------------------------- #6 and #7 projections

  @Test
  @DisplayName(
      "T-SYS-82 BC-04 -> BC-11 #6 JobPreferencesChanged and #7 ProfileVisibilityChanged: setting preferences is PROCESSED by BC-11 and raises the preference revision of the seeker's view; making the profile PRIVATE removes the seeker from the employer's candidate list and a PUBLIC again returns it")
  void preferencesAndVisibilityProjections() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    UUID job = givenActivePosting(acme, postingBody(codes, "Analyst", codes.skillA()));
    Login seeker = givenMatchableSeeker(codes);
    UUID seekerId = seeker.id().value();
    await(Duration.ofSeconds(40))
        .untilAsserted(() ->
            assertThat(matchState(seekerId, job)).as("match state").isEqualTo("ABOVE_THRESHOLD"));
    String candidates = "/api/v1/job-postings/" + job + "/candidates";
    assertThat(cardOf(body(get(candidates, acme.stub())), seekerId)).isNotNull();
    long revision =
        count(
            "SELECT preference_revision FROM matching.seeker_matching_view WHERE job_seeker_id = ?",
            seekerId);

    Map<String, Object> prefs = new LinkedHashMap<>();
    prefs.put("jobTypes", List.of("FULL_TIME"));
    prefs.put("industryCodes", List.of());
    prefs.put("locations", List.of(Map.of("governorate", "PS-RBH")));
    prefs.put("salaryRange", Map.of("min", 3000, "max", 6000, "currency", "ILS"));
    prefs.put("workArrangements", List.of("PHYSICAL"));
    ResponseEntity<String> set =
        putJson("/api/v1/job-seekers/me/preferences", prefs, seekerHeader(seeker));
    assertThat(set.getStatusCode().value()).as(set.getBody()).isEqualTo(200);
    UUID changed = single(outboxEvents("job_seeker_profile", "JobPreferencesChanged", seekerId));
    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("matching", changed));
    assertThat(inboxStatus("matching", changed, "matching.OnJobPreferencesChanged"))
        .isEqualTo("PROCESSED");
    await(Duration.ofSeconds(30))
        .until(() ->
            count(
                    "SELECT preference_revision FROM matching.seeker_matching_view"
                        + " WHERE job_seeker_id = ?",
                    seekerId)
                > revision);

    ResponseEntity<String> hidden =
        putJson(
            "/api/v1/job-seekers/me/visibility",
            Map.of("visibility", "PRIVATE"),
            seekerHeader(seeker));
    assertThat(hidden.getStatusCode().value()).as(hidden.getBody()).isEqualTo(200);
    await(Duration.ofSeconds(30))
        .untilAsserted(
            () -> assertThat(cardOf(body(get(candidates, acme.stub())), seekerId)).isNull());
    ResponseEntity<String> shown =
        putJson(
            "/api/v1/job-seekers/me/visibility",
            Map.of("visibility", "PUBLIC"),
            seekerHeader(seeker));
    assertThat(shown.getStatusCode().value()).as(shown.getBody()).isEqualTo(200);
    await(Duration.ofSeconds(30))
        .untilAsserted(
            () -> assertThat(cardOf(body(get(candidates, acme.stub())), seekerId)).isNotNull());
    assertThat(
            count(
                "SELECT count(*) FROM matching.inbox WHERE status NOT IN"
                    + " ('PROCESSED', 'PENDING', 'IN_PROGRESS', 'RECEIVED')"
                    + " AND aggregate_id = ?",
                seekerId.toString()))
        .as("no REJECTED/FAILED/DEAD matching inbox row of the seeker")
        .isZero();
  }

  // ---------------------------------------------------------------- AccountDeletion purge (#8 ->
  // #46 MR)

  @Test
  @DisplayName(
      "T-SYS-83 T-SAGA-AccountDeletion-14/21 #8 with the real BC-11: after consent (#47), preferences (#6) and a real application (BC-13 #40 -> BC-10 job-bound #37 APPLIED), BC-11 holds the seeker's view, match, behaviour signal and #6/#37 inbox rows; the deletion request and the IAM grace make BC-11 purge all of them (only the tombstone remains) and ack #46(MR) from its own outbox once; the saga completes with 7 acks; a control seeker keeps view, match, signal and inbox rows; a late #37 for the purged seeker creates nothing and a real apply by the purged seeker is refused")
  void seekerPurgeInBcEleven() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    UUID job = givenActivePosting(acme, postingBody(codes, "Engineer", codes.skillA()));
    Login seeker = givenMatchableSeeker(codes);
    Login control = givenMatchableSeeker(codes);
    UUID seekerId = seeker.id().value();
    UUID controlId = control.id().value();
    for (Login l : List.of(seeker, control)) {
      consent(l, true);
      ResponseEntity<String> prefs =
          putJson(
              "/api/v1/job-seekers/me/preferences",
              Map.of(
                  "jobTypes",
                  List.of("FULL_TIME"),
                  "locations",
                  List.of(),
                  "industryCodes",
                  List.of(),
                  "workArrangements",
                  List.of("PHYSICAL")),
              seekerHeader(l));
      assertThat(prefs.getStatusCode().value()).as(prefs.getBody()).isEqualTo(200);
      UUID id = l.id().value();
      await(Duration.ofSeconds(40))
          .untilAsserted(
              () -> assertThat(matchState(id, job)).as("match state").isEqualTo("ABOVE_THRESHOLD"));
      await(Duration.ofSeconds(30))
          .until(() ->
              count(
                      "SELECT count(*) FROM matching.seeker_matching_view"
                          + " WHERE job_seeker_id = ? AND behavior_consent",
                      id)
                  == 1);
      UUID changed = single(outboxEvents("job_seeker_profile", "JobPreferencesChanged", id));
      await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("matching", changed));
      // A real application: BC-13 #40 JobApplied -> BC-10 job-bound #37 APPLIED -> BC-11 (P15)
      ResponseEntity<String> applied =
          postJson(
              "/api/v1/job-seekers/me/applications", Map.of("jobPostingId", job), seekerHeader(l));
      assertThat(applied.getStatusCode().value()).as(applied.getBody()).isEqualTo(201);
      await(Duration.ofSeconds(30))
          .until(() ->
              count("SELECT count(*) FROM matching.behavior_signal WHERE job_seeker_id = ?", id)
                  == 1);
    }

    // Given BC-11 holds the seeker's data in every table the purge must empty
    assertThat(
            count(
                "SELECT count(*) FROM matching.seeker_matching_view WHERE job_seeker_id = ?",
                seekerId))
        .isOne();
    assertThat(matchState(seekerId, job)).isEqualTo("ABOVE_THRESHOLD");
    assertThat(
            count(
                "SELECT count(*) FROM matching.inbox WHERE aggregate_id = ?"
                    + " AND event_type = 'JobPreferencesChanged'",
                seekerId.toString()))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM matching.inbox WHERE aggregate_id = ?"
                    + " AND event_type = 'BehaviorSignalRecorded' AND status = 'PROCESSED'",
                seekerId.toString()))
        .isOne();

    // When the seeker requests deletion and the IAM grace passes
    ResponseEntity<String> accepted =
        postJson(
            "/api/v1/job-seekers/me/deletion-request",
            Map.of("confirmed", true),
            seekerHeader(seeker));
    assertThat(accepted.getStatusCode().value()).as(accepted.getBody()).isEqualTo(202);
    await(Duration.ofSeconds(30))
        .until(() -> ackContexts(seekerId).containsAll(List.of("CVA", "MR", "ACT")));
    clock.advance(Duration.ofMinutes(61));
    await(Duration.ofSeconds(40))
        .untilAsserted(() -> {
          assertThat(seekerStatus(seeker.id())).isEqualTo("DELETED");
          assertThat(ackContexts(seekerId))
              .containsExactlyInAnyOrder("CVA", "MR", "JD", "ACT", "APP", "DLS", "IAM");
        });

    // Then BC-11 holds nothing of the seeker but the tombstone, and acked exactly once
    for (String table :
        List.of(
            "seeker_matching_view",
            "seeker_matching_skill",
            "seeker_matching_location",
            "match",
            "behavior_signal",
            "match_outcome",
            "recommendation")) {
      assertThat(
              count(
                  "SELECT count(*) FROM matching." + table + " WHERE job_seeker_id = ?", seekerId))
          .as("matching.%s rows of the purged seeker", table)
          .isZero();
    }
    assertThat(
            count(
                "SELECT count(*) FROM matching.inbox WHERE aggregate_id = ?"
                    + " AND event_type IN ('BehaviorSignalRecorded', 'JobPreferencesChanged')",
                seekerId.toString()))
        .as("#37 and #6 inbox rows of the purged seeker")
        .isZero();
    assertThat(
            count("SELECT count(*) FROM matching.purged_seeker WHERE job_seeker_id = ?", seekerId))
        .isOne();
    assertThat(outboxEvents("matching", "SeekerDataPurged", seekerId)).hasSize(1);
    assertThat(
            count(
                "SELECT count(*) FROM matching.inbox WHERE event_type = 'AccountDeletionRequested'"
                    + " AND aggregate_id = ? AND status = 'PROCESSED'",
                seekerId.toString()))
        .isGreaterThanOrEqualTo(1);

    // The control seeker is untouched
    assertThat(
            count(
                "SELECT count(*) FROM matching.seeker_matching_view WHERE job_seeker_id = ?",
                controlId))
        .isOne();
    assertThat(matchState(controlId, job)).isEqualTo("ABOVE_THRESHOLD");
    assertThat(
            count(
                "SELECT count(*) FROM matching.behavior_signal WHERE job_seeker_id = ?", controlId))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM matching.inbox WHERE aggregate_id = ?"
                    + " AND event_type = 'JobPreferencesChanged'",
                controlId.toString()))
        .isOne();

    // A late #37 for the purged seeker hits the tombstone: processed, nothing stored
    publish(
        new PublishAsActivityTracking(
            new BehaviorSignalRecorded(
                JobSeekerId.forUserAccount(seeker.id()),
                "VIEWED",
                new JobPostingId(job),
                1.0,
                clock.instant())),
        UUID.randomUUID());
    UUID late = latestOfType("activity_tracking", "BehaviorSignalRecorded");
    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("matching", late));
    assertThat(
            count(
                "SELECT count(*) FROM matching.behavior_signal WHERE job_seeker_id = ?", seekerId))
        .isZero();
    assertThat(
            count(
                "SELECT count(*) FROM matching.inbox WHERE status NOT IN"
                    + " ('PROCESSED', 'PENDING', 'IN_PROGRESS', 'RECEIVED')"
                    + " AND aggregate_id = ?",
                seekerId.toString()))
        .as("no REJECTED/FAILED/DEAD matching inbox row of the purged seeker")
        .isZero();

    // BC-13 (T-SAGA-AccountDeletion-23 end to end): the purged seeker cannot apply any more
    ResponseEntity<String> refused =
        postJson(
            "/api/v1/job-seekers/me/applications",
            Map.of("jobPostingId", job),
            seekerHeader(seeker));
    assertThat(refused.getStatusCode().value()).as(refused.getBody()).isEqualTo(404);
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

  private String matchState(UUID seekerId, UUID job) {
    List<String> s =
        jdbc.sql(
                "SELECT state FROM matching.match WHERE job_seeker_id = :s AND job_posting_id = :j")
            .param("s", seekerId)
            .param("j", job)
            .query(String.class)
            .list();
    return s.isEmpty() ? null : s.get(0);
  }

  /** The recommendation entry of {@code job} in the seeker's list, or null. */
  private JsonNode recommendationOf(Login seeker, UUID job) throws Exception {
    ResponseEntity<String> list = get(JOB_RECOMMENDATIONS + "?size=50", seekerHeader(seeker));
    assertThat(list.getStatusCode().value()).as(list.getBody()).isEqualTo(200);
    for (JsonNode n : body(list).path("items")) {
      if (job.toString().equals(n.path("jobPostingId").asText())) {
        return n;
      }
    }
    return null;
  }

  private JsonNode await30(java.util.concurrent.Callable<JsonNode> read) {
    JsonNode[] found = new JsonNode[1];
    await(Duration.ofSeconds(30)).until(() -> (found[0] = read.call()) != null);
    return found[0];
  }

  private static JsonNode cardOf(JsonNode page, UUID seekerId) {
    for (JsonNode n : page.path("items")) {
      if (seekerId.toString().equals(n.path("jobSeekerId").asText())) {
        return n;
      }
    }
    return null;
  }

  private boolean relayed(String schema, UUID eventId) {
    return "PUBLISHED"
        .equals(
            jdbc.sql("SELECT status FROM " + schema + ".outbox WHERE event_id = :e")
                .param("e", eventId)
                .query(String.class)
                .single());
  }

  private UUID latestOfType(String schema, String type) {
    return jdbc.sql(
            "SELECT event_id FROM "
                + schema
                + ".outbox WHERE event_type = :t"
                + " ORDER BY position DESC LIMIT 1")
        .param("t", type)
        .query(UUID.class)
        .single();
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
    List<String> out = new ArrayList<>();
    out.addAll(
        jdbc.sql(
                "SELECT context FROM job_seeker_profile.account_deletion_ack"
                    + " WHERE job_seeker_id = :s")
            .param("s", seekerId)
            .query(String.class)
            .list());
    return out;
  }

  private static <T> T single(List<T> list) {
    assertThat(list).hasSize(1);
    return list.get(0);
  }
}
