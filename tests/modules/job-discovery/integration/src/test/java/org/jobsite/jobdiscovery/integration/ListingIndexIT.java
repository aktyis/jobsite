package org.jobsite.jobdiscovery.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.employer.contracts.events.EmployerProfileUpdated;
import org.jobsite.employer.contracts.events.EmployerVerificationRevoked;
import org.jobsite.employer.contracts.events.EmployerVerified;
import org.jobsite.jobdiscovery.integration.support.FakeUpstreamDocumentStore;
import org.jobsite.jobdiscovery.integration.support.JobDiscoveryIntegrationTest;
import org.jobsite.jobposting.contracts.events.JobSuspended;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.jobsite.jobposting.contracts.events.JobUpdated;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * The listing projection against the real OpenSearch: T-BC12-I05 and the guard scripts of the
 * adapter (slice S2, Q-BC12-P10): the same rules the acceptance tests prove in the domain, here on
 * the painless scripts and update-by-query.
 */
class ListingIndexIT extends JobDiscoveryIntegrationTest {

  private static final String LISTINGS = "job_listings";

  private List<String> searchTitles(String keywords) throws Exception {
    refreshIndices();
    MockHttpServletResponse r = call(get(API + "/job-listings").param("keywords", keywords), null);
    assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
    List<String> titles = new ArrayList<>();
    body(r).path("items").forEach(i -> titles.add(i.path("title").asText()));
    return titles;
  }

  @Test
  @DisplayName(
      "T-BC12-I05 / AC-BC12-12: the initializer created versioned indices behind the aliases; an Arabic"
          + " query hits the Arabic title, an English one the English title (also stemmed); documents with"
          + " searchable=false are never returned")
  void arabicAndEnglishAnalyzers() throws Exception {
    assertThat(openSearch("GET", "/_alias/job_listings", null).fieldNames().next())
        .isEqualTo("job_listings_v1");
    assertThat(openSearch("GET", "/_alias/saved_search_queries", null).fieldNames().next())
        .isEqualTo("saved_search_queries_v1");
    publish(posting(newJob()).title("محاسب مالي").summary("وصف الوظيفة"));
    publish(posting(newJob()).title("Senior Accountant").summary("Keeps the books"));
    publish(posting(newJob()).title("Accountant (paused)").status("PAUSED"));
    publish(posting(newJob()).title("Accountant (private)").visibility("PRIVATE"));
    publish(posting(newJob()).title("Chef"));

    assertThat(searchTitles("محاسب")).containsExactly("محاسب مالي");
    assertThat(searchTitles("accountant")).containsExactly("Senior Accountant");
    assertThat(searchTitles("accountants")).containsExactly("Senior Accountant");
  }

  @Test
  @DisplayName(
      "package 5.1: the document stores every listing field under its package name; JSON-LD is stored,"
          + " the logo URL comes from BC-03")
  void documentFields() throws Exception {
    EmployerId acme = newEmployer();
    DocumentId logo = new DocumentId(UUID.randomUUID());
    employer(acme, "ACME", logo, "FINANCE", true);
    JobPostingId job = newJob();
    postings.putJsonLd(job, "{\"@type\":\"JobPosting\"}");

    publish(
        posting(job).employer(acme).title("Accountant").skills("S1", "S2").governorate("PS-NBS"));

    JsonNode d = osDocument(LISTINGS, job.value().toString());
    assertThat(d.path("title").asText()).isEqualTo("Accountant");
    assertThat(d.path("searchable").asBoolean()).isTrue();
    assertThat(d.path("status").asText()).isEqualTo("ACTIVE");
    assertThat(d.path("employerId").asText()).isEqualTo(acme.value().toString());
    assertThat(d.path("companyName").asText()).isEqualTo("ACME");
    assertThat(d.path("sectorCode").asText()).isEqualTo("FINANCE");
    assertThat(d.path("hasVerifiedBadge").asBoolean()).isTrue();
    assertThat(d.path("governorate").asText()).isEqualTo("PS-NBS");
    assertThat(d.path("postingSourceType").asText()).isEqualTo("EMPLOYER");
    assertThat(d.path("logoUrl").asText())
        .isEqualTo(FakeUpstreamDocumentStore.urlOf(logo).toString());
    assertThat(d.path("skillCodes")).hasSize(2);
    assertThat(d.path("schemaOrgJsonLd").asText()).isEqualTo("{\"@type\":\"JobPosting\"}");
    assertThat(d.has("lastEventAt")).isTrue();
  }

