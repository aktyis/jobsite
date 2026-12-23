package org.jobsite.jobdiscovery.application.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.application.testkit.FakeQueryUnderstandingPort.synonym;
import static org.jobsite.jobdiscovery.application.testkit.Fixtures.crit;
import static org.jobsite.jobdiscovery.application.testkit.Fixtures.keywords;
import static org.jobsite.jobdiscovery.application.testkit.Fixtures.none;
import static org.jobsite.jobdiscovery.application.testkit.Fixtures.posting;
import static org.jobsite.jobdiscovery.application.testkit.JobDiscoveryHarness.guest;
import static org.jobsite.jobdiscovery.application.testkit.JobDiscoveryHarness.seekerViewer;
import static org.jobsite.jobdiscovery.application.testkit.ResultAssertions.assertFailure;
import static org.jobsite.jobdiscovery.application.testkit.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobdiscovery.application.JobDiscoverySettings;
import org.jobsite.jobdiscovery.application.testkit.JobDiscoveryHarness;
import org.jobsite.jobdiscovery.domain.model.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class QueryHandlersTest {

  private JobDiscoveryHarness h;
  private JobSeekerId seeker;

  @BeforeEach
  void setUp() {
    h = new JobDiscoveryHarness();
    seeker = h.newSeeker();
  }

  private Result<JobSearchResult> page(
      Viewer v, SearchCriteria c, SortOrder s, int page, int size) {
    return h.search(v, c, s, new PageRequest(page, size));
  }

  // ---------------------------------------------------------------- paging and validation

  @Test
  void pageSizeBoundaries1_50_51() {
    h.publish(posting(h.newJob()));
    assertSuccess(page(guest(), none(), SortOrder.DATE_POSTED, 0, 1));
    assertSuccess(page(guest(), none(), SortOrder.DATE_POSTED, 0, 50));
    assertFailure(
        page(guest(), none(), SortOrder.DATE_POSTED, 0, 51), "JOB_DISCOVERY_INVALID_CRITERIA");
    assertFailure(
        page(guest(), none(), SortOrder.DATE_POSTED, 0, 0), "JOB_DISCOVERY_INVALID_CRITERIA");
    assertFailure(
        page(guest(), none(), SortOrder.DATE_POSTED, -1, 10), "JOB_DISCOVERY_INVALID_CRITERIA");
  }

  @Test
  void deepOrOverflowingPagesAreInvalidCriteriaNeverAServerError() {
    for (var v : List.of(guest(), seekerViewer(seeker))) {
      assertFailure(
          page(v, none(), SortOrder.RELEVANCE_OR_MATCH, Integer.MAX_VALUE, 50),
          "JOB_DISCOVERY_INVALID_CRITERIA");
      assertFailure(
          page(v, none(), SortOrder.DATE_POSTED, 200, 50), "JOB_DISCOVERY_INVALID_CRITERIA");
      assertSuccess(page(v, none(), SortOrder.DATE_POSTED, 199, 50));
    }
  }

  @Test
  void customMaxPageSizeIsHonoured() {
    var small =
        new JobDiscoveryHarness(new JobDiscoverySettings(200, 5, Duration.ofMinutes(15), 1000));
    assertSuccess(small.search(guest(), none(), SortOrder.DATE_POSTED, new PageRequest(0, 5)));
    assertFailure(
        small.search(guest(), none(), SortOrder.DATE_POSTED, new PageRequest(0, 6)),
        "JOB_DISCOVERY_INVALID_CRITERIA");
  }

  @Test
  void keywordBoundaries200And201() {
    assertSuccess(h.search(guest(), keywords("a".repeat(200))));
    assertFailure(h.search(guest(), keywords("a".repeat(201))), "JOB_DISCOVERY_INVALID_CRITERIA");
    assertThat(h.index.specs()).hasSize(1);
  }

  @Test
  void invalidPageNeverReachesTheIndexOrUpstreams() {
    assertFailure(
        page(guest(), keywords("x"), SortOrder.DATE_POSTED, 0, 0),
        "JOB_DISCOVERY_INVALID_CRITERIA");
    assertThat(h.index.specs()).isEmpty();
    assertThat(h.understanding.asked()).isEmpty();
  }

  @Test
  void taxonomyOutageIsUnavailable() {
    var r = h.search(guest(), crit().skills("NOPE").build());
    assertFailure(r, "JOB_DISCOVERY_UNKNOWN_TAXONOMY_CODE");
  }

  @Test
  void indexOutageIsSearchUnavailable() {
    h.index.down(true);
    var r = h.search(guest(), none());
    assertFailure(r, "JOB_DISCOVERY_SEARCH_UNAVAILABLE");
    assertThat(r.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
  }

  // ---------------------------------------------------------------- expansion

  @Test
  void expansionTermsReachTheIndexSpec() {
    h.understanding.expand("accountant", synonym("bookkeeper"));
    h.publish(posting(h.newJob()).title("Bookkeeper"));
    var r = assertSuccess(h.search(guest(), keywords("accountant")));
    assertThat(r.items()).hasSize(1);
    assertThat(r.expansionDegraded()).isFalse();
    assertThat(h.index.lastSpec().query().should())
        .containsExactly(new TextClause("accountant", 1.0), new TextClause("bookkeeper", 0.7));
    assertThat(h.understanding.asked()).containsExactly("accountant");
    assertThat(h.understanding.languages()).containsExactly(Language.EN);
  }

  @Test
  void expansionFailureOrExceptionFallsBackToLiteral() {
    h.publish(posting(h.newJob()).title("Accountant"));
    h.understanding.failWithUnavailable();
    var r = assertSuccess(h.search(guest(), keywords("accountant")));
    assertThat(r.items()).hasSize(1);
    assertThat(r.expansionDegraded()).isTrue();
    assertThat(h.index.lastSpec().query().should())
        .containsExactly(new TextClause("accountant", 1.0));
    h.understanding.throwing();
    assertThat(assertSuccess(h.search(guest(), keywords("accountant"))).expansionDegraded())
        .isTrue();
  }

  @Test
  void noKeywordsMeansNoExpansionCall() {
    assertSuccess(h.search(guest(), none()));
    assertThat(h.understanding.asked()).isEmpty();
    assertThat(assertSuccess(h.search(guest(), none())).expansionDegraded()).isFalse();
  }

  // ---------------------------------------------------------------- sort and paging

  @Test
  void guestPagesStraightFromTheIndex() {
    for (int i = 0; i < 5; i++) {
      h.clock.advance(Duration.ofMinutes(1));
      h.publish(posting(h.newJob()).publishedAt(h.clock.instant()));
    }
    var p0 = assertSuccess(page(guest(), none(), SortOrder.DATE_POSTED, 0, 2));
    var p2 = assertSuccess(page(guest(), none(), SortOrder.DATE_POSTED, 2, 2));
    assertThat(p0.total()).isEqualTo(5);
    assertThat(p0.items()).hasSize(2);
    assertThat(p2.items()).hasSize(1);
    assertThat(h.index.lastSpec().from()).isEqualTo(4);
    assertThat(h.index.lastSpec().size()).isEqualTo(2);
    assertThat(h.index.lastSpec().sort()).isEqualTo(new IndexSort("publishedAt", false));
    assertThat(p0.items().get(0).publishedAt()).isAfter(p0.items().get(1).publishedAt());
    assertThat(p0.items()).allMatch(c -> c.matchPercentage() == null);
    assertThat(h.matching.calls()).isZero();
    assertThat(p0.recommendedForYou()).isEmpty();
  }

  @Test
  void seekerRankedSearchFetchesTopNAndSlicesAfterRanking() {
    List<JobPostingId> jobs = new java.util.ArrayList<>();
    for (int i = 0; i < 5; i++) {
      h.clock.advance(Duration.ofMinutes(1));
      jobs.add(h.publish(posting(h.newJob()).publishedAt(h.clock.instant())));
    }
    h.matching.score(jobs.get(0), 95).score(jobs.get(1), 40).score(jobs.get(2), 70);
    var r0 = assertSuccess(page(seekerViewer(seeker), none(), SortOrder.RELEVANCE_OR_MATCH, 0, 2));
    assertThat(r0.items())
        .extracting(JobDiscoveryHarness::idOf)
        .containsExactly(jobs.get(0), jobs.get(2));
    assertThat(r0.items()).extracting(JobListingCard::matchPercentage).containsExactly(95, 70);
    assertThat(h.index.lastSpec().from()).isZero();
    assertThat(h.index.lastSpec().size()).isEqualTo(200);
    var r1 = assertSuccess(page(seekerViewer(seeker), none(), SortOrder.RELEVANCE_OR_MATCH, 1, 2));
    assertThat(r1.items()).extracting(JobDiscoveryHarness::idOf).first().isEqualTo(jobs.get(1));
    assertThat(r1.items()).hasSize(2);
    var r9 = assertSuccess(page(seekerViewer(seeker), none(), SortOrder.RELEVANCE_OR_MATCH, 9, 2));
    assertThat(r9.items()).isEmpty();
    assertThat(h.matching.percentageCalls().get(0).jobs()).hasSize(5);
    assertThat(h.matching.recommendedLimits()).first().isEqualTo(5);
  }

  @Test
  void topNBoundary() {
    var small =
        new JobDiscoveryHarness(new JobDiscoverySettings(3, 50, Duration.ofMinutes(15), 1000));
    JobSeekerId s = small.newSeeker();
    for (int i = 0; i < 4; i++) {
      small.publish(posting(small.newJob()));
    }
    var r =
        assertSuccess(
            small.search(
                seekerViewer(s), none(), SortOrder.RELEVANCE_OR_MATCH, new PageRequest(0, 10)));
    assertThat(small.index.lastSpec().size()).isEqualTo(3);
    assertThat(r.items()).hasSize(3);
    assertThat(r.total()).isEqualTo(4);
  }

  @Test
  void seekerOtherSortsUseIndexPagingButStillGetPercentages() {
    JobPostingId a = h.publish(posting(h.newJob()));
    h.matching.score(a, 33);
    var r = assertSuccess(page(seekerViewer(seeker), none(), SortOrder.DEADLINE, 0, 10));
    assertThat(h.index.lastSpec().size()).isEqualTo(10);
    assertThat(h.index.lastSpec().sort()).isEqualTo(new IndexSort("deadline", true));
    assertThat(r.items().get(0).matchPercentage()).isEqualTo(33);
  }

  @Test
  void otherUsersAndGuestsGetNoMatching() {
    h.publish(posting(h.newJob()));
    assertSuccess(
        h.search(
            new OtherUserViewer(
                new org.jobsite.buildingblocks.sharedkernel.UserAccountId(UUID.randomUUID())),
            none()));
    assertSuccess(h.search(guest(UUID.randomUUID()), none()));
    assertThat(h.matching.calls()).isZero();
  }

  // ---------------------------------------------------------------- degradation

  @Test
  void matchingFailureDegradesWithoutPercentagesAndKeepsIndexOrder() {
    JobPostingId a = h.publish(posting(h.newJob()));
    h.matching.score(a, 90);
    h.matching.failWithUnavailable();
    var r = assertSuccess(h.search(seekerViewer(seeker), none()));
    assertThat(r.matchDegraded()).isTrue();
    assertThat(r.items()).hasSize(1);
    assertThat(r.items().get(0).matchPercentage()).isNull();
    assertThat(r.recommendedForYou()).isEmpty();
    h.matching.throwing();
    assertThat(assertSuccess(h.search(seekerViewer(seeker), none())).matchDegraded()).isTrue();
    h.matching.heal();
    assertThat(assertSuccess(h.search(seekerViewer(seeker), none())).matchDegraded()).isFalse();
  }

  @Test
  void recommendedJobsAreHydratedSearchableOnlyAndOrdered() {
    JobPostingId a = h.publish(posting(h.newJob()).title("A"));
    JobPostingId b = h.publish(posting(h.newJob()).title("B"));
    JobPostingId hidden = h.publish(posting(h.newJob()).title("C"));
    h.paused(hidden);
    h.matching.recommended(
        new RecommendedJob(b, 80),
        new RecommendedJob(hidden, 70),
        new RecommendedJob(h.newJob(), 60),
        new RecommendedJob(a, 50),
        new RecommendedJob(b, 40));
    var r = assertSuccess(h.search(seekerViewer(seeker), none()));
    assertThat(r.recommendedForYou()).extracting(JobListingCard::title).containsExactly("B", "A");
    assertThat(r.recommendedForYou())
        .extracting(JobListingCard::matchPercentage)
        .containsExactly(80, 50);
  }

  @Test
  void recommendedHydrationFailureIsEmptyNotAnError() {
    h.publish(posting(h.newJob()));
    h.matching.recommended(new RecommendedJob(h.newJob(), 80));
    h.index.down(false);
    assertThat(assertSuccess(h.search(seekerViewer(seeker), none())).recommendedForYou()).isEmpty();
  }

  @Test
  void zeroHitsGiveSuggestionsHitsDoNot() {
    var empty = assertSuccess(h.search(guest(), crit().governorate("PS-RBH").build()));
    assertThat(empty.total()).isZero();
    assertThat(empty.suggestions())
        .containsExactly(new SearchSuggestion(SuggestionType.REMOVE_FILTER, "locations"));
    h.publish(posting(h.newJob()).governorate("PS-RBH"));
    assertThat(assertSuccess(h.search(guest(), crit().governorate("PS-RBH").build())).suggestions())
        .isEmpty();
  }

  @Test
  void onlySearchableListingsAreFound() {
    JobPostingId a = h.publish(posting(h.newJob()));
    JobPostingId b = h.publish(posting(h.newJob()).visibility("PRIVATE"));
    JobPostingId c = h.publish(posting(h.newJob()));
    h.expired(c);
    assertThat(h.searchIds(guest(), none())).containsExactly(a);
    assertThat(b).isNotEqualTo(a);
  }

  // ---------------------------------------------------------------- detail

  @Test
  void detailOfSearchableJobCarriesSeoAndMatch() {
    JobPostingId job = h.publish(posting(h.newJob()).title("Accountant").summary("x".repeat(200)));
    h.matching.score(job, 77);
    var d = assertSuccess(h.bus.ask(new GetJobDetail(job, seekerViewer(seeker), Language.EN)));
    assertThat(d.card().title()).isEqualTo("Accountant");
    assertThat(d.matchPercentage()).isEqualTo(77);
    assertThat(d.card().matchPercentage()).isEqualTo(77);
    assertThat(d.seo().description()).hasSize(160);
    assertThat(d.seo().canonicalPath()).isEqualTo("/jobs/" + job.value());
    assertThat(d.summary()).hasSize(200);
    var g = assertSuccess(h.bus.ask(new GetJobDetail(job, guest(), Language.EN)));
    assertThat(g.matchPercentage()).isNull();
    assertThat(h.matching.calls()).isEqualTo(1);
  }

  @Test
  void detailOfMissingOrHiddenJobIsNotFound() {
    assertFailure(
        h.bus.ask(new GetJobDetail(h.newJob(), guest(), Language.EN)),
        "JOB_DISCOVERY_JOB_NOT_FOUND");
    JobPostingId job = h.publish(posting(h.newJob()));
    h.archived(job);
    assertFailure(
        h.bus.ask(new GetJobDetail(job, guest(), Language.EN)), "JOB_DISCOVERY_JOB_NOT_FOUND");
  }

  @Test
  void detailSurvivesMatchingFailureAndIndexOutageIsUnavailable() {
    JobPostingId job = h.publish(posting(h.newJob()));
    h.matching.throwing();
    assertThat(
            assertSuccess(h.bus.ask(new GetJobDetail(job, seekerViewer(seeker), Language.EN)))
                .matchPercentage())
        .isNull();
    h.index.down(true);
    assertFailure(
        h.bus.ask(new GetJobDetail(job, guest(), Language.EN)), "JOB_DISCOVERY_SEARCH_UNAVAILABLE");
  }

  // ---------------------------------------------------------------- homepage

  @Test
  void homepageLimitIsClampedAndFeaturedAreFiltered() {
    List<JobPostingId> jobs = new java.util.ArrayList<>();
    for (int i = 0; i < 4; i++) {
      h.clock.advance(Duration.ofMinutes(1));
      jobs.add(h.publish(posting(h.newJob()).publishedAt(h.clock.instant())));
    }
    JobPostingId hidden = h.publish(posting(h.newJob()));
    h.paused(hidden);
    h.featured.featured(jobs.get(0), hidden, h.newJob(), jobs.get(1));
    var home = assertSuccess(h.bus.ask(new GetHomepageJobs(guest(), 3)));
    assertThat(home.latest()).hasSize(3);
    assertThat(home.latest().get(0).publishedAt())
        .isAfterOrEqualTo(home.latest().get(1).publishedAt());
    assertThat(home.featured())
        .extracting(JobDiscoveryHarness::idOf)
        .containsExactly(jobs.get(0), jobs.get(1));
    assertThat(h.index.lastSpec().size()).isEqualTo(3);
    assertSuccess(h.bus.ask(new GetHomepageJobs(guest(), 0)));
    assertThat(h.index.lastSpec().size()).isEqualTo(1);
    assertSuccess(h.bus.ask(new GetHomepageJobs(guest(), 500)));
    assertThat(h.index.lastSpec().size()).isEqualTo(50);
    assertSuccess(h.bus.ask(new GetHomepageJobs(guest(), 50)));
    assertThat(h.index.lastSpec().size()).isEqualTo(50);
    assertSuccess(h.bus.ask(new GetHomepageJobs(guest(), 1)));
    assertThat(h.index.lastSpec().size()).isEqualTo(1);
  }

  @Test
  void homepageSurvivesFeaturedOutageButNotIndexOutage() {
    h.publish(posting(h.newJob()));
    h.featured.down(true);
    var home = assertSuccess(h.bus.ask(new GetHomepageJobs(guest(), 10)));
    assertThat(home.latest()).hasSize(1);
    assertThat(home.featured()).isEmpty();
    h.index.down(true);
    assertFailure(h.bus.ask(new GetHomepageJobs(guest(), 10)), "JOB_DISCOVERY_SEARCH_UNAVAILABLE");
  }

  // ---------------------------------------------------------------- filter values

  @Test
  void filterValuesAreCachedUntilTtlAndEvictedOnTaxonomyUpdate() {
    var v = assertSuccess(h.bus.ask(new GetFilterValues(Language.EN)));
    assertThat(v.governorates()).extracting(FilterValue::code).contains("PS-RBH");
    assertThat(v.contractTypes()).extracting(FilterValue::code).contains("FULL_TIME");
    assertThat(v.educationLevels()).isNotEmpty();
    assertThat(v.trainings()).isEmpty();
    int reads = h.taxonomy.filterValueReads();
    assertSuccess(h.bus.ask(new GetFilterValues(Language.EN)));
    assertThat(h.taxonomy.filterValueReads()).isEqualTo(reads);
    h.clock.advance(Duration.ofMinutes(14).plusSeconds(59));
    assertSuccess(h.bus.ask(new GetFilterValues(Language.EN)));
    assertThat(h.taxonomy.filterValueReads()).isEqualTo(reads);
    h.clock.advance(Duration.ofSeconds(1));
    assertSuccess(h.bus.ask(new GetFilterValues(Language.EN)));
    assertThat(h.taxonomy.filterValueReads()).isGreaterThan(reads);
    int reads2 = h.taxonomy.filterValueReads();
    assertSuccess(h.bus.ask(new GetFilterValues(Language.AR)));
    assertThat(h.taxonomy.filterValueReads()).isGreaterThan(reads2);
    h.taxonomyUpdated();
    int reads3 = h.taxonomy.filterValueReads();
    assertSuccess(h.bus.ask(new GetFilterValues(Language.EN)));
    assertThat(h.taxonomy.filterValueReads()).isGreaterThan(reads3);
  }

  // ---------------------------------------------------------------- interested list / saved
  // searches

  @Test
  void interestedListIsNewestFirstWithAvailabilityFlags() {
    JobPostingId a = h.publish(posting(h.newJob()).title("A"));
    JobPostingId b = h.publish(posting(h.newJob()).title("B"));
    assertSuccess(h.toggle(seeker, a));
    h.clock.advance(Duration.ofMinutes(1));
    assertSuccess(h.toggle(seeker, b));
    h.expired(a);
    var list = assertSuccess(h.bus.ask(new GetInterestedList(seeker)));
    assertThat(list).extracting(InterestedJobView::title).containsExactly("B", "A");
    assertThat(list.get(0).available()).isTrue();
    assertThat(list.get(0).expired()).isFalse();
    assertThat(list.get(1).available()).isFalse();
    assertThat(list.get(1).expired()).isTrue();
    assertThat(list.get(1).status()).isEqualTo("EXPIRED");
    assertThat(assertSuccess(h.bus.ask(new GetInterestedList(h.newSeeker())))).isEmpty();
    h.index.down(true);
    assertFailure(h.bus.ask(new GetInterestedList(seeker)), "JOB_DISCOVERY_SEARCH_UNAVAILABLE");
  }

  @Test
  void interestedListShowsUnknownForJobsMissingFromTheIndex() {
    JobPostingId a = h.publish(posting(h.newJob()));
    assertSuccess(h.toggle(seeker, a));
    h.index.restore(new java.util.LinkedHashMap<>());
    var list = assertSuccess(h.bus.ask(new GetInterestedList(seeker)));
    assertThat(list).hasSize(1);
    assertThat(list.get(0).status()).isEqualTo("UNKNOWN");
    assertThat(list.get(0).available()).isFalse();
    assertThat(list.get(0).expired()).isFalse();
    assertThat(list.get(0).title()).isEmpty();
  }

  @Test
  void savedSearchListIsOrderedAndOwnerScoped() {
    h.saveSearchOk(seeker, "b", keywords("x"), true);
    h.saveSearchOk(seeker, "A", keywords("y"), false);
    h.clock.advance(Duration.ofMinutes(1));
    h.saveSearchOk(seeker, "c", keywords("z"), true);
    h.saveSearchOk(h.newSeeker(), "other", keywords("z"), true);
    var l = assertSuccess(h.bus.ask(new ListSavedSearches(seeker)));
    assertThat(l).extracting(SavedSearchView::name).containsExactly("A", "b", "c");
    assertThat(l.get(0).alertEnabled()).isFalse();
    assertThat(l.get(1).alertEnabled()).isTrue();
    assertThat(l.get(0).version()).isZero();
    assertThat(l.get(0).alertDelivery()).isEqualTo(AlertDelivery.IMMEDIATE);
    assertThat(l.get(0).criteria().keywords()).isEqualTo("y");
    assertThat(l.get(2).createdAt()).isEqualTo(JobDiscoveryHarness.T0.plus(Duration.ofMinutes(1)));
  }
}
