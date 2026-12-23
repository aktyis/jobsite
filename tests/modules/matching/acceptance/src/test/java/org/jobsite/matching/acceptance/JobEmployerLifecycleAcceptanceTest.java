package org.jobsite.matching.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.function.BiConsumer;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.acceptance.support.Fixtures;
import org.jobsite.matching.acceptance.support.MatchingHarness;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.MatchState;
import org.jobsite.matching.domain.model.TaskType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S4: job and employer lifecycle events (JobPublished #22, JobPaused #25, JobExpired #26,
 * JobArchived #27, JobSuspended #28, EmployerDeactivated #21d, EmployerReactivated #51; AC-BC11-41,
 * 43; T-BC11-A06, A07, A39, A40).
 */
@Tag("BC-11")
class JobEmployerLifecycleAcceptanceTest {

  private final MatchingHarness h = new MatchingHarness();
  private final EmployerId employer = h.newEmployer();

  private List<JobSeekerId> threeSeekersAboveThreshold(JobPostingId job) {
    h.job(job, employer, Fixtures.job().scoring(80).build());
    JobSeekerId a = h.newSeeker();
    JobSeekerId b = h.newSeeker();
    JobSeekerId c = h.newSeeker();
    for (JobSeekerId s : List.of(a, b, c)) {
      h.seeker(s, Fixtures.centurion());
    }
    h.settle();
    for (JobSeekerId s : List.of(a, b, c)) {
      assertThat(h.match(s, job).state()).isEqualTo(MatchState.ABOVE_THRESHOLD);
    }
    return List.of(a, b, c);
  }

  private void assertWithdrawnEverywhere(JobPostingId job, List<JobSeekerId> seekers) {
    for (JobSeekerId s : seekers) {
      assertThat(h.match(s, job).state()).isEqualTo(MatchState.WITHDRAWN);
      assertThat(h.recommendedIds(s)).doesNotContain(job);
      assertThat(h.percentages(s, job)).doesNotContainKey(job);
    }
  }

