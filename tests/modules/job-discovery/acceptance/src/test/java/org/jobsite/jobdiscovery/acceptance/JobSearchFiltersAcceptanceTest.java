package org.jobsite.jobdiscovery.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.crit;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.none;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.posting;
import static org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness.guest;
import static org.jobsite.jobdiscovery.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobdiscovery.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness;
import org.jobsite.jobdiscovery.domain.model.JobSearchResult;
import org.jobsite.jobdiscovery.domain.model.PageRequest;
import org.jobsite.jobdiscovery.domain.model.PostedWithin;
import org.jobsite.jobdiscovery.domain.model.SortOrder;
import org.jobsite.jobdiscovery.domain.model.TermsFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-12")
@DisplayName("BC-12 search: visibility, filters, validation, sort and paging (slice S3)")
class JobSearchFiltersAcceptanceTest {

  private JobDiscoveryHarness h;

  @BeforeEach
  void setUp() {
    h = new JobDiscoveryHarness();
  }

  private JobPostingId job(org.jobsite.jobdiscovery.acceptance.support.Fixtures.Posting p) {
    return h.publish(p);
  }

  @Test
  @DisplayName(
      "T-BC12-A01 / AC-BC12-01 / AC-BC12-03 / INV-BC12-01 / AC-BC12-22: a guest sees only the"
          + " ACTIVE+PUBLIC job, with no match percentage; BC-11 is not called")
  void guestSeesOnlySearchableJobs() {
    JobPostingId active = job(posting(h.newJob()).title("Active"));
    JobPostingId paused = job(posting(h.newJob()));
    JobPostingId expired = job(posting(h.newJob()));
    JobPostingId suspended = job(posting(h.newJob()));
    job(posting(h.newJob()).visibility("PRIVATE"));
    h.paused(paused);
    h.expired(expired);
    h.suspended(suspended);

    Result<JobSearchResult> r = h.search(guest(), none());

    assertThat(JobDiscoveryHarness.ids(r)).containsExactly(active);
    assertThat(r.value().total()).isEqualTo(1);
    assertThat(r.value().items().get(0).matchPercentage()).isNull();
    assertThat(r.value().recommendedForYou()).isEmpty();
    assertThat(r.value().matchDegraded()).isFalse();
    assertThat(h.matching.calls()).isZero();
    assertThat(h.index.lastSpec().query().filters())
        .contains(new TermsFilter("searchable", List.of("true")));
  }

  @Test
  @DisplayName(
      "AC-BC12-02: filtering by location, locality, sector or date posted returns only matching"
          + " searchable jobs")
  void locationSectorAndDatePostedFilters() {
    var itEmployer = h.newEmployer();
    h.employer(itEmployer, "IT Co", null, "IT", false);
    var finEmployer = h.newEmployer();
    h.employer(finEmployer, "Fin Co", null, "FINANCE", false);
    JobPostingId rbhIt =
        job(
            posting(h.newJob())
                .employer(itEmployer)
                .governorate("PS-RBH")
                .locality("RBH-CITY")
                .publishedAt(JobDiscoveryHarness.T0.minus(Duration.ofHours(2))));
    JobPostingId rbhFin =
        job(
            posting(h.newJob())
                .employer(finEmployer)
                .governorate("PS-RBH")
                .locality("RBH-BIREH")
                .publishedAt(JobDiscoveryHarness.T0.minus(Duration.ofDays(3))));
    JobPostingId nbsFin =
        job(
            posting(h.newJob())
                .employer(finEmployer)
                .governorate("PS-NBS")
                .publishedAt(JobDiscoveryHarness.T0.minus(Duration.ofDays(20))));
    JobPostingId paused = job(posting(h.newJob()).employer(itEmployer).governorate("PS-RBH"));
    h.paused(paused);

    assertThat(h.searchIds(guest(), crit().governorate("PS-RBH").build()))
        .containsExactlyInAnyOrder(rbhIt, rbhFin);
    assertThat(h.searchIds(guest(), crit().location("PS-RBH", "RBH-CITY").build()))
        .containsExactly(rbhIt);
    assertThat(h.searchIds(guest(), crit().governorate("PS-NBS").governorate("PS-HBN").build()))
        .containsExactly(nbsFin);
    assertThat(h.searchIds(guest(), crit().sectors("FINANCE").build()))
        .containsExactlyInAnyOrder(rbhFin, nbsFin);
    assertThat(h.searchIds(guest(), crit().postedWithin(PostedWithin.LAST_24_HOURS).build()))
        .containsExactly(rbhIt);
    assertThat(h.searchIds(guest(), crit().postedWithin(PostedWithin.LAST_7_DAYS).build()))
        .containsExactlyInAnyOrder(rbhIt, rbhFin);
    assertThat(h.searchIds(guest(), crit().postedWithin(PostedWithin.LAST_30_DAYS).build()))
        .containsExactlyInAnyOrder(rbhIt, rbhFin, nbsFin);
  }

