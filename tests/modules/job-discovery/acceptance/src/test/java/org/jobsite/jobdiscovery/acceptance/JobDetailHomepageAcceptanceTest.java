package org.jobsite.jobdiscovery.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.posting;
import static org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness.guest;
import static org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness.seekerViewer;
import static org.jobsite.jobdiscovery.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobdiscovery.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness;
import org.jobsite.jobdiscovery.application.query.GetHomepageJobs;
import org.jobsite.jobdiscovery.application.query.GetJobDetail;
import org.jobsite.jobdiscovery.domain.model.HomepageJobs;
import org.jobsite.jobdiscovery.domain.model.JobDetail;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-12")
@DisplayName("BC-12 job detail, SEO and homepage sections (slice S5)")
class JobDetailHomepageAcceptanceTest {

  private static final String DASH = "\u2013";

  private JobDiscoveryHarness h;

  @BeforeEach
  void setUp() {
    h = new JobDiscoveryHarness();
  }

  private Result<JobDetail> detail(
      org.jobsite.jobdiscovery.domain.model.Viewer viewer, JobPostingId id) {
    return h.bus.ask(new GetJobDetail(id, viewer, Language.EN));
  }

  private Result<HomepageJobs> homepage(int latest) {
    return h.bus.ask(new GetHomepageJobs(guest(), latest));
  }

