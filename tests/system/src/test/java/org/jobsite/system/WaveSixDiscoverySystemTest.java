package org.jobsite.system;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.testing.OpenSearchTestContainer;
import org.jobsite.jobposting.contracts.api.JobPostingModerationApi;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.jobsite.system.support.JobPostingFixtures;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

/**
 * Wave 6b: BC-12 job discovery running for real in the host, on a real OpenSearch container.
 * Listings are projected from the real BC-07 events (#22, #25-#28) into the real index and read as
 * a guest and as a seeker; #29-#33 travel through the real relay to the real BC-10 and BC-11; the
 * saved-search alert (#33) is produced by the real percolator; the seeker lifecycle (#9, #48, #8)
 * reaches the real BC-12 inbox, and all seven AccountDeletion acks come from real consumers.
 */
class WaveSixDiscoverySystemTest extends JobPostingFixtures {

  private static final String LISTINGS = "/api/v1/job-listings";
  private static final String INTERESTED = "/api/v1/interested-list";
  private static final String SAVED_SEARCHES = "/api/v1/saved-searches";
  private static final String GUEST_HEADER = "X-Guest-Session-Id";
  private static final HttpClient OPENSEARCH_CLIENT = HttpClient.newHttpClient();

  @Autowired JobPostingModerationApi moderation;

  // ---------------------------------------------------------------- listing projection

  @Test
  @DisplayName(
      "T-SYS-89 BC-07 -> BC-12 #22/#25/#28 into the real index: a published job shows in the guest search and detail; the governorate, skill, contract, salary and keyword filters keep or drop it; a pause (#25) hides it, the resume (#22) shows it again, a moderation suspension (#28) hides it and the reinstatement shows it; a guest detail view publishes #30 JobViewed (guest session) and a guest search #29 JobSearched, both PROCESSED by the real BC-10; no inbox row of the job is REJECTED, FAILED or DEAD")
  void listingProjectionAndGuestSearch() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    String token = "Zebra" + Long.toString(System.nanoTime(), 36);
    UUID job = givenActivePosting(acme, postingBody(codes, token + " Engineer", codes.skillA()));
    UUID other = givenActivePosting(acme, postingBody(codes, token + " Painter", codes.skillB()));

    await(Duration.ofSeconds(30))
        .untilAsserted(() ->
            assertThat(searchIds("keywords=" + token, null)).containsExactlyInAnyOrder(job, other));
    // filters
    assertThat(searchIds("keywords=" + token + "&skills=" + codes.skillA(), null))
        .containsExactly(job);
    assertThat(searchIds("keywords=" + token + "&skills=" + codes.skillB(), null))
        .containsExactly(other);
    assertThat(
            searchIds("keywords=" + token + "&governorates=PS-RBH&contractTypes=FULL_TIME", null))
        .containsExactlyInAnyOrder(job, other);
    assertThat(searchIds("keywords=" + token + "&governorates=PS-GZA", null)).isEmpty();
    assertThat(searchIds("keywords=" + token + "&salaryMin=3000", null))
        .containsExactlyInAnyOrder(job, other);
    assertThat(searchIds("keywords=" + token + "&salaryMin=9000", null)).isEmpty();
    assertThat(searchIds("keywords=" + token + "&contractTypes=PART_TIME", null)).isEmpty();

