package org.jobsite.jobdiscovery.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.none;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.posting;
import static org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness.guest;
import static org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness.idOf;
import static org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness.ids;
import static org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness.seekerViewer;
import static org.jobsite.jobdiscovery.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness;
import org.jobsite.jobdiscovery.domain.model.JobListingCard;
import org.jobsite.jobdiscovery.domain.model.JobSearchResult;
import org.jobsite.jobdiscovery.domain.model.OtherUserViewer;
import org.jobsite.jobdiscovery.domain.model.PageRequest;
import org.jobsite.jobdiscovery.domain.model.RecommendedJob;
import org.jobsite.jobdiscovery.domain.model.SortOrder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-12")
@DisplayName("BC-12 match percentage, Recommended for you and ranking (slice S4)")
class MatchingRankingAcceptanceTest {

  private JobDiscoveryHarness h;
  private JobSeekerId seeker;
  private List<JobPostingId> jobs;

  @BeforeEach
  void setUp() {
    h = new JobDiscoveryHarness();
    seeker = h.newSeeker();
    jobs = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      jobs.add(
          h.publish(
              posting(h.newJob())
                  .title("Job " + i)
                  .publishedAt(JobDiscoveryHarness.T0.minus(Duration.ofDays(i)))));
    }
  }

  private static JobListingCard card(Result<JobSearchResult> r, JobPostingId job) {
    return r.value().items().stream().filter(c -> idOf(c).equals(job)).findFirst().orElseThrow();
  }

  @Test
  @DisplayName(
      "T-BC12-A02 / AC-BC12-21 / INV-BC12-09: a seeker's results carry the match percentage and"
          + " Recommended for you from BC-11 (limit 5)")
  void percentagesAndRecommendations() {
    h.matching
        .score(jobs.get(0), 82)
        .score(jobs.get(1), 64)
        .recommended(new RecommendedJob(jobs.get(2), 90));

    Result<JobSearchResult> r = h.search(seekerViewer(seeker), none());

    assertThat(card(r, jobs.get(0)).matchPercentage()).isEqualTo(82);
    assertThat(card(r, jobs.get(1)).matchPercentage()).isEqualTo(64);
    assertThat(card(r, jobs.get(3)).matchPercentage()).isNull();
    assertThat(r.value().recommendedForYou())
        .extracting(JobDiscoveryHarness::idOf)
        .containsExactly(jobs.get(2));
    assertThat(r.value().matchDegraded()).isFalse();
    assertThat(h.matching.recommendedLimits()).containsExactly(5);
    assertThat(h.matching.percentageCalls()).hasSize(1);
    assertThat(h.matching.percentageCalls().get(0).seeker()).isEqualTo(seeker);
  }

  @Test
  @DisplayName(
      "T-BC12-U17 level A / AC-BC12-20: RELEVANCE_OR_MATCH re-orders the top 200 relevance hits by"
          + " match percentage, hits without one follow in relevance order, then the page is cut")
  void matchRankingOfTheTopHits() {
    h.matching.score(jobs.get(2), 90).score(jobs.get(0), 45).score(jobs.get(4), 70);

    assertThat(
            ids(
                h.search(
                    seekerViewer(seeker),
                    none(),
                    SortOrder.RELEVANCE_OR_MATCH,
                    new PageRequest(0, 5))))
        .containsExactly(jobs.get(2), jobs.get(4), jobs.get(0), jobs.get(1), jobs.get(3));
    assertThat(h.index.lastSpec().from()).isZero();
    assertThat(h.index.lastSpec().size()).isEqualTo(200);
    assertThat(h.matching.percentageCalls().get(0).jobs())
        .containsExactlyInAnyOrderElementsOf(jobs);

    assertThat(
            ids(
                h.search(
                    seekerViewer(seeker),
                    none(),
                    SortOrder.RELEVANCE_OR_MATCH,
                    new PageRequest(0, 2))))
        .containsExactly(jobs.get(2), jobs.get(4));
    assertThat(
            ids(
                h.search(
                    seekerViewer(seeker),
                    none(),
                    SortOrder.RELEVANCE_OR_MATCH,
                    new PageRequest(1, 2))))
        .containsExactly(jobs.get(0), jobs.get(1));
  }

  @Test
  @DisplayName(
      "AC-BC12-20: only the top 200 hits are ranked and sent to BC-11 (201 hits: 200 ids), the total"
          + " still counts every hit")
  void topTwoHundredBoundary() {
    for (int i = 0; i < 196; i++) {
      h.publish(posting(h.newJob()));
    }

    Result<JobSearchResult> r =
        h.search(
            seekerViewer(seeker), none(), SortOrder.RELEVANCE_OR_MATCH, new PageRequest(0, 20));

    assertThat(r.value().total()).isEqualTo(201);
    assertThat(r.value().items()).hasSize(20);
    assertThat(h.matching.percentageCalls().get(0).jobs()).hasSize(200);
    assertThat(h.index.lastSpec().size()).isEqualTo(200);
  }

  @Test
  @DisplayName(
      "AC-BC12-20: for DATE_POSTED and DEADLINE BC-11 is asked only for the ids of the page, which keep"
          + " the requested order and carry their percentage")
  void otherSortsAskForThePageOnly() {
    h.matching.score(jobs.get(1), 55).score(jobs.get(4), 99);

    Result<JobSearchResult> r =
        h.search(seekerViewer(seeker), none(), SortOrder.DATE_POSTED, new PageRequest(0, 2));

    assertThat(ids(r)).containsExactly(jobs.get(0), jobs.get(1));
    assertThat(card(r, jobs.get(1)).matchPercentage()).isEqualTo(55);
    assertThat(card(r, jobs.get(0)).matchPercentage()).isNull();
    assertThat(h.matching.percentageCalls()).hasSize(1);
    assertThat(h.matching.percentageCalls().get(0).jobs())
        .containsExactlyInAnyOrder(jobs.get(0), jobs.get(1));
    assertThat(h.index.lastSpec().size()).isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC12-A25 / AC-BC12-36: a score below the recommendation threshold is displayed on the card;"
          + " Recommended for you stays empty")
  void belowThresholdScoreIsDisplayedOnly() {
    h.matching.score(jobs.get(1), 45);

    Result<JobSearchResult> r = h.search(seekerViewer(seeker), none());

    assertThat(card(r, jobs.get(1)).matchPercentage()).isEqualTo(45);
    assertThat(r.value().recommendedForYou()).isEmpty();
  }

  @Test
  @DisplayName("T-BC12-A02: recommended jobs that are no longer searchable are dropped")
  void nonSearchableRecommendationsAreDropped() {
    h.paused(jobs.get(2));
    h.matching.recommended(
        new RecommendedJob(jobs.get(2), 90), new RecommendedJob(jobs.get(3), 80));

    Result<JobSearchResult> r = h.search(seekerViewer(seeker), none());

    assertThat(r.value().recommendedForYou())
        .extracting(JobDiscoveryHarness::idOf)
        .containsExactly(jobs.get(3));
  }

  @Test
  @DisplayName(
      "T-BC12-A03 / AC-BC12-37 / INV-BC12-11: when BC-11 cannot answer the search succeeds in relevance"
          + " order without percentages, with an empty Recommended list and matchDegraded=true")
  void matchingOutageDegrades() {
    h.matching.score(jobs.get(4), 99).recommended(new RecommendedJob(jobs.get(2), 90));
    h.matching.failWithUnavailable();

    Result<JobSearchResult> r = h.search(seekerViewer(seeker), none());

    assertThat(ids(r)).containsExactlyElementsOf(jobs);
    assertThat(r.value().items()).allMatch(c -> c.matchPercentage() == null);
    assertThat(r.value().recommendedForYou()).isEmpty();
    assertThat(r.value().matchDegraded()).isTrue();
    assertThat(r.value().total()).isEqualTo(5);
  }

  @Test
  @DisplayName(
      "T-BC12-A30 / AC-BC12-22 / INV-BC12-09: guests and logged-in non-seekers get relevance only;"
          + " BC-11 is not called")
  void onlySeekersGetMatches() {
    h.matching.score(jobs.get(4), 99).recommended(new RecommendedJob(jobs.get(2), 90));

    Result<JobSearchResult> employer = h.search(new OtherUserViewer(h.newUser()), none());
    Result<JobSearchResult> guest = h.search(guest(), none());

    for (Result<JobSearchResult> r : List.of(employer, guest)) {
      assertThat(ids(r)).containsExactlyElementsOf(jobs);
      assertThat(r.value().items()).allMatch(c -> c.matchPercentage() == null);
      assertThat(r.value().recommendedForYou()).isEmpty();
      assertThat(r.value().matchDegraded()).isFalse();
    }
    assertThat(h.matching.calls()).isZero();
    assertSuccess(employer);
  }
}