  @Test
  @DisplayName(
      "AC-BC12-14: salary, experience, education, skill, contract type and deadline filters each"
          + " keep only the matching jobs")
  void everyOtherFilterWorks() {
    JobPostingId inRange =
        job(
            posting(h.newJob())
                .salary(1200, 1800)
                .experience(3, 4)
                .education("BACHELOR")
                .skills("S1", "S2")
                .contractType("PART_TIME")
                .deadline(LocalDate.of(2027, 1, 10)));
    JobPostingId overlapping =
        job(
            posting(h.newJob())
                .salary(1500, 3000)
                .experience(4, 9)
                .education("HIGH_SCHOOL")
                .skills("S3")
                .contractType("FULL_TIME")
                .deadline(LocalDate.of(2027, 1, 15)));
    job(
        posting(h.newJob())
            .salary(3000, 4000)
            .experience(8, 10)
            .education("MASTER")
            .skills("S4")
            .contractType("FULL_TIME")
            .deadline(LocalDate.of(2027, 2, 1)));

    assertThat(h.searchIds(guest(), crit().salary(1000, 2000).build()))
        .containsExactlyInAnyOrder(inRange, overlapping);
    assertThat(h.searchIds(guest(), crit().experience(2, 5).build()))
        .containsExactlyInAnyOrder(inRange, overlapping);
    assertThat(h.searchIds(guest(), crit().education("BACHELOR", 3).build()))
        .containsExactlyInAnyOrder(inRange, overlapping);
    assertThat(h.searchIds(guest(), crit().skills("S1").build())).containsExactly(inRange);
    assertThat(h.searchIds(guest(), crit().contractTypes(ContractType.PART_TIME).build()))
        .containsExactly(inRange);
    assertThat(h.searchIds(guest(), crit().deadlineBefore(LocalDate.of(2027, 1, 15)).build()))
        .containsExactlyInAnyOrder(inRange, overlapping);
  }

  @Test
  @DisplayName("AC-BC12-15: filters combine with AND")
  void filtersCombineWithAnd() {
    JobPostingId both = job(posting(h.newJob()).governorate("PS-RBH").contractType("FULL_TIME"));
    job(posting(h.newJob()).governorate("PS-RBH").contractType("PART_TIME"));
    job(posting(h.newJob()).governorate("PS-NBS").contractType("FULL_TIME"));

    assertThat(
            h.searchIds(
                guest(),
                crit().governorate("PS-RBH").contractTypes(ContractType.FULL_TIME).build()))
        .containsExactly(both);
  }

  @Test
  @DisplayName(
      "T-BC12-A07 / AC-BC12-16 / INV-BC12-07: an unknown skill, sector, governorate, locality or"
          + " training code is rejected UNKNOWN_TAXONOMY_CODE; a retired skill is unknown")
  void unknownCodesAreRejected() {
    job(posting(h.newJob()));

    for (var criteria :
        List.of(
            crit().skills("NOPE").build(),
            crit().skills("S9").build(),
            crit().sectors("NOPE").build(),
            crit().governorate("NOPE").build(),
            crit().location("PS-RBH", "NOPE").build(),
            crit().trainings("NOPE").build())) {
      assertFailure(
          h.search(guest(), criteria), "JOB_DISCOVERY_UNKNOWN_TAXONOMY_CODE", ErrorKind.VALIDATION);
    }
    assertThat(h.index.specs()).isEmpty();
  }