  @Test
  @DisplayName(
      "T-BC12-A09 / AC-BC12-01 / AC-BC12-04 / AC-BC12-05: a guest reads a partner job with its source,"
          + " backlink, SEO data and the stored JSON-LD; BC-07 is not called")
  void partnerJobDetail() {
    JobPostingId id = h.newJob();
    h.postings.putJsonLd(id, "{\"@type\":\"JobPosting\",\"title\":\"Accountant\"}");
    h.publish(
        posting(id)
            .partner("samplejobsite.ps", "https://samplejobsite.ps/j/9")
            .title("Accountant")
            .summary("Keeps the books of a medium company.")
            .skills("S1", "S2")
            .education("BACHELOR")
            .experience(2, 5)
            .occupation("OCC-ACCOUNTANT")
            .governorate("PS-NBS"));
    int readsBefore = h.postings.reads();

    JobDetail d = assertSuccess(detail(guest(), id));

    assertThat(d.card().jobPostingId()).isEqualTo(id.value());
    assertThat(d.card().title()).isEqualTo("Accountant");
    assertThat(d.card().postingSourceType()).isEqualTo("PARTNER");
    assertThat(d.card().sourceName()).isEqualTo("samplejobsite.ps");
    assertThat(d.card().backlinkUrl()).hasToString("https://samplejobsite.ps/j/9");
    assertThat(d.card().governorate()).isEqualTo("PS-NBS");
    assertThat(d.summary()).isEqualTo("Keeps the books of a medium company.");
    assertThat(d.skillCodes()).containsExactlyInAnyOrder("S1", "S2");
    assertThat(d.educationLevel()).isEqualTo("BACHELOR");
    assertThat(d.experienceMin()).isEqualTo(2);
    assertThat(d.experienceMax()).isEqualTo(5);
    assertThat(d.occupationCode()).isEqualTo("OCC-ACCOUNTANT");
    assertThat(d.schemaOrgJsonLd())
        .isEqualTo("{\"@type\":\"JobPosting\",\"title\":\"Accountant\"}");
    assertThat(d.seo().title()).isEqualTo("Accountant " + DASH + " samplejobsite.ps");
    assertThat(d.seo().description()).isEqualTo("Keeps the books of a medium company.");
    assertThat(d.seo().canonicalPath()).isEqualTo("/jobs/" + id.value());
    assertThat(d.matchPercentage()).isNull();
    assertThat(h.postings.reads()).isEqualTo(readsBefore);
    assertThat(h.matching.calls()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC12-U13 level A / AC-BC12-05: the SEO description is the first 160 characters of the summary")
  void seoDescriptionIsCutAt160() {
    JobPostingId exact = h.publish(posting(h.newJob()).summary("x".repeat(160)));
    JobPostingId longer = h.publish(posting(h.newJob()).summary("y".repeat(159) + "ZZ"));

    assertThat(assertSuccess(detail(guest(), exact)).seo().description())
        .isEqualTo("x".repeat(160));
    assertThat(assertSuccess(detail(guest(), longer)).seo().description())
        .isEqualTo("y".repeat(159) + "Z");
  }

  @Test
  @DisplayName("AC-BC12-05: a posting without JSON-LD has a null schemaOrgJsonLd")
  void missingJsonLd() {
    JobPostingId id = h.publish(posting(h.newJob()));

    assertThat(assertSuccess(detail(guest(), id)).schemaOrgJsonLd()).isNull();
  }

  @Test
  @DisplayName(
      "T-BC12-A10 / AC-BC12-03 / INV-BC12-01: paused, expired, archived, suspended, private and unknown"
          + " jobs have no detail: JOB_DISCOVERY_JOB_NOT_FOUND")
  void nonSearchableJobsAreNotFound() {
    JobPostingId paused = h.publish(posting(h.newJob()));
    JobPostingId expired = h.publish(posting(h.newJob()));
    JobPostingId archived = h.publish(posting(h.newJob()));
    JobPostingId suspended = h.publish(posting(h.newJob()));
    JobPostingId priv = h.publish(posting(h.newJob()).visibility("PRIVATE"));
    h.paused(paused);
    h.expired(expired);
    h.archived(archived);
    h.suspended(suspended);

    for (JobPostingId id : List.of(paused, expired, archived, suspended, priv, h.newJob())) {
      assertFailure(detail(guest(), id), "JOB_DISCOVERY_JOB_NOT_FOUND", ErrorKind.NOT_FOUND);
      assertFailure(
          detail(seekerViewer(h.newSeeker()), id),
          "JOB_DISCOVERY_JOB_NOT_FOUND",
          ErrorKind.NOT_FOUND);
    }
  }

  @Test
  @DisplayName(
      "T-BC12-A09 / INV-BC12-09: a seeker's detail carries the match percentage; if BC-11 fails it is null"
          + " and the detail still succeeds")
  void seekerDetailHasTheMatchPercentage() {
    JobSeekerId seeker = h.newSeeker();
    JobPostingId id = h.publish(posting(h.newJob()));
    h.matching.score(id, 77);

    JobDetail d = assertSuccess(detail(seekerViewer(seeker), id));
    assertThat(d.matchPercentage()).isEqualTo(77);
    assertThat(h.matching.percentageCalls().get(0).jobs()).containsExactly(id);

    h.matching.failWithUnavailable();
    assertThat(assertSuccess(detail(seekerViewer(seeker), id)).matchPercentage()).isNull();
  }

  @Test
  @DisplayName(
      "T-BC12-A21 / AC-BC12-08: the homepage shows the 10 newest searchable jobs and the featured ones"
          + " from BC-06 in the editor's order, dropping non-searchable and unknown ids")
  void homepageSections() {
    List<JobPostingId> jobs = new ArrayList<>();
    for (int i = 0; i < 15; i++) {
      jobs.add(
          h.publish(
              posting(h.newJob())
                  .publishedAt(JobDiscoveryHarness.T0.minus(Duration.ofHours(15 - i)))));
    }
    JobPostingId expiredFeatured = jobs.get(2);
    h.expired(expiredFeatured);
    h.featured.featured(jobs.get(5), expiredFeatured, h.newJob(), jobs.get(1));

    HomepageJobs home = assertSuccess(homepage(10));

    assertThat(home.latest())
        .extracting(JobDiscoveryHarness::idOf)
        .containsExactly(
            jobs.get(14),
            jobs.get(13),
            jobs.get(12),
            jobs.get(11),
            jobs.get(10),
            jobs.get(9),
            jobs.get(8),
            jobs.get(7),
            jobs.get(6),
            jobs.get(5));
    assertThat(home.featured())
        .extracting(JobDiscoveryHarness::idOf)
        .containsExactly(jobs.get(5), jobs.get(1));
  }

  @Test
  @DisplayName("T-BC12-A21: latest honours the requested limit and never lists non-searchable jobs")
  void latestLimitAndVisibility() {
    JobPostingId old =
        h.publish(
            posting(h.newJob()).publishedAt(JobDiscoveryHarness.T0.minus(Duration.ofDays(2))));
    JobPostingId hidden =
        h.publish(
            posting(h.newJob()).publishedAt(JobDiscoveryHarness.T0.minus(Duration.ofDays(1))));
    JobPostingId newest = h.publish(posting(h.newJob()));
    h.paused(hidden);

    assertThat(assertSuccess(homepage(10)).latest())
        .extracting(JobDiscoveryHarness::idOf)
        .containsExactly(newest, old);
    assertThat(assertSuccess(homepage(1)).latest())
        .extracting(JobDiscoveryHarness::idOf)
        .containsExactly(newest);
    assertThat(assertSuccess(homepage(10)).featured()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC12-09: a newly published job appears at the top of latest without any manual edit")
  void newJobAppearsInLatest() {
    h.publish(posting(h.newJob()).publishedAt(JobDiscoveryHarness.T0.minus(Duration.ofDays(1))));
    assertThat(assertSuccess(homepage(10)).latest()).hasSize(1);

    JobPostingId fresh = h.publish(posting(h.newJob()).title("Fresh"));

    assertThat(assertSuccess(homepage(10)).latest().get(0).title()).isEqualTo("Fresh");
    assertThat(assertSuccess(homepage(10)).latest().get(0).jobPostingId()).isEqualTo(fresh.value());
  }

  @Test
  @DisplayName("T-BC12-A35: featured ids are the kernel JobPostingIds of BC-06, used as they are")
  void featuredIdsAreTypedAndUsedAsTheyAre() {
    JobPostingId j5 = h.publish(posting(h.newJob()).title("J5"));
    h.featured.featured(j5);

    HomepageJobs home = assertSuccess(homepage(10));

    assertThat(home.featured()).hasSize(1);
    assertThat(home.featured().get(0).jobPostingId()).isEqualTo(j5.value());
    assertThat(home.featured().get(0).title()).isEqualTo("J5");
  }
}