    // guest detail view and search
    String guest = UUID.randomUUID().toString();
    ResponseEntity<String> detail = getAsGuest(LISTINGS + "/" + job, guest);
    assertThat(detail.getStatusCode().value()).as(detail.getBody()).isEqualTo(200);
    assertThat(body(detail).path("title").asText()).contains(token);
    ResponseEntity<String> searched =
        getAsGuest(LISTINGS + "?keywords=" + token + "&skills=" + codes.skillA(), guest);
    assertThat(searched.getStatusCode().value()).as(searched.getBody()).isEqualTo(200);
    UUID viewed = single(outboxEvents("job_discovery", "JobViewed", guest));
    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("activity_tracking", viewed));
    String guestPayload =
        jdbc.sql("SELECT payload::text FROM job_discovery.outbox WHERE event_id = :e")
            .param("e", viewed)
            .query(String.class)
            .single();
    assertThat(guestPayload).contains(guest);
    List<UUID> searches =
        jdbc.sql(
                "SELECT event_id FROM job_discovery.outbox WHERE event_type = 'JobSearched'"
                    + " AND payload::text LIKE :g")
            .param("g", "%" + guest + "%")
            .query(UUID.class)
            .list();
    assertThat(searches).hasSize(1);
    await(Duration.ofSeconds(30))
        .untilAsserted(() -> allProcessed("activity_tracking", searches.get(0)));

    // pause (#25) hides, resume (#22) shows again
    clock.advance(Duration.ofSeconds(5));
    assertThat(
            postJson("/api/v1/job-postings/" + job + "/pause", null, acme.stub())
                .getStatusCode()
                .value())
        .isEqualTo(200);
    await(Duration.ofSeconds(30))
        .untilAsserted(
            () -> assertThat(searchIds("keywords=" + token, null)).containsExactly(other));
    assertThat(getAsGuest(LISTINGS + "/" + job, guest).getStatusCode().value())
        .as("a paused job has no public detail")
        .isEqualTo(404);
    clock.advance(Duration.ofSeconds(5));
    assertThat(
            postJson("/api/v1/job-postings/" + job + "/resume", null, acme.stub())
                .getStatusCode()
                .value())
        .isEqualTo(200);
    await(Duration.ofSeconds(30))
        .untilAsserted(() ->
            assertThat(searchIds("keywords=" + token, null)).containsExactlyInAnyOrder(job, other));

    // moderation suspension (#28) hides, reinstatement (#22) shows again
    clock.advance(Duration.ofSeconds(5));
    Result<Void> suspended =
        moderation.suspend(
            new JobPostingId(job), admin(), JobSuspensionReason.POLICY_VIOLATION, "note");
    assertThat(suspended.isSuccess()).isTrue();
    UUID suspendEvent = single(outboxEvents("job_posting", "JobSuspended", job));
    await(Duration.ofSeconds(30))
        .until(() ->
            "PROCESSED"
                .equals(
                    inboxStatus("job_discovery", suspendEvent, "job-discovery.OnJobSuspended")));
    await(Duration.ofSeconds(30))
        .untilAsserted(
            () -> assertThat(searchIds("keywords=" + token, null)).containsExactly(other));
    clock.advance(Duration.ofSeconds(5));
    assertThat(moderation.reinstate(new JobPostingId(job), admin()).isSuccess()).isTrue();
    await(Duration.ofSeconds(30))
        .untilAsserted(() ->
            assertThat(searchIds("keywords=" + token, null)).containsExactlyInAnyOrder(job, other));

    assertNoBadInboxRows(List.of(job, other));
  }

  // ---------------------------------------------------------------- seeker: ranking, interest

  @Test
  @DisplayName(
      "T-SYS-90 BC-12 -> BC-10 -> BC-11 a matchable seeker searches (200, the job card carries the real BC-11 match percentage, no degradation), opens the job (#30) and toggles it into the interested list (200 ADDED, #31 JobSaved once, listed in GET /interested-list); BC-10 records JOB_SAVED and BC-11 stores the job-bound SAVED behaviour signal; toggling again removes it without a second #31; a guest toggle is 401; #29 JobSearched carries the seeker and is PROCESSED by BC-10")
  void seekerSearchInterestedListAndBehaviour() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    UUID job = givenActivePosting(acme, postingBody(codes, "Ranked Engineer", codes.skillA()));
    Login seeker = givenMatchableSeeker(codes);
    UUID seekerId = seeker.id().value();
    consent(seeker, true);
    awaitMatch(seekerId, job);
    await(Duration.ofSeconds(30))
        .untilAsserted(
            () -> assertThat(searchIds("skills=" + codes.skillA(), null)).containsExactly(job));

    ResponseEntity<String> searched =
        get(LISTINGS + "?skills=" + codes.skillA(), seekerHeader(seeker));
    assertThat(searched.getStatusCode().value()).as(searched.getBody()).isEqualTo(200);
    JsonNode page = body(searched);
    assertThat(page.path("matchDegraded").asBoolean()).as(searched.getBody()).isFalse();
    JsonNode card = page.path("items").get(0);
    assertThat(card.path("jobPostingId").asText()).isEqualTo(job.toString());
    assertThat(card.path("matchPercentage").isNumber()).as(searched.getBody()).isTrue();
    UUID searchEvent = single(outboxEventsOf("job_discovery", "JobSearched", seekerId));
    await(Duration.ofSeconds(30))
        .untilAsserted(() -> allProcessed("activity_tracking", searchEvent));

    // detail view as the seeker (#30)
    assertThat(get(LISTINGS + "/" + job, seekerHeader(seeker)).getStatusCode().value())
        .isEqualTo(200);
    UUID viewEvent = single(outboxEventsOf("job_discovery", "JobViewed", seekerId));
    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("activity_tracking", viewEvent));

    // interested list
    assertThat(
            postJson(INTERESTED + "/jobs/" + job + "/toggle", null, null).getStatusCode().value())
        .as("guest")
        .isEqualTo(401);
    ResponseEntity<String> added =
        postJson(INTERESTED + "/jobs/" + job + "/toggle", null, seekerHeader(seeker));
    assertThat(added.getStatusCode().value()).as(added.getBody()).isEqualTo(200);
    assertThat(added.getBody()).contains("true");
    UUID saved = single(outboxEventsOf("job_discovery", "JobSaved", seekerId));
    await(Duration.ofSeconds(30)).untilAsserted(() -> allProcessed("activity_tracking", saved));
    assertThat(
            count(
                "SELECT count(*) FROM activity_tracking.activity_record"
                    + " WHERE source_event_id = ? AND activity_type = 'JOB_SAVED'",
                saved))
        .isOne();
    await(Duration.ofSeconds(30))
        .until(() ->
            count(
                    "SELECT count(*) FROM matching.behavior_signal"
                        + " WHERE job_seeker_id = ? AND job_posting_id = ?",
                    seekerId,
                    job)
                == 1);
    ResponseEntity<String> listed = get(INTERESTED, seekerHeader(seeker));
    assertThat(listed.getStatusCode().value()).as(listed.getBody()).isEqualTo(200);
    assertThat(listed.getBody()).contains(job.toString());

    ResponseEntity<String> removed =
        postJson(INTERESTED + "/jobs/" + job + "/toggle", null, seekerHeader(seeker));
    assertThat(removed.getStatusCode().value()).as(removed.getBody()).isEqualTo(200);
    assertThat(get(INTERESTED, seekerHeader(seeker)).getBody()).doesNotContain(job.toString());
    assertThat(outboxEventsOf("job_discovery", "JobSaved", seekerId))
        .as("#31 only on ADDED")
        .hasSize(1);
    assertNoBadInboxRows(List.of(job, seekerId));
  }

  // ---------------------------------------------------------------- saved search alerts

  @Test
  @DisplayName(
      "T-SYS-91 BC-12 saved search alert: a seeker saves a search with an IMMEDIATE alert (201, #32 SearchSaved PROCESSED by BC-10); a later published matching job produces exactly one saved_search_match and one #33 SavedSearchMatched for the seeker, a non-matching job and a job published before the saved search produce none; after #9 (deactivation) the alerts are suspended (flag on the saved search) and a new matching job yields no #33; after #48 (reactivation) they are resumed and the next matching job alerts again")
  void savedSearchAlertSuspendedAndResumed() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    UUID before = givenActivePosting(acme, postingBody(codes, "Before Engineer", codes.skillA()));
    Login seeker = givenActiveSeeker();
    UUID seekerId = seeker.id().value();
    await(Duration.ofSeconds(30))
        .untilAsserted(
            () -> assertThat(searchIds("skills=" + codes.skillA(), null)).containsExactly(before));

    Map<String, Object> request = new LinkedHashMap<>();
    request.put("name", "Skill A jobs");
    request.put("criteria", Map.of("skills", List.of(codes.skillA())));
    request.put("alertEnabled", true);
    request.put("alertDelivery", "IMMEDIATE");
    ResponseEntity<String> created = postJson(SAVED_SEARCHES, request, seekerHeader(seeker));
    assertThat(created.getStatusCode().value()).as(created.getBody()).isEqualTo(201);
    UUID savedSearch = UUID.fromString(body(created).path("id").asText());
    UUID searchSaved = single(outboxEventsOf("job_discovery", "SearchSaved", seekerId));
    await(Duration.ofSeconds(30))
        .untilAsserted(() -> allProcessed("activity_tracking", searchSaved));
    assertThat(openSearchCount("saved_search_queries", ownerQuery(seekerId))).isOne();
    assertThat(alerts(seekerId)).as("no back-fill for the older job").isEmpty();

    UUID match = givenActivePosting(acme, postingBody(codes, "Alert Engineer", codes.skillA()));
    await(Duration.ofSeconds(30)).until(() -> alerts(seekerId).size() == 1);
    assertThat(alerts(seekerId).get(0)).contains(match.toString()).contains("IMMEDIATE");
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_search_match"
                    + " WHERE saved_search_id = ? AND job_posting_id = ?",
                savedSearch,
                match))
        .isOne();
    givenActivePosting(acme, postingBody(codes, "Unrelated Painter", codes.skillB()));
    assertThat(alerts(seekerId)).as("a job that does not match").hasSize(1);
    UUID alertEvent = single(outboxEventsOf("job_discovery", "SavedSearchMatched", seekerId));
    assertThat(alertEvent).isNotNull();

    // #9: alerts suspended
    clock.advance(Duration.ofSeconds(5));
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
                    inboxStatus("job_discovery", hide, "job-discovery.OnJobSeekerDeactivated")));
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_search"
                    + " WHERE owner_id = ? AND alerts_suspended",
                seekerId))
        .isOne();
    clock.advance(Duration.ofSeconds(5));
    givenActivePosting(acme, postingBody(codes, "Suspended Alert Engineer", codes.skillA()));
    pauseForIndexing();
    assertThat(alerts(seekerId)).as("alerts are suspended").hasSize(1);

    // #48: alerts resumed
    clock.advance(Duration.ofSeconds(5));
    ResponseEntity<String> reactivated =
        postJson("/api/v1/job-seekers/me/reactivation", null, seekerHeader(seeker));
    assertThat(reactivated.getStatusCode().value()).as(reactivated.getBody()).isEqualTo(204);
    UUID show = single(outboxEvents("job_seeker_profile", "JobSeekerReactivated", seekerId));
    await(Duration.ofSeconds(30))
        .until(() ->
            "PROCESSED"
                .equals(
                    inboxStatus("job_discovery", show, "job-discovery.OnJobSeekerReactivated")));
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_search"
                    + " WHERE owner_id = ? AND alerts_suspended",
                seekerId))
        .isZero();
    UUID again = givenActivePosting(acme, postingBody(codes, "Resumed Engineer", codes.skillA()));
    await(Duration.ofSeconds(30)).until(() -> alerts(seekerId).size() == 2);
    assertThat(alerts(seekerId).get(1)).contains(again.toString());
    assertNoBadInboxRows(List.of(before, match, again, seekerId));
  }

  // ---------------------------------------------------------------- AccountDeletion (#8 -> #46 JD)

  @Test
  @DisplayName(
      "T-SYS-92 #8 with the real BC-12: the seeker's interested list, saved searches, matches and alert state are purged, the percolator documents are gone from the real index, the tombstone exists, #46(JD) is published once from the BC-12 outbox and the saga completes with 7 acks, every one from a real consumer; a control seeker's interested list, saved search and percolator document are untouched; a seeker with no BC-12 data is acknowledged too")
  void seekerPurgeInDiscovery() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenActiveEmployer();
    UUID job = givenActivePosting(acme, postingBody(codes, "Purge Engineer", codes.skillA()));
    Login seeker = givenActiveSeeker();
    Login control = givenActiveSeeker();
    Login empty = givenActiveSeeker();
    UUID seekerId = seeker.id().value();
    UUID controlId = control.id().value();
    for (Login l : List.of(seeker, control)) {
      assertThat(
              postJson(INTERESTED + "/jobs/" + job + "/toggle", null, seekerHeader(l))
                  .getStatusCode()
                  .value())
          .isEqualTo(200);
      Map<String, Object> request = new LinkedHashMap<>();
      request.put("name", "Purge search");
      request.put("criteria", Map.of("skills", List.of(codes.skillA())));
      request.put("alertEnabled", true);
      request.put("alertDelivery", "DIGEST");
      assertThat(postJson(SAVED_SEARCHES, request, seekerHeader(l)).getStatusCode().value())
          .isEqualTo(201);
    }
    UUID alertJob = givenActivePosting(acme, postingBody(codes, "Purge Alert", codes.skillA()));
    await(Duration.ofSeconds(30))
        .until(() ->
            count(
                        "SELECT count(*) FROM job_discovery.saved_search_match WHERE job_seeker_id = ?",
                        seekerId)
                    == 1
                && count(
                        "SELECT count(*) FROM job_discovery.saved_search_match WHERE job_seeker_id = ?",
                        controlId)
                    == 1);
    assertThat(openSearchCount("saved_search_queries", ownerQuery(seekerId))).isOne();

    for (Login l : List.of(seeker, empty)) {
      ResponseEntity<String> accepted =
          postJson(
              "/api/v1/job-seekers/me/deletion-request",
              Map.of("confirmed", true),
              seekerHeader(l));
      assertThat(accepted.getStatusCode().value()).as(accepted.getBody()).isEqualTo(202);
    }
    UUID emptyId = empty.id().value();
    await(Duration.ofSeconds(30))
        .until(() -> ackContexts(seekerId).contains("JD") && ackContexts(emptyId).contains("JD"));
    clock.advance(Duration.ofMinutes(61));
    await(Duration.ofSeconds(40))
        .untilAsserted(() -> {
          assertThat(seekerStatus(seeker.id())).isEqualTo("DELETED");
          assertThat(ackContexts(seekerId))
              .containsExactlyInAnyOrder("CVA", "MR", "JD", "ACT", "APP", "DLS", "IAM");
          assertThat(ackContexts(emptyId))
              .containsExactlyInAnyOrder("CVA", "MR", "JD", "ACT", "APP", "DLS", "IAM");
        });

    for (String table : List.of("interested_list", "saved_job", "seeker_alert_state")) {
      assertThat(
              count(
                  "SELECT count(*) FROM job_discovery." + table + " WHERE job_seeker_id = ?",
                  seekerId))
          .as(table)
          .isZero();
    }
    assertThat(
            count("SELECT count(*) FROM job_discovery.saved_search WHERE owner_id = ?", seekerId))
        .isZero();
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_search_match WHERE job_seeker_id = ?",
                seekerId))
        .isZero();
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.purged_seeker WHERE job_seeker_id = ?",
                seekerId))
        .isOne();
    assertThat(openSearchCount("saved_search_queries", ownerQuery(seekerId))).isZero();
    assertThat(outboxEvents("job_discovery", "SeekerDataPurged", seekerId)).hasSize(1);
    assertThat(outboxEvents("job_discovery", "SeekerDataPurged", emptyId)).hasSize(1);

    // the control seeker is untouched
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_job WHERE job_seeker_id = ?", controlId))
        .isOne();
    assertThat(
            count("SELECT count(*) FROM job_discovery.saved_search WHERE owner_id = ?", controlId))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM job_discovery.saved_search_match WHERE job_seeker_id = ?",
                controlId))
        .isOne();
    assertThat(openSearchCount("saved_search_queries", ownerQuery(controlId))).isOne();
    assertThat(alertJob).isNotNull();
    assertNoBadInboxRows(List.of(job, alertJob, seekerId, emptyId));
  }

  // ---------------------------------------------------------------- helpers

  private List<UUID> searchIds(String query, String stubUser) throws Exception {
    ResponseEntity<String> r = get(LISTINGS + "?size=50&" + query, stubUser);
    assertThat(r.getStatusCode().value()).as(r.getBody()).isEqualTo(200);
    List<UUID> ids = new ArrayList<>();
    for (JsonNode n : body(r).path("items")) {
      ids.add(UUID.fromString(n.path("jobPostingId").asText()));
    }
    return ids;
  }

  private ResponseEntity<String> getAsGuest(String path, String guestSession) {
    HttpHeaders headers = new HttpHeaders();
    headers.set(GUEST_HEADER, guestSession);
    return http.exchange(
        path,
        org.springframework.http.HttpMethod.GET,
        new org.springframework.http.HttpEntity<>(headers),
        String.class);
  }

  /** Outbox events of one type whose aggregate is the seeker. */
  private List<UUID> outboxEventsOf(String schema, String type, UUID seeker) {
    return outboxEvents(schema, type, seeker);
  }

  /** The #33 payloads of the seeker in raise order. */
  private List<String> alerts(UUID seeker) {
    return jdbc.sql(
            "SELECT payload::text FROM job_discovery.outbox WHERE event_type = 'SavedSearchMatched'"
                + " AND aggregate_id = :a ORDER BY position")
        .param("a", seeker.toString())
        .query(String.class)
        .list();
  }

  /** Gives the percolator time to (not) fire: one refresh interval plus the relay. */
  private void pauseForIndexing() throws InterruptedException {
    Thread.sleep(2500);
  }

  private static String ownerQuery(UUID owner) {
    return "{\"term\":{\"ownerId\":\"" + owner + "\"}}";
  }

  private long openSearchCount(String index, String queryJson) throws Exception {
    String base = OpenSearchTestContainer.OPENSEARCH.getHttpHostAddress();
    send("POST", base + "/" + index + "/_refresh", null);
    JsonNode r =
        json.readTree(
            send("POST", base + "/" + index + "/_count", "{\"query\":" + queryJson + "}"));
    return r.path("count").asLong();
  }

  private static String send(String method, String url, String body) throws Exception {
    HttpRequest.Builder b =
        HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/json");
    b.method(
        method,
        body == null
            ? HttpRequest.BodyPublishers.noBody()
            : HttpRequest.BodyPublishers.ofString(body));
    return OPENSEARCH_CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofString()).body();
  }

  private AdminId admin() {
    String header = adminHeader();
    return new AdminId(UUID.fromString(header.substring(0, header.indexOf(';'))));
  }

  /** A seeker whose level 2 is complete (education, skills, experience, address). */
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

  /** No module's inbox holds a REJECTED/FAILED/DEAD row of these aggregates. */
  private void assertNoBadInboxRows(List<UUID> aggregates) {
    String in =
        aggregates.stream()
            .map(id -> "'" + id + "'")
            .collect(java.util.stream.Collectors.joining(","));
    for (String schema :
        List.of(
            "job_discovery",
            "activity_tracking",
            "matching",
            "job_seeker_profile",
            "application_tracking")) {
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