  @Test
  @DisplayName(
      "INV-BC12-02 / Q-BC12-P10: the script ignores an older JobUpdated and applies a newer one")
  void olderJobEventIsIgnoredByTheIndex() throws Exception {
    JobPostingId job = newJob();
    publish(posting(job).title("Version one"));
    postings.put(posting(job).title("Version two").build());

    deliverAndWait(
        JOB_POSTING,
        envelopeAt(Instant.now().minus(Duration.ofHours(2)), new JobUpdated(job, List.of("title"))),
        ON_JOB_UPDATED);
    assertThat(osDocument(LISTINGS, job.value().toString()).path("title").asText())
        .isEqualTo("Version one");

    deliverAndWait(
        JOB_POSTING,
        envelopeAt(Instant.now().plus(Duration.ofHours(2)), new JobUpdated(job, List.of("title"))),
        ON_JOB_UPDATED);
    assertThat(osDocument(LISTINGS, job.value().toString()).path("title").asText())
        .isEqualTo("Version two");
  }

  @Test
  @DisplayName(
      "T-BC12-A16 / AC-BC12-33: #28 hides the listing at once (document kept, searchable=false) and the next"
          + " search excludes it")
  void suspensionHidesTheListing() throws Exception {
    JobPostingId job = publish(posting(newJob()).title("Accountant"));
    assertThat(searchTitles("accountant")).containsExactly("Accountant");

    deliverAndWait(
        JOB_POSTING,
        envelope(
            new JobSuspended(
                job, JobSuspensionReason.POLICY_VIOLATION, new AdminId(UUID.randomUUID()))),
        ON_JOB_SUSPENDED);

    JsonNode d = osDocument(LISTINGS, job.value().toString());
    assertThat(d.path("searchable").asBoolean()).isFalse();
    assertThat(d.path("status").asText()).isEqualTo("SUSPENDED");
    assertThat(searchTitles("accountant")).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC12-A22 / AC-BC12-31 / INV-BC12-02: update-by-query sets and removes the badge on every listing of"
          + " the employer; an older #21a delivered afterwards does not restore it (badgeEventAt guard)")
  void badgeGuardOnTheIndex() throws Exception {
    EmployerId acme = newEmployer();
    employer(acme, "ACME", null, "FINANCE", false);
    List<JobPostingId> jobs = new ArrayList<>();
    for (int i = 0; i < 3; i++) {
      jobs.add(publish(posting(newJob()).employer(acme)));
    }
    JobPostingId other = publish(posting(newJob()).employer(newEmployer()));
    Instant base = Instant.now();

    deliverAndWait(
        EMPLOYER,
        envelopeAt(base.plus(Duration.ofHours(1)), new EmployerVerified(acme, "REGISTRY", base)),
        ON_VERIFIED);
    for (JobPostingId j : jobs) {
      assertThat(osDocument(LISTINGS, j.value().toString()).path("hasVerifiedBadge").asBoolean())
          .isTrue();
    }
    assertThat(osDocument(LISTINGS, other.value().toString()).path("hasVerifiedBadge").asBoolean())
        .isFalse();

    deliverAndWait(
        EMPLOYER,
        envelopeAt(
            base.plus(Duration.ofHours(3)), new EmployerVerificationRevoked(acme, "FRAUD", base)),
        ON_REVOKED);
    deliverAndWait(
        EMPLOYER,
        envelopeAt(base.plus(Duration.ofHours(2)), new EmployerVerified(acme, "REGISTRY", base)),
        ON_VERIFIED);

    for (JobPostingId j : jobs) {
      JsonNode d = osDocument(LISTINGS, j.value().toString());
      assertThat(d.path("hasVerifiedBadge").asBoolean()).isFalse();
      assertThat(Instant.parse(d.path("badgeEventAt").asText()).toEpochMilli())
          .isEqualTo(base.plus(Duration.ofHours(3)).toEpochMilli());
    }
  }

