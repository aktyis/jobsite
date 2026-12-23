package org.jobsite.matching.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.matching.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.matching.acceptance.support.ResultAssertions.assertSuccess;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.contracts.events.PreferencesPayload;
import org.jobsite.matching.acceptance.support.Fixtures;
import org.jobsite.matching.acceptance.support.MatchingHarness;
import org.jobsite.matching.application.command.AdjustMatchingPolicy;
import org.jobsite.matching.application.command.DismissRecommendation;
import org.jobsite.matching.application.command.MarkRecommendationViewed;
import org.jobsite.matching.application.query.GetJobRecommendations;
import org.jobsite.matching.application.query.GetRecommendedJobs;
import org.jobsite.matching.application.query.RecommendedJobItem;
import org.jobsite.matching.contracts.events.MatchingWeightsChanged;
import org.jobsite.matching.domain.model.InsightItem;
import org.jobsite.matching.domain.model.MatchState;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.OverallFit;
import org.jobsite.matching.domain.model.ReasonType;
import org.jobsite.matching.domain.model.Recommendation;
import org.jobsite.matching.domain.model.RecommendationChannel;
import org.jobsite.matching.domain.model.RecommendationState;
import org.jobsite.matching.domain.model.RecommendedJob;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S3: ranked recommendations of a seeker, behavior consent and signals, outcome feedback
 * (AC-BC11-01 ... 08, 14; T-BC11-A13 ... A16, A19, A33 ... A36, A43). Percentages come from {@link
 * Fixtures#centurion()} against {@code job().scoring(s)}.
 */
@Tag("BC-11")
class SeekerRecommendationsAcceptanceTest {

  private final MatchingHarness h = new MatchingHarness();
  private final EmployerId employer = h.newEmployer();
  private final JobSeekerId seeker = h.newSeeker();

  private JobPostingId jobScoring(int score) {
    JobPostingId j = h.newJob();
    h.job(j, employer, Fixtures.job().scoring(score).build());
    return j;
  }

  private void centurionSeeker(JobSeekerId s) {
    h.seeker(s, Fixtures.centurion());
  }

  private Instant at(int minutes) {
    return MatchingHarness.T0.plus(Duration.ofMinutes(minutes));
  }

  @Test
  @DisplayName(
      "T-BC11-A19 AC-BC11-06 only jobs at or above the threshold are recommended: 59 is excluded, 60 and 61 are included; below-threshold scores stay visible as display percentages")
  void thresholdBoundary() {
    JobPostingId j59 = jobScoring(59);
    JobPostingId j60 = jobScoring(60);
    JobPostingId j61 = jobScoring(61);
    centurionSeeker(seeker);
    h.settle();

    assertThat(h.recommendedIds(seeker)).containsExactlyInAnyOrder(j60, j61);
    assertThat(h.percentages(seeker, j59, j60, j61))
        .containsEntry(j59, 59)
        .containsEntry(j60, 60)
        .containsEntry(j61, 61);
    assertThat(h.match(seeker, j59).state()).isEqualTo(MatchState.BELOW_THRESHOLD);
    assertThat(h.match(seeker, j60).state()).isEqualTo(MatchState.ABOVE_THRESHOLD);
  }

  @Test
  @DisplayName(
      "T-BC11-A16 AC-BC11-05 recommended jobs are ordered by match descending, ties by job id ascending; each item carries the percentage and the fit band (STRONG from 80, GOOD otherwise at threshold 60)")
  void orderingAndFit() {
    JobPostingId a70 = jobScoring(70);
    JobPostingId b80 = jobScoring(80);
    JobPostingId c70 = jobScoring(70);
    JobPostingId d61 = jobScoring(61);
    centurionSeeker(seeker);
    h.settle();

    List<RecommendedJobItem> items = h.recommended(seeker);

    assertThat(items).extracting(RecommendedJobItem::id).containsExactly(b80, a70, c70, d61);
    assertThat(items)
        .extracting(RecommendedJobItem::matchPercentage)
        .containsExactly(80, 70, 70, 61);
    assertThat(items)
        .extracting(RecommendedJobItem::fit)
        .containsExactly(OverallFit.STRONG, OverallFit.GOOD, OverallFit.GOOD, OverallFit.GOOD);
    assertThat(items)
        .allSatisfy(i -> assertThat(i.reason().type()).isEqualTo(ReasonType.CONTENT_BASED));
  }

  @Test
  @DisplayName(
      "T-BC11-A16 the page is bounded by size: 3 recommendations, size 2 gives 2 items then 1, total 3")
  void paging() {
    jobScoring(90);
    jobScoring(80);
    jobScoring(70);
    centurionSeeker(seeker);
    h.settle();

    Page<RecommendedJobItem> first =
        assertSuccess(h.bus.ask(new GetJobRecommendations(h.seekerActor(seeker), 0, 2)));
    Page<RecommendedJobItem> second =
        assertSuccess(h.bus.ask(new GetJobRecommendations(h.seekerActor(seeker), 1, 2)));

    assertThat(first.items()).hasSize(2);
    assertThat(first.totalItems()).isEqualTo(3);
    assertThat(second.items()).hasSize(1);
    assertThat(second.totalItems()).isEqualTo(3);
    assertThat(second.items().get(0).matchPercentage()).isEqualTo(70);
  }

  @Test
  @DisplayName(
      "T-BC11-A16 AC-BC11-01 education is a criterion, not a filter: a job requiring a Master's degree is recommended to a Bachelor when skills carry the score over the threshold, with education listed as a gap")
  void educationIsNotAFilter() {
    JobPostingId job = h.newJob();
    h.job(job, employer, Fixtures.job().required("S1", "S2").education(Fixtures.MASTER).build());
    h.seeker(seeker, Fixtures.seeker().skills("S1", "S2").education(Fixtures.BACHELOR).build());
    h.settle();

    List<RecommendedJobItem> items = h.recommended(seeker);

    assertThat(items).hasSize(1);
    RecommendedJobItem item = items.get(0);
    assertThat(item.id()).isEqualTo(job);
    assertThat(item.matchPercentage()).isEqualTo(86);
    assertThat(item.gaps())
        .containsExactly(new InsightItem(MatchingCriterion.EDUCATION, null, null));
    assertThat(item.strengths())
        .contains(
            new InsightItem(MatchingCriterion.SKILLS, Fixtures.skill("S1"), null),
            new InsightItem(MatchingCriterion.SKILLS, Fixtures.skill("S2"), null));
  }

  @Test
  @DisplayName(
      "T-BC11-A16 AC-BC11-07 a seeker without any preference (no #6, or a #6 with every part empty) still gets recommendations, in the same order")
  void emptyPreferencesNeverBlock() {
    JobPostingId a = jobScoring(80);
    JobPostingId b = jobScoring(70);
    centurionSeeker(seeker);
    h.settle();
    List<JobPostingId> withoutPreference = h.recommendedIds(seeker);
    assertThat(withoutPreference).containsExactly(a, b);

    h.clock.advance(Duration.ofMinutes(1));
    h.preferences(seeker, new PreferencesPayload(List.of(), List.of(), List.of(), null, List.of()));
    h.settle();

    assertThat(h.recommendedIds(seeker)).containsExactly(a, b);
  }

  @Test
  @DisplayName(
      "T-BC11-A15 AC-BC11-07 a #6 with a preferred location boosts the ranking key at once (+5) without changing any percentage; after the SEEKER task the overlay raises the scored LOCATION of that job")
  void preferenceBoostReRanksButNeverChangesThePercentage() {
    JobPostingId j1 = h.newJob();
    JobPostingId j2 = h.newJob();
    h.job(j1, employer, Fixtures.job().location(Fixtures.RAMALLAH).scoring(43).build());
    h.job(j2, employer, Fixtures.job().location(Fixtures.NABLUS).scoring(90).build());
    h.seeker(seeker, Fixtures.seeker().years(100).locations(Fixtures.RAMALLAH).build());
    h.settle();
    assertThat(h.recommended(seeker)).extracting(RecommendedJobItem::id).containsExactly(j1, j2);
    assertThat(h.recommended(seeker))
        .extracting(RecommendedJobItem::matchPercentage)
        .containsExactly(62, 60);

    h.clock.advance(Duration.ofMinutes(1));
    h.preferences(seeker, MatchingHarness.preferredLocations("NABLUS"));

    List<RecommendedJobItem> boosted = h.recommended(seeker);
    assertThat(boosted)
        .extracting(RecommendedJobItem::id)
        .as("ranking key 65 vs 62")
        .containsExactly(j2, j1);
    assertThat(boosted)
        .extracting(RecommendedJobItem::matchPercentage)
        .as("the boost never changes the percentage")
        .containsExactly(60, 62);

    h.settle();

    List<RecommendedJobItem> overlaid = h.recommended(seeker);
    assertThat(overlaid).extracting(RecommendedJobItem::id).containsExactly(j2, j1);
    assertThat(overlaid).extracting(RecommendedJobItem::matchPercentage).containsExactly(93, 62);
  }

  @Test
  @DisplayName(
      "T-BC11-A13 AC-BC11-14 without consent (the default) a #37 is accepted and ignored: nothing is stored")
  void signalsAreIgnoredWithoutConsent() {
    JobPostingId job = jobScoring(80);
    centurionSeeker(seeker);

    assertThat(h.signal(seeker, job, "saved", 3.0).isSuccess()).isTrue();

    assertThat(h.behavior.has(seeker)).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC11-A43 XR-40 with consent a #37 is stored with total weight at scale 3 and a count, additively; a missing job id is ignored; NaN, infinite and negative weights are MATCHING_INVALID_SIGNAL (validation)")
  void signalsAreStoredWithConsent() {
    JobPostingId job = jobScoring(80);
    centurionSeeker(seeker);
    h.consent(seeker, true);

    assertThat(h.signal(seeker, job, "saved", 2.5).isSuccess()).isTrue();
    h.clock.advance(Duration.ofMinutes(5));
    assertThat(h.signal(seeker, job, "viewed", 1.0).isSuccess()).isTrue();

    var weight = h.behavior.findBySeeker(seeker).orElseThrow().signals().get(job);
    assertThat(weight.totalWeight()).isEqualByComparingTo("3.500");
    assertThat(weight.totalWeight().scale()).isEqualTo(3);
    assertThat(weight.count()).isEqualTo(2);
    assertThat(weight.lastSignalAt()).isEqualTo(h.clock.instant());

    assertFailure(
        h.signal(seeker, job, "saved", Double.NaN),
        "MATCHING_INVALID_SIGNAL",
        ErrorKind.VALIDATION);
    assertFailure(
        h.signal(seeker, job, "saved", Double.POSITIVE_INFINITY),
        "MATCHING_INVALID_SIGNAL",
        ErrorKind.VALIDATION);
    assertFailure(
        h.signal(seeker, job, "saved", -1.0), "MATCHING_INVALID_SIGNAL", ErrorKind.VALIDATION);
    assertThat(h.signal(seeker, null, "saved", 2.0).isSuccess()).as("no job: ignored").isTrue();

    var after = h.behavior.findBySeeker(seeker).orElseThrow().signals();
    assertThat(after).containsOnlyKeys(job);
    assertThat(after.get(job).totalWeight()).isEqualByComparingTo("3.500");
  }

  @Test
  @DisplayName(
      "T-BC11-A14 AC-BC11-14 INV-BC11-27 withdrawing consent deletes the stored signals and the order is content-based again; a consent change older than the last one is ignored")
  void consentIsLastWriteWins() {
    JobPostingId job = jobScoring(80);
    centurionSeeker(seeker);
    h.consent(seeker, true, at(10));
    h.signal(seeker, job, "saved", 2.0);
    assertThat(h.behavior.has(seeker)).isTrue();

    h.consent(seeker, false, at(0));

    assertThat(h.seekerViews.findById(seeker).orElseThrow().behaviorConsent())
        .as("older change ignored")
        .isTrue();
    assertThat(h.behavior.has(seeker)).isTrue();

    h.consent(seeker, false, at(20));

    assertThat(h.seekerViews.findById(seeker).orElseThrow().behaviorConsent()).isFalse();
    assertThat(h.behavior.has(seeker)).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC11-A14 AC-BC11-08 with consent the order combines match (80%) and the collaborative score of similar seekers (20%): J2 (65, collab 100) = 72 comes first and is COLLABORATIVE; without consent the order is by match and every reason is CONTENT_BASED; percentages never change")
  void collaborativeScoreNeedsConsent() {
    JobSeekerId neighbour = h.newSeeker();
    JobPostingId j1 = jobScoring(61);
    JobPostingId j2 = jobScoring(65);
    JobPostingId j3 = jobScoring(70);
    centurionSeeker(seeker);
    centurionSeeker(neighbour);
    h.settle();
    h.consent(seeker, true, at(1));
    h.consent(neighbour, true, at(1));
    h.signal(seeker, j1, "saved", 1.0);
    h.signal(neighbour, j1, "saved", 1.0);
    h.signal(neighbour, j2, "saved", 3.0);

    List<RecommendedJobItem> withConsent = h.recommended(seeker);

    assertThat(withConsent).extracting(RecommendedJobItem::id).containsExactly(j2, j3, j1);
    assertThat(withConsent)
        .extracting(RecommendedJobItem::matchPercentage)
        .containsExactly(65, 70, 61);
    assertThat(withConsent)
        .extracting(i -> i.reason().type())
        .containsExactly(
            ReasonType.COLLABORATIVE, ReasonType.CONTENT_BASED, ReasonType.CONTENT_BASED);

    h.consent(seeker, false, at(30));

    List<RecommendedJobItem> without = h.recommended(seeker);
    assertThat(without).extracting(RecommendedJobItem::id).containsExactly(j3, j2, j1);
    assertThat(without).extracting(RecommendedJobItem::matchPercentage).containsExactly(70, 65, 61);
    assertThat(without)
        .allSatisfy(i -> assertThat(i.reason().type()).isEqualTo(ReasonType.CONTENT_BASED));
  }

  @Test
  @DisplayName(
      "T-BC11-A33 AC-BC11-02 viewing creates one IN_APP recommendation (ISSUED -> VIEWED); a #40 marks it APPLIED and stores MatchOutcome.appliedAt = the envelope time")
  void viewThenApply() {
    JobPostingId job = jobScoring(80);
    centurionSeeker(seeker);
    h.settle();
    Actor actor = h.seekerActor(seeker);

    assertSuccess(h.bus.send(new MarkRecommendationViewed(actor, job)));

    List<Recommendation> recs = h.recommendations.of(seeker);
    assertThat(recs).hasSize(1);
    assertThat(recs.get(0).channel()).isEqualTo(RecommendationChannel.IN_APP);
    assertThat(recs.get(0).state()).isEqualTo(RecommendationState.VIEWED);
    assertThat(recs.get(0).jobPostingId()).isEqualTo(job);
    assertThat(recs.get(0).matchScoreAtIssue()).isEqualTo(80);
    assertThat(recs.get(0).batchWeek()).isNull();

    Instant applied = at(120);
    h.clock.set(applied);
    assertThat(h.applied(seeker, job, employer).isSuccess()).isTrue();

    assertThat(h.recommendations.of(seeker)).hasSize(1);
    assertThat(h.recommendations.of(seeker).get(0).state()).isEqualTo(RecommendationState.APPLIED);
    assertThat(h.outcomes.find(seeker, job).orElseThrow().appliedAt()).isEqualTo(applied);
    assertThat(h.outcomes.find(seeker, job).orElseThrow().hiredAt()).isNull();
  }

  @Test
  @DisplayName("T-BC11-A33 viewing a job BC-11 does not know is MATCHING_JOB_NOT_FOUND (not found)")
  void viewingAnUnknownJob() {
    centurionSeeker(seeker);

    Result<Void> r = h.bus.send(new MarkRecommendationViewed(h.seekerActor(seeker), h.newJob()));

    assertFailure(r, "MATCHING_JOB_NOT_FOUND", ErrorKind.NOT_FOUND);
    assertThat(h.recommendations.of(seeker)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC11-A34 AC-BC11-02 a dismissed job is gone from the recommendations and from recommendedJobs, while its match percentage stays available for display")
  void dismissal() {
    JobPostingId dismissed = jobScoring(80);
    JobPostingId kept = jobScoring(70);
    centurionSeeker(seeker);
    h.settle();
    assertThat(h.recommendedIds(seeker)).containsExactly(dismissed, kept);

    assertSuccess(h.bus.send(new MarkRecommendationViewed(h.seekerActor(seeker), dismissed)));
    assertSuccess(h.bus.send(new DismissRecommendation(h.seekerActor(seeker), dismissed)));

    assertThat(h.recommendedIds(seeker)).containsExactly(kept);
    List<RecommendedJob> api = assertSuccess(h.bus.ask(new GetRecommendedJobs(seeker, 10)));
    assertThat(api).extracting(RecommendedJob::id).containsExactly(kept);
    assertThat(h.percentages(seeker, dismissed, kept))
        .containsEntry(dismissed, 80)
        .containsEntry(kept, 70);
    assertThat(h.recommendations.of(seeker)).hasSize(1);
    assertThat(h.recommendations.of(seeker).get(0).state())
        .isEqualTo(RecommendationState.DISMISSED);
  }

  @Test
  @DisplayName(
      "T-BC11-A35 AC-BC11-08 a #42 stores hiredAt, the score of the current match and the policy version it was computed with (77 under version 2); for a pair without a match both are null; an earlier #40 stays")
  void hireFeedback() {
    JobPostingId job = jobScoring(77);
    JobPostingId noMatch = h.newJob();
    centurionSeeker(seeker);
    h.settle();
    Map<MatchingCriterion, BigDecimal> same = new EnumMap<>(MatchingCriterion.class);
    same.put(MatchingCriterion.SKILLS, new BigDecimal("0.40"));
    same.put(MatchingCriterion.EDUCATION, new BigDecimal("0.15"));
    same.put(MatchingCriterion.TRAINING, new BigDecimal("0.05"));
    same.put(MatchingCriterion.LOCATION, new BigDecimal("0.10"));
    same.put(MatchingCriterion.EXPERIENCE, new BigDecimal("0.20"));
    same.put(MatchingCriterion.SALARY, new BigDecimal("0.10"));
    assertSuccess(h.bus.send(new AdjustMatchingPolicy(same, 65, "raise", MatchingHarness.ADMIN)));
    h.deliverOk(
        MatchingHarness.ON_WEIGHTS_CHANGED,
        h.envelopes.envelope(h.published(MatchingWeightsChanged.class).get(0)));
    h.settle();
    h.clock.set(at(60));
    h.applied(seeker, job, employer);
    h.clock.set(at(90));

    assertThat(h.hired(seeker, job).isSuccess()).isTrue();
    assertThat(h.hired(seeker, noMatch).isSuccess()).isTrue();

    var outcome = h.outcomes.find(seeker, job).orElseThrow();
    assertThat(outcome.hiredAt()).isEqualTo(at(90));
    assertThat(outcome.scoreAtHire()).isEqualTo(77);
    assertThat(outcome.policyVersionAtHire()).isEqualTo(2);
    assertThat(outcome.appliedAt()).isEqualTo(at(60));
    var none = h.outcomes.find(seeker, noMatch).orElseThrow();
    assertThat(none.scoreAtHire()).isNull();
    assertThat(none.policyVersionAtHire()).isNull();
    assertThat(none.hiredAt()).isEqualTo(at(90));
  }

  @Test
  @DisplayName(
      "T-BC11-A36 AC-BC11-02 AC-BC11-03 recommendedJobs (GetRecommendedJobs) returns only the 80% job, ranked, with its reason; matchPercentages (GetMatchPercentages) contains 80 and 55; the limit cuts the list")
  void rankedResultsReads() {
    JobPostingId high = jobScoring(80);
    JobPostingId low = jobScoring(55);
    JobPostingId mid = jobScoring(65);
    centurionSeeker(seeker);
    h.settle();

    List<RecommendedJob> all = assertSuccess(h.bus.ask(new GetRecommendedJobs(seeker, 10)));
    List<RecommendedJob> one = assertSuccess(h.bus.ask(new GetRecommendedJobs(seeker, 1)));

    assertThat(all).extracting(RecommendedJob::id).containsExactly(high, mid);
    assertThat(all).extracting(RecommendedJob::matchPercentage).containsExactly(80, 65);
    assertThat(all.get(0).reason().type()).isEqualTo(ReasonType.CONTENT_BASED);
    assertThat(all.get(0).reason().topCriteria()).first().isEqualTo(MatchingCriterion.EXPERIENCE);
    assertThat(all.get(0).reason().topCriteria().size()).isLessThanOrEqualTo(3);
    assertThat(one).extracting(RecommendedJob::id).containsExactly(high);
    assertThat(h.percentages(seeker, high, low, mid))
        .containsOnlyKeys(high, low, mid)
        .containsEntry(low, 55);
    assertThat(h.percentages(h.newSeeker(), high, low)).as("unknown seeker").isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC11-A19 AC-BC11-06 raising the threshold from 60 to 70 re-ranks in the background: the 65% match turns BELOW_THRESHOLD, leaves the recommendations, but its percentage stays for display")
  void thresholdRaiseDemotesMatches() {
    JobPostingId j65 = jobScoring(65);
    JobPostingId j80 = jobScoring(80);
    centurionSeeker(seeker);
    h.settle();
    assertThat(h.recommendedIds(seeker)).containsExactly(j80, j65);
    Map<MatchingCriterion, BigDecimal> weights = new EnumMap<>(MatchingCriterion.class);
    weights.put(MatchingCriterion.SKILLS, new BigDecimal("0.40"));
    weights.put(MatchingCriterion.EDUCATION, new BigDecimal("0.15"));
    weights.put(MatchingCriterion.TRAINING, new BigDecimal("0.05"));
    weights.put(MatchingCriterion.LOCATION, new BigDecimal("0.10"));
    weights.put(MatchingCriterion.EXPERIENCE, new BigDecimal("0.20"));
    weights.put(MatchingCriterion.SALARY, new BigDecimal("0.10"));

    assertSuccess(
        h.bus.send(new AdjustMatchingPolicy(weights, 70, "raise the bar", MatchingHarness.ADMIN)));
    h.deliverOk(
        MatchingHarness.ON_WEIGHTS_CHANGED,
        h.envelopes.envelope(h.published(MatchingWeightsChanged.class).get(0)));
    h.settle();

    assertThat(h.match(seeker, j65).state()).isEqualTo(MatchState.BELOW_THRESHOLD);
    assertThat(h.recommendedIds(seeker)).containsExactly(j80);
    assertThat(h.percentages(seeker, j65, j80)).containsEntry(j65, 65).containsEntry(j80, 80);
  }
}
