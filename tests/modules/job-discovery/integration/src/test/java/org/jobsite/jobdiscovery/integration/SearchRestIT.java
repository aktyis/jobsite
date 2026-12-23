package org.jobsite.jobdiscovery.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.integration.support.JobDiscoveryIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Search, detail, homepage and filter values over REST: T-BC12-I09, AC-BC12-01, 03, 05, 08, 15, 16,
 * 38.
 */
class SearchRestIT extends JobDiscoveryIntegrationTest {

  private static final String LISTINGS = API + "/job-listings";

  private MockHttpServletResponse guestSearch(UUID guest, String keywords) throws Exception {
    var request = get(LISTINGS).param("keywords", keywords);
    if (guest != null) {
      request = request.header("X-Guest-Session-Id", guest.toString());
    }
    return call(request, null);
  }

  @Test
  @DisplayName(
      "T-BC12-I09 / AC-BC12-38: a guest search with X-Guest-Session-Id answers 200 and writes a JobSearched row"
          + " whose aggregate_id and payload carry the guest session id; without a header it is 'anonymous'")
  void guestSearchEmitsJobSearched() throws Exception {
    publish(posting(newJob()).title("Accountant"));
    UUID guest = UUID.randomUUID();

    MockHttpServletResponse r = guestSearch(guest, "accountant");

    assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
    assertThat(body(r).path("items")).hasSize(1);
    assertThat(outboxCount("JobSearched", guest.toString())).isEqualTo(1);
    JsonNode payload = latestOutboxPayload("JobSearched", guest.toString());
    assertThat(payload.path("guestSessionId").asText()).isEqualTo(guest.toString());
    assertThat(payload.hasNonNull("searcherId")).isFalse();
    assertThat(payload.path("resultCount").asInt()).isEqualTo(1);
    assertThat(payload.path("criteria").path("keywords").asText()).isEqualTo("accountant");

    long anonymousBefore = outboxCount("JobSearched", "anonymous");
    assertThat(guestSearch(null, "accountant").getStatus()).isEqualTo(200);
    MockHttpServletResponse malformed =
        call(
            get(LISTINGS)
                .param("keywords", "accountant")
                .header("X-Guest-Session-Id", "not-a-uuid"),
            null);
    assertThat(malformed.getStatus()).isEqualTo(200);
    assertThat(outboxCount("JobSearched", "anonymous")).isEqualTo(anonymousBefore + 2);
    assertThat(latestOutboxPayload("JobSearched", "anonymous").hasNonNull("guestSessionId"))
        .isFalse();
  }

  @Test
  @DisplayName(
      "AC-BC12-38: a logged-in seeker's search carries searcherId; the aggregate id is the seeker")
  void seekerSearchCarriesSearcher() throws Exception {
    publish(posting(newJob()).title("Accountant"));
    JobSeekerId seeker = newSeeker();

    MockHttpServletResponse r =
        call(get(LISTINGS).param("keywords", "accountant"), seekerStub(seeker));

    assertThat(r.getStatus()).isEqualTo(200);
    assertThat(outboxCount("JobSearched", seeker.toString())).isEqualTo(1);
    assertThat(latestOutboxPayload("JobSearched", seeker.toString()).path("searcherId").asText())
        .isEqualTo(seeker.value().toString());
  }

  @Test
  @DisplayName(
      "AC-BC12-15 / AC-BC12-16: the response echoes activeFilters; an unknown taxonomy code is a 400"
          + " JOB_DISCOVERY_UNKNOWN_TAXONOMY_CODE and an invalid page size a 400 INVALID_CRITERIA, neither emits an event")
  void activeFiltersAndValidation() throws Exception {
    publish(posting(newJob()).title("Accountant").governorate("PS-RBH").contractType("FULL_TIME"));

    MockHttpServletResponse r =
        call(
            get(LISTINGS).param("governorates", "PS-RBH").param("contractTypes", "FULL_TIME"),
            null);

    assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
    JsonNode active = body(r).path("activeFilters");
    assertThat(active.has("governorates")).isTrue();
    assertThat(active.has("contractTypes")).isTrue();
    assertThat(active.has("skills")).isFalse();
    assertThat(body(r).path("total").asLong()).isEqualTo(1);

    long before = outboxCount("JobSearched");
    assertProblem(
        call(get(LISTINGS).param("skills", "NOPE"), null),
        400,
        "JOB_DISCOVERY_UNKNOWN_TAXONOMY_CODE");
    assertProblem(
        call(get(LISTINGS).param("size", "0"), null), 400, "JOB_DISCOVERY_INVALID_CRITERIA");
    assertThat(outboxCount("JobSearched")).isEqualTo(before);
  }

