package org.jobsite.matching.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.matching.acceptance.support.ResultAssertions.assertSuccess;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.acceptance.support.Fixtures;
import org.jobsite.matching.acceptance.support.MatchingHarness;
import org.jobsite.matching.application.command.DismissRecommendation;
import org.jobsite.matching.application.command.MarkRecommendationViewed;
import org.jobsite.matching.contracts.events.WeeklyRecommendationsIssued;
import org.jobsite.matching.domain.model.Recommendation;
import org.jobsite.matching.domain.model.RecommendationChannel;
import org.jobsite.matching.domain.model.RecommendationState;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S5: the weekly recommendation batch (#16; AC-BC11-10, 11; T-BC11-A31, A32). */
@Tag("BC-11")
class WeeklyRecommendationsAcceptanceTest {

  private final MatchingHarness h = new MatchingHarness();
  private final EmployerId employer = h.newEmployer();

  private List<Recommendation> digest(JobSeekerId s) {
    return h.recommendations.of(s, RecommendationChannel.WEEKLY_DIGEST);
  }

  @Test
  @DisplayName(
      "T-BC11-A31 AC-BC11-10 week W: 12 ABOVE jobs, 2 of them recommended in W-1 and 1 dismissed leave 9 WEEKLY_DIGEST recommendations (top 10 limited to the 9 available), #16 lists exactly them; running W again adds nothing")
  void weeklyBatchSkipsRecentAndDismissed() {
    JobSeekerId s = h.newSeeker();
    h.seeker(s, Fixtures.centurion());
    List<JobPostingId> jobs = new ArrayList<>();
    for (int i = 0; i < 2; i++) {
      JobPostingId j = h.newJob();
      jobs.add(j);
      h.job(j, employer, Fixtures.job().scoring(80).build());
    }
    h.settle();
    h.weekly.run(MatchingHarness.WEEK.minusWeeks(1));
    assertThat(digest(s)).hasSize(2);
    for (int i = 0; i < 10; i++) {
      JobPostingId j = h.newJob();
      jobs.add(j);
      h.job(j, employer, Fixtures.job().scoring(80).build());
    }
    h.settle();
    JobPostingId dismissed = jobs.get(2);
    assertSuccess(h.bus.send(new MarkRecommendationViewed(h.seekerActor(s), dismissed)));
    assertSuccess(h.bus.send(new DismissRecommendation(h.seekerActor(s), dismissed)));
    int issuedBefore = h.published(WeeklyRecommendationsIssued.class).size();

    h.weekly.run(MatchingHarness.WEEK);

    List<Recommendation> thisWeek =
        digest(s).stream().filter(r -> MatchingHarness.WEEK.equals(r.batchWeek())).toList();
    assertThat(thisWeek).hasSize(9);
    assertThat(thisWeek)
        .extracting(Recommendation::jobPostingId)
        .doesNotContain(jobs.get(0), jobs.get(1), dismissed)
        .containsExactlyInAnyOrderElementsOf(jobs.subList(3, 12));
    assertThat(thisWeek).extracting(Recommendation::state).containsOnly(RecommendationState.ISSUED);
    assertThat(thisWeek).extracting(Recommendation::matchScoreAtIssue).containsOnly(80);
    List<WeeklyRecommendationsIssued> issued = h.published(WeeklyRecommendationsIssued.class);
    assertThat(issued).hasSize(issuedBefore + 1);
    WeeklyRecommendationsIssued last = issued.get(issued.size() - 1);
    assertThat(last.jobSeekerId()).isEqualTo(s);
    List<UUID> expectedIds = thisWeek.stream().map(r -> r.id().value()).toList();
    assertThat(last.recommendationIds()).containsExactlyInAnyOrderElementsOf(expectedIds);
    assertThat(h.weeklyRuns.find(MatchingHarness.WEEK).orElseThrow().completedAt()).isNotNull();

    h.weekly.run(MatchingHarness.WEEK);

    assertThat(digest(s).stream().filter(r -> MatchingHarness.WEEK.equals(r.batchWeek())))
        .hasSize(9);
    assertThat(h.published(WeeklyRecommendationsIssued.class)).hasSize(issuedBefore + 1);
  }

  @Test
  @DisplayName(
      "T-BC11-A31 AC-BC11-10 at most 10 recommendations per seeker and week, best match first: 15 jobs with scores 61..75 give the jobs scoring 66..75")
  void weeklyBatchIsLimitedToTen() {
    JobSeekerId s = h.newSeeker();
    h.seeker(s, Fixtures.centurion());
    List<JobPostingId> jobs = new ArrayList<>();
    for (int score = 61; score <= 75; score++) {
      JobPostingId j = h.newJob();
      jobs.add(j);
      h.job(j, employer, Fixtures.job().scoring(score).build());
    }
    h.settle();

    h.weekly.run(MatchingHarness.WEEK);

    assertThat(digest(s))
        .extracting(Recommendation::jobPostingId)
        .containsExactlyInAnyOrderElementsOf(jobs.subList(5, 15));
    assertThat(digest(s))
        .extracting(Recommendation::channel)
        .containsOnly(RecommendationChannel.WEEKLY_DIGEST);
  }

  @Test
  @DisplayName(
      "T-BC11-A32 AC-BC11-11 a deactivated seeker and a seeker without any ABOVE job get no recommendation and no #16; a private seeker does")
  void weeklyBatchSkipsSeekersWithNothingToRecommend() {
    JobSeekerId deactivated = h.newSeeker();
    JobSeekerId nothing = h.newSeeker();
    JobSeekerId hidden = h.newSeeker();
    JobPostingId job = h.newJob();
    h.job(job, employer, Fixtures.job().scoring(80).build());
    h.seeker(deactivated, Fixtures.centurion());
    h.seeker(hidden, Fixtures.centurion());
    h.seeker(nothing, Fixtures.seeker().years(1).build());
    h.deactivate(deactivated);
    h.visibility(hidden, "PRIVATE");
    h.settle();

    h.weekly.run(MatchingHarness.WEEK);

    assertThat(digest(deactivated)).isEmpty();
    assertThat(digest(nothing)).isEmpty();
    assertThat(digest(hidden)).hasSize(1);
    assertThat(h.published(WeeklyRecommendationsIssued.class))
        .extracting(WeeklyRecommendationsIssued::jobSeekerId)
        .containsExactly(hidden);
  }
}