  @Test
  @DisplayName("T-BC12-A17: #21c refreshes name, logo and sector on every listing of the employer")
  void employerProfileUpdateReachesAllListings() throws Exception {
    EmployerId acme = newEmployer();
    employer(acme, "ACME", null, "FINANCE", false);
    JobPostingId a = publish(posting(newJob()).employer(acme));
    JobPostingId b = publish(posting(newJob()).employer(acme));
    DocumentId logo = new DocumentId(UUID.randomUUID());
    employer(acme, "ACME Holdings", logo, "IT", false);

    deliverAndWait(
        EMPLOYER,
        envelope(new EmployerProfileUpdated(acme, List.of("name"))),
        "job-discovery.OnEmployerProfileUpdated");

    for (JobPostingId j : List.of(a, b)) {
      JsonNode d = osDocument(LISTINGS, j.value().toString());
      assertThat(d.path("companyName").asText()).isEqualTo("ACME Holdings");
      assertThat(d.path("sectorCode").asText()).isEqualTo("IT");
      assertThat(d.path("logoUrl").asText())
          .isEqualTo(FakeUpstreamDocumentStore.urlOf(logo).toString());
    }
  }

  private List<String> titlesOf(String... params) throws Exception {
    refreshIndices();
    var request = get(API + "/job-listings").param("governorates", "PS-RBH");
    for (int i = 0; i < params.length; i += 2) {
      request = request.param(params[i], params[i + 1]);
    }
    MockHttpServletResponse r = call(request, null);
    assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
    List<String> titles = new ArrayList<>();
    body(r).path("items").forEach(i -> titles.add(i.path("title").asText()));
    return titles;
  }

  private long totalOf(String... params) throws Exception {
    var request = get(API + "/job-listings").param("governorates", "PS-RBH");
    for (int i = 0; i < params.length; i += 2) {
      request = request.param(params[i], params[i + 1]);
    }
    return body(call(request, null)).path("total").asLong();
  }

  @Test
  @DisplayName(
      "AC-BC12-02 / AC-BC12-14 / AC-BC12-20: the real index translates deadlineBefore, postedWithin and a multi-valued"
          + " skill filter, both sorts (DEADLINE ascending, DATE_POSTED newest first) and paging with the total")
  void rangesSortsAndPagingOnTheRealIndex() throws Exception {
    Instant now = Instant.now();
    publish(
        posting(newJob())
            .title("A")
            .deadline(in(10))
            .publishedAt(now.minus(Duration.ofDays(1)))
            .skills("S1"));
    publish(
        posting(newJob())
            .title("B")
            .deadline(in(20))
            .publishedAt(now.minus(Duration.ofDays(3)))
            .skills("S1", "S2"));
    publish(
        posting(newJob())
            .title("C")
            .deadline(in(30))
            .publishedAt(now.minus(Duration.ofDays(10)))
            .skills("S2"));
    publish(
        posting(newJob())
            .title("D")
            .deadline(in(40))
            .publishedAt(now.minus(Duration.ofDays(40)))
            .skills("S3"));
    publish(
        posting(newJob())
            .title("E")
            .deadline(in(50))
            .publishedAt(now.minus(Duration.ofHours(2)))
            .skills("S1"));

    assertThat(titlesOf("deadlineBefore", in(25).toString(), "sort", "DEADLINE"))
        .containsExactly("A", "B");
    assertThat(titlesOf("postedWithin", "LAST_7_DAYS", "sort", "DATE_POSTED"))
        .containsExactly("E", "A", "B");
    assertThat(titlesOf("skills", "S2", "sort", "DEADLINE")).containsExactly("B", "C");
    assertThat(titlesOf("sort", "DATE_POSTED")).containsExactly("E", "A", "B", "C", "D");
    assertThat(titlesOf("sort", "DEADLINE", "size", "2", "page", "0")).containsExactly("A", "B");
    assertThat(titlesOf("sort", "DEADLINE", "size", "2", "page", "1")).containsExactly("C", "D");
    assertThat(titlesOf("sort", "DEADLINE", "size", "2", "page", "2")).containsExactly("E");
    assertThat(totalOf("sort", "DEADLINE", "size", "2", "page", "1")).isEqualTo(5);
  }
}