  @Test
  @DisplayName(
      "AC-BC12-01 / 03 / 05: detail answers 200 with seo and JSON-LD and emits JobViewed; unknown and hidden"
          + " listings are 404 JOB_DISCOVERY_JOB_NOT_FOUND")
  void detail() throws Exception {
    JobPostingId job = newJob();
    postings.putJsonLd(job, "{\"@type\":\"JobPosting\"}");
    publish(posting(job).title("Accountant"));
    JobPostingId paused = publish(posting(newJob()).status("PAUSED"));
    UUID guest = UUID.randomUUID();
    long viewedBefore = outboxCount("JobViewed");

    MockHttpServletResponse r =
        call(
            get(LISTINGS + "/" + job.value()).header("X-Guest-Session-Id", guest.toString()), null);

    assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
    JsonNode d = body(r);
    assertThat(d.path("title").asText()).isEqualTo("Accountant");
    assertThat(d.path("seo").path("canonicalPath").asText()).contains(job.value().toString());
    assertThat(d.path("seo").has("title")).isTrue();
    assertThat(d.path("schemaOrgJsonLd").asText()).isEqualTo("{\"@type\":\"JobPosting\"}");
    assertThat(outboxCount("JobViewed", guest.toString())).isEqualTo(1);
    assertThat(latestOutboxPayload("JobViewed", guest.toString()).path("jobPostingId").asText())
        .isEqualTo(job.value().toString());

    assertProblem(
        call(get(LISTINGS + "/" + UUID.randomUUID()), null), 404, "JOB_DISCOVERY_JOB_NOT_FOUND");
    assertProblem(
        call(get(LISTINGS + "/" + paused.value()), null), 404, "JOB_DISCOVERY_JOB_NOT_FOUND");
    assertThat(outboxCount("JobViewed")).isEqualTo(viewedBefore + 1);
  }

  @Test
  @DisplayName(
      "AC-BC12-08 / package 12: homepage jobs are cached for 60 s publicly, hold the latest and the BC-06 featured"
          + " jobs; filter values come from BC-02")
  void homepageAndFilterValues() throws Exception {
    publish(posting(newJob()).title("A").skills("S1"));
    JobPostingId b = publish(posting(newJob()).title("B"));
    content.featured(b);

    MockHttpServletResponse home = call(get(API + "/homepage-jobs"), null);

    assertThat(home.getStatus()).as(home.getContentAsString()).isEqualTo(200);
    assertThat(home.getHeader("Cache-Control")).contains("public").contains("max-age=60");
    assertThat(body(home).path("latest")).hasSize(2);
    assertThat(body(home).path("featured")).hasSize(1);
    assertThat(body(home).path("featured").get(0).path("jobPostingId").asText())
        .isEqualTo(b.value().toString());

    MockHttpServletResponse values = call(get(API + "/job-filter-values"), null);
    assertThat(values.getStatus()).isEqualTo(200);
    assertThat(values.getContentAsString()).contains("PS-RBH").contains("S1").contains("BACHELOR");
    assertThat(values.getContentAsString()).doesNotContain("S3");
  }

  @Test
  @DisplayName(
      "T-BC12-A09 / K-42: when the JobViewed outbox insert fails the detail still answers 200 and the failure is"
          + " not propagated")
  void viewedEventFailureDoesNotFailTheDetail() throws Exception {
    JobPostingId job = publish(posting(newJob()).title("Accountant"));
    UUID guest = UUID.randomUUID();
    Runnable undo = failOutboxInsert("JobViewed", guest.toString());
    try {
      MockHttpServletResponse r =
          call(
              get(LISTINGS + "/" + job.value()).header("X-Guest-Session-Id", guest.toString()),
              null);

      assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
      assertThat(body(r).path("title").asText()).isEqualTo("Accountant");
    } finally {
      undo.run();
    }
    assertThat(outboxCount("JobViewed", guest.toString())).isZero();
  }

  @Test
  @DisplayName(
      "T-BC12-A09 / A34 / K-42: when the JobSearched outbox insert fails the search still answers 200 and the"
          + " failure is not propagated")
  void eventFailureDoesNotFailTheSearch() throws Exception {
    publish(posting(newJob()).title("Accountant"));
    UUID guest = UUID.randomUUID();
    Runnable undo = failOutboxInsert("JobSearched", guest.toString());
    try {
      MockHttpServletResponse r = guestSearch(guest, "accountant");

      assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
      assertThat(body(r).path("items")).hasSize(1);
    } finally {
      undo.run();
    }
    assertThat(outboxCount("JobSearched", guest.toString())).isZero();
  }
}
