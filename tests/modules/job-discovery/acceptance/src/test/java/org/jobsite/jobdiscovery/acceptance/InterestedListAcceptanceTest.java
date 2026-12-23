package org.jobsite.jobdiscovery.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.posting;
import static org.jobsite.jobdiscovery.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobdiscovery.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness;
import org.jobsite.jobdiscovery.application.query.GetInterestedList;
import org.jobsite.jobdiscovery.contracts.events.JobSaved;
import org.jobsite.jobdiscovery.domain.model.InterestedJobView;
import org.jobsite.jobdiscovery.domain.model.ToggleResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-12")
@DisplayName("BC-12 Interested List (slice S1)")
class InterestedListAcceptanceTest {

  private JobDiscoveryHarness h;
  private JobSeekerId seeker;

  @BeforeEach
  void setUp() {
    h = new JobDiscoveryHarness();
    seeker = h.newSeeker();
  }

  private List<InterestedJobView> list(JobSeekerId s) {
    Result<List<InterestedJobView>> r = h.bus.ask(new GetInterestedList(s));
    return assertSuccess(r);
  }

  @Test
  @DisplayName(
      "T-BC12-A11 / AC-BC12-23 / AC-BC12-25 / AC-BC12-07: toggling adds then removes; JobSaved only"
          + " on ADD; a third toggle ends saved with one entry")
  void toggleAddsAndRemoves() {
    JobPostingId job = h.publish(posting(h.newJob()).title("Accountant"));

    assertThat(assertSuccess(h.toggle(seeker, job))).isEqualTo(ToggleResult.ADDED);
    assertThat(list(seeker))
        .extracting(InterestedJobView::jobPostingId)
        .containsExactly(job.value());
    assertThat(h.published(JobSaved.class)).containsExactly(new JobSaved(seeker, job));

    assertThat(assertSuccess(h.toggle(seeker, job))).isEqualTo(ToggleResult.REMOVED);
    assertThat(list(seeker)).isEmpty();
    assertThat(h.published(JobSaved.class)).hasSize(1);

    assertThat(assertSuccess(h.toggle(seeker, job))).isEqualTo(ToggleResult.ADDED);
    assertThat(list(seeker)).hasSize(1);
    assertThat(h.published(JobSaved.class)).hasSize(2);
    assertThat(h.published(JobSaved.class).get(1).aggregateId()).isEqualTo(seeker.toString());
  }

  @Test
  @DisplayName(
      "T-BC12-A11 / INV-BC12-04: a non-searchable or unknown job cannot be added: JOB_NOT_AVAILABLE,"
          + " nothing stored, no event")
  void nonSearchableJobCannotBeAdded() {
    JobPostingId paused = h.publish(posting(h.newJob()));
    h.paused(paused);
    JobPostingId priv = h.publish(posting(h.newJob()).visibility("PRIVATE"));
    JobPostingId unknown = h.newJob();

    for (JobPostingId job : List.of(paused, priv, unknown)) {
      Result<ToggleResult> r = h.toggle(seeker, job);
      assertFailure(r, "JOB_DISCOVERY_JOB_NOT_AVAILABLE", ErrorKind.CONFLICT);
    }
    assertThat(list(seeker)).isEmpty();
    assertThat(h.published(JobSaved.class)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC12-A11 / INV-BC12-04: a non-searchable job that is already in the list can be removed")
  void nonSearchableJobAlreadyInTheListIsRemoved() {
    JobPostingId job = h.publish(posting(h.newJob()));
    assertSuccess(h.toggle(seeker, job));
    h.paused(job);

    assertThat(assertSuccess(h.toggle(seeker, job))).isEqualTo(ToggleResult.REMOVED);
    assertThat(list(seeker)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC12-A12 / AC-BC12-24 / INV-BC12-05: an expired saved job stays in the list, marked")
  void expiredJobsAreMarkedAndKept() {
    JobPostingId active = h.publish(posting(h.newJob()).title("Active job"));
    JobPostingId expiring = h.publish(posting(h.newJob()).title("Expiring job"));
    assertSuccess(h.toggle(seeker, active));
    assertSuccess(h.toggle(seeker, expiring));
    h.expired(expiring);

    List<InterestedJobView> views = list(seeker);

    assertThat(views).hasSize(2);
    InterestedJobView a =
        views.stream()
            .filter(v -> v.jobPostingId().equals(active.value()))
            .findFirst()
            .orElseThrow();
    InterestedJobView e =
        views.stream()
            .filter(v -> v.jobPostingId().equals(expiring.value()))
            .findFirst()
            .orElseThrow();
    assertThat(a.available()).isTrue();
    assertThat(a.expired()).isFalse();
    assertThat(a.status()).isEqualTo("ACTIVE");
    assertThat(a.title()).isEqualTo("Active job");
    assertThat(e.available()).isFalse();
    assertThat(e.expired()).isTrue();
    assertThat(e.status()).isEqualTo("EXPIRED");
    assertThat(e.title()).isEqualTo("Expiring job");
    assertThat(e.savedAt()).isEqualTo(JobDiscoveryHarness.T0);
  }

  @Test
  @DisplayName(
      "T-BC12-A12 / INV-BC12-05: a suspended saved job stays in the list as unavailable, not"
          + " expired")
  void suspendedJobStaysAsUnavailable() {
    JobPostingId job = h.publish(posting(h.newJob()));
    assertSuccess(h.toggle(seeker, job));
    h.suspended(job);

    InterestedJobView v = list(seeker).get(0);

    assertThat(v.available()).isFalse();
    assertThat(v.expired()).isFalse();
    assertThat(v.status()).isEqualTo("SUSPENDED");
  }

  @Test
  @DisplayName("AC-BC12-23: lists are per seeker; a seeker with no saves has an empty list")
  void listsArePerSeeker() {
    JobSeekerId other = h.newSeeker();
    JobPostingId job = h.publish(posting(h.newJob()));
    assertSuccess(h.toggle(seeker, job));

    assertThat(list(other)).isEmpty();
    assertThat(h.interestedLists.has(other)).isFalse();
  }

  @Test
  @DisplayName("T-BC12-A11 / rule 8: the toggle takes the seeker lock before it writes")
  void toggleTakesTheSeekerLock() {
    JobPostingId job = h.publish(posting(h.newJob()));

    assertSuccess(h.toggle(seeker, job));

    assertThat(h.seekerLock.timesLocked(seeker)).isEqualTo(1);
  }
}