  @Test
  @DisplayName("T-BC12-A29 / AC-BC12-39: trainings are validated but do not change the results")
  void trainingsAreAcceptedAndIgnored() {
    job(posting(h.newJob()).title("One"));
    job(posting(h.newJob()).title("Two"));

    Result<JobSearchResult> without = h.search(guest(), none());
    Result<JobSearchResult> with = h.search(guest(), crit().trainings("TP1").build());

    assertThat(JobDiscoveryHarness.ids(with)).isEqualTo(JobDiscoveryHarness.ids(without));
    assertThat(with.value().total()).isEqualTo(without.value().total());
  }

  @Test
  @DisplayName(
      "T-BC12-A07 / INV-BC12-07 / package 7: keywords must be non-blank and at most 200 characters;"
          + " BC-09 is not asked for invalid input")
  void keywordLimits() {
    job(posting(h.newJob()).title("a"));

    assertSuccess(h.search(guest(), crit().keywords("a".repeat(200)).build()));
    assertFailure(
        h.search(guest(), crit().keywords("a".repeat(201)).build()),
        "JOB_DISCOVERY_INVALID_CRITERIA",
        ErrorKind.VALIDATION);
    assertFailure(
        h.search(guest(), crit().keywords("   ").build()),
        "JOB_DISCOVERY_INVALID_CRITERIA",
        ErrorKind.VALIDATION);
    assertThat(h.understanding.asked()).containsExactly("a".repeat(200));
  }

  @Test
  @DisplayName(
      "T-BC12-A01 / INV-BC12-11: an index outage is JOB_DISCOVERY_SEARCH_UNAVAILABLE (503)")
  void indexOutage() {
    job(posting(h.newJob()));
    h.index.down(true);

    assertFailure(
        h.search(guest(), none()), "JOB_DISCOVERY_SEARCH_UNAVAILABLE", ErrorKind.UNAVAILABLE);
  }

  @Test
  @DisplayName("AC-BC12-11: total counts every hit and a page holds at most size items")
  void paging() {
    List<JobPostingId> jobs = new java.util.ArrayList<>();
    for (int i = 0; i < 5; i++) {
      jobs.add(job(posting(h.newJob())));
    }

    Result<JobSearchResult> second =
        h.search(guest(), none(), SortOrder.RELEVANCE_OR_MATCH, new PageRequest(1, 2));

    assertThat(second.value().total()).isEqualTo(5);
    assertThat(JobDiscoveryHarness.ids(second)).containsExactly(jobs.get(2), jobs.get(3));
    assertThat(h.index.lastSpec().from()).isEqualTo(2);
    assertThat(h.index.lastSpec().size()).isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC12-A01 / AC-BC12-20: DEADLINE sorts by deadline ascending, DATE_POSTED by date descending")
  void sorting() {
    JobPostingId a =
        job(
            posting(h.newJob())
                .deadline(LocalDate.of(2027, 3, 1))
                .publishedAt(JobDiscoveryHarness.T0.minus(Duration.ofDays(2))));
    JobPostingId b =
        job(
            posting(h.newJob())
                .deadline(LocalDate.of(2027, 1, 1))
                .publishedAt(JobDiscoveryHarness.T0.minus(Duration.ofDays(1))));
    JobPostingId c =
        job(
            posting(h.newJob())
                .deadline(LocalDate.of(2027, 2, 1))
                .publishedAt(JobDiscoveryHarness.T0.minus(Duration.ofDays(3))));

    assertThat(
            JobDiscoveryHarness.ids(
                h.search(guest(), none(), SortOrder.DEADLINE, new PageRequest(0, 10))))
        .containsExactly(b, c, a);
    assertThat(
            JobDiscoveryHarness.ids(
                h.search(guest(), none(), SortOrder.DATE_POSTED, new PageRequest(0, 10))))
        .containsExactly(b, a, c);
  }
}