  @Test
  @DisplayName(
      "T-BC11-A06 AC-BC11-41 JobPaused (#25) withdraws all 3 matches: no recommendation, no matchPercentages entry; the job view is no longer recommendable")
  void pausedWithdrawsMatches() {
    JobPostingId job = h.newJob();
    List<JobSeekerId> seekers = threeSeekersAboveThreshold(job);

    assertThat(h.paused(job).isSuccess()).isTrue();
    h.settle();

    assertWithdrawnEverywhere(job, seekers);
    JobMatchingView view = h.jobViews.findById(job).orElseThrow();
    assertThat(view.statusRecommendable()).isFalse();
    assertThat(view.recommendable()).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC11-A06 AC-BC11-41 expired (#26), archived (#27) and suspended (#28) each withdraw the matches the same way")
  void otherEndingsWithdrawMatches() {
    for (BiConsumer<MatchingHarness, JobPostingId> ending :
        List.<BiConsumer<MatchingHarness, JobPostingId>>of(
            (x, j) -> x.expired(j), (x, j) -> x.archived(j), (x, j) -> x.suspended(j))) {
      MatchingHarness local = new MatchingHarness();
      EmployerId e = local.newEmployer();
      JobPostingId job = local.newJob();
      JobSeekerId s = local.newSeeker();
      local.job(job, e, Fixtures.job().scoring(80).build());
      local.seeker(s, Fixtures.centurion());
      local.settle();
      assertThat(local.recommendedIds(s)).containsExactly(job);

      ending.accept(local, job);
      local.settle();

      assertThat(local.match(s, job).state()).isEqualTo(MatchState.WITHDRAWN);
      assertThat(local.recommendedIds(s)).isEmpty();
      assertThat(local.percentages(s, job)).isEmpty();
    }
  }

  @Test
  @DisplayName(
      "T-BC11-A07 #22 after a pause makes the job recommendable again: the recalculation restores ABOVE_THRESHOLD and #14 is published again for each restored match")
  void republishRestoresMatches() {
    JobPostingId job = h.newJob();
    List<JobSeekerId> seekers = threeSeekersAboveThreshold(job);
    h.paused(job);
    h.settle();
    assertWithdrawnEverywhere(job, seekers);
    int crossingsBefore = h.published(MatchGenerated.class).size();

    assertThat(h.republished(job, employer).isSuccess()).isTrue();
    h.settle();

    assertThat(h.jobViews.findById(job).orElseThrow().recommendable()).isTrue();
    for (JobSeekerId s : seekers) {
      assertThat(h.match(s, job).state()).isEqualTo(MatchState.ABOVE_THRESHOLD);
      assertThat(h.recommendedIds(s)).containsExactly(job);
    }
    assertThat(h.published(MatchGenerated.class)).hasSize(crossingsBefore + 3);
  }

  @Test
  @DisplayName(
      "T-BC11-A39 AC-BC11-42 a #48 for an unknown seeker or for an already active one is a Success no-op: nothing changes and no task is enqueued")
  void reactivationNoOps() {
    JobSeekerId unknown = h.newSeeker();
    JobSeekerId active = h.newSeeker();
    h.seeker(active, Fixtures.centurion());
    h.settle();
    int tasksBefore = h.tasks.all().size();

    assertThat(h.reactivate(unknown).isSuccess()).isTrue();
    assertThat(h.reactivate(active).isSuccess()).isTrue();

    assertThat(h.seekerViews.has(unknown)).isFalse();
    assertThat(h.seekerViews.findById(active).orElseThrow().active()).isTrue();
    assertThat(h.tasks.all()).hasSize(tasksBefore);
    assertThat(h.tasks.pending(TaskType.SEEKER)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC11-A40 AC-BC11-43 employer deactivated withdraws the matches of both its jobs; reactivated, the still-recommendable job J1 gets a JOB task and is recommendable again, the paused J2 has employerActive=true but stays unrecommendable")
  void employerDeactivationRoundTrip() {
    JobPostingId j1 = h.newJob();
    JobPostingId j2 = h.newJob();
    JobSeekerId s = h.newSeeker();
    h.job(j1, employer, Fixtures.job().scoring(80).build());
    h.job(j2, employer, Fixtures.job().scoring(70).build());
    h.seeker(s, Fixtures.centurion());
    h.settle();
    assertThat(h.recommendedIds(s)).containsExactly(j1, j2);

    assertThat(h.employerDeactivated(employer).isSuccess()).isTrue();
    h.settle();

    assertThat(h.jobViews.findById(j1).orElseThrow().employerActive()).isFalse();
    assertThat(h.jobViews.findById(j2).orElseThrow().employerActive()).isFalse();
    assertThat(h.match(s, j1).state()).isEqualTo(MatchState.WITHDRAWN);
    assertThat(h.match(s, j2).state()).isEqualTo(MatchState.WITHDRAWN);
    assertThat(h.recommendedIds(s)).isEmpty();
    assertThat(h.candidateIds(h.recruiter(employer), j1)).isEmpty();

    h.paused(j2);
    h.settle();
    assertThat(h.employerReactivated(employer).isSuccess()).isTrue();
    assertThat(h.tasks.pendingFor(TaskType.JOB, j1.value())).hasSize(1);
    h.settle();

    assertThat(h.jobViews.findById(j1).orElseThrow().employerActive()).isTrue();
    assertThat(h.jobViews.findById(j2).orElseThrow().employerActive()).isTrue();
    assertThat(h.jobViews.findById(j1).orElseThrow().recommendable()).isTrue();
    assertThat(h.jobViews.findById(j2).orElseThrow().recommendable()).isFalse();
    assertThat(h.match(s, j1).state()).isEqualTo(MatchState.ABOVE_THRESHOLD);
    assertThat(h.match(s, j2).state()).isEqualTo(MatchState.WITHDRAWN);
    assertThat(h.recommendedIds(s)).containsExactly(j1);

    h.republished(j2, employer);
    h.settle();
    assertThat(h.recommendedIds(s)).containsExactly(j1, j2);
  }
}
