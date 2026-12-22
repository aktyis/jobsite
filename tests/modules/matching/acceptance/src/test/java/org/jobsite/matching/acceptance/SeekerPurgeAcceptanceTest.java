package org.jobsite.matching.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.jobsite.matching.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.jobsite.matching.acceptance.support.Fixtures;
import org.jobsite.matching.acceptance.support.MatchingHarness;
import org.jobsite.matching.application.command.AddCandidateToTalentPool;
import org.jobsite.matching.application.command.DismissRecommendation;
import org.jobsite.matching.application.command.MarkRecommendationViewed;
import org.jobsite.matching.application.command.PurgeSeekerData;
import org.jobsite.matching.application.command.RemoveFromShortlist;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.jobsite.matching.domain.model.TaskType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S8: account deletion #8, the purge guard and the #46 acknowledgement (AC-BC11-40, 47;
 * T-BC11-A12, A50 (rollback part), A51, A52; T-SAGA-AccountDeletion-14, -21).
 */
@Tag("BC-11")
class SeekerPurgeAcceptanceTest {

  private final MatchingHarness h = new MatchingHarness();
  private final EmployerId employer = h.newEmployer();
  private final Actor recruiter = h.recruiter(employer);
  private final JobSeekerId s = h.newSeeker();
  private final JobSeekerId bystander = h.newSeeker();
  private JobPostingId j1;
  private JobPostingId j2;

  /** S holds data in every table; a bystander shares the jobs, shortlists and pool. */
  private void givenSeekerData() {
    j1 = h.newJob();
    j2 = h.newJob();
    h.job(j1, employer, Fixtures.job().scoring(80).build());
    h.job(j2, employer, Fixtures.job().scoring(70).build());
    h.seeker(s, Fixtures.centurion());
    h.seeker(bystander, Fixtures.centurion());
    h.settle();
    h.consent(s, true);
    h.signal(s, j1, "saved", 2.0);
    h.applied(s, j1, employer);
    assertSuccess(h.bus.send(new MarkRecommendationViewed(h.seekerActor(s), j1)));
    assertSuccess(h.bus.send(new MarkRecommendationViewed(h.seekerActor(s), j2)));
    assertSuccess(h.bus.send(new DismissRecommendation(h.seekerActor(s), j2)));
    assertSuccess(h.bus.send(new RemoveFromShortlist(recruiter, j2, s)));
    assertSuccess(h.bus.send(new AddCandidateToTalentPool(recruiter, s)));
    assertSuccess(h.bus.send(new AddCandidateToTalentPool(recruiter, bystander)));
    h.clock.advance(Duration.ofMinutes(1));
    h.preferences(s, MatchingHarness.preferredLocations("NABLUS"));
    assertThat(h.tasks.pendingFor(TaskType.SEEKER, s.value())).isNotEmpty();
  }

  private void assertNothingOf(JobSeekerId x) {
    assertThat(h.seekerViews.has(x)).as("view").isFalse();
    assertThat(h.matches.count(x)).as("matches").isZero();
    assertThat(h.recommendations.of(x)).as("recommendations").isEmpty();
    assertThat(h.behavior.has(x)).as("behavior").isFalse();
    assertThat(h.outcomes.of(x)).as("outcomes").isEmpty();
    assertThat(h.tasks.forTarget(x.value())).as("tasks").isEmpty();
    assertThat(h.shortlists.all())
        .allSatisfy(l -> {
          assertThat(l.entries()).extracting(e -> e.jobSeekerId()).doesNotContain(x);
          assertThat(l.manuallyRemoved()).doesNotContain(x);
        });
    assertThat(h.talentPools.all())
        .allSatisfy(
            p -> assertThat(p.members()).extracting(m -> m.jobSeekerId()).doesNotContain(x));
  }

  private List<SeekerDataPurged> acks() {
    return h.published(SeekerDataPurged.class);
  }

  @Test
  @DisplayName(
      "T-BC11-A12 AC-BC11-40 #8 deletes every row of the seeker (view, matches, recommendations, behavior, outcome, shortlist entries and removal marks, pool membership, pending tasks), keeps the bystander's, empties the behavior-signal inbox rows (P07), and publishes one #46 (MR) with the purge time")
  void accountDeletionPurgesEverything() {
    givenSeekerData();
    int crossingsBefore = h.published(MatchGenerated.class).size();
    h.clock.advance(Duration.ofMinutes(5));

    assertThat(h.purge(s).isSuccess()).isTrue();

    assertNothingOf(s);
    assertThat(h.purged.isPurged(s)).isTrue();
    assertThat(h.inboxPurger.calls()).contains(s);
    assertThat(acks()).hasSize(1);
    assertThat(acks().get(0).jobSeekerId()).isEqualTo(s);
    assertThat(acks().get(0).context()).isEqualTo(PurgeContext.MR);
    assertThat(acks().get(0).purgedAt()).isEqualTo(h.clock.instant());
    assertThat(acks().get(0).aggregateId()).isEqualTo(s.toString());
    assertThat(h.matches.count(bystander)).isEqualTo(2);
    assertThat(h.seekerViews.has(bystander)).isTrue();
    assertThat(h.talentPools.findById(employer).members())
        .extracting(m -> m.jobSeekerId())
        .containsExactly(bystander);
    assertThat(h.published(MatchGenerated.class)).hasSize(crossingsBefore);
  }

  @Test
  @DisplayName(
      "T-BC11-A12 INV-BC11-30 the purge command itself records no event (the #46 ack is the subscriber's), and the purge is repeatable: a second #8 with a new eventId publishes a second ack")
  void purgeCommandPublishesNothingAndRepeats() {
    givenSeekerData();
    h.events.clear();

    assertSuccess(h.bus.send(new PurgeSeekerData(s)));

    assertThat(h.events.events()).isEmpty();
    assertNothingOf(s);
    assertThat(h.purged.isPurged(s)).isTrue();

    assertThat(h.purge(s).isSuccess()).isTrue();
    assertThat(acks()).hasSize(1);
    assertThat(h.purge(s).isSuccess()).isTrue();
    assertThat(acks()).hasSize(2);
  }

  @Test
  @DisplayName(
      "T-BC11-A50 INV-BC11-30 when the #46 publisher fails the purge rolls back as a whole: view, matches, recommendations, behavior, outcome, tasks and the tombstone are as before, no ack; after healing the retry purges")
  void publisherFailureRollsBackThePurge() {
    givenSeekerData();
    long matches = h.matches.count(s);
    int recommendations = h.recommendations.of(s).size();
    int tasks = h.tasks.forTarget(s.value()).size();
    h.publisher.failOn(SeekerDataPurged.class);

    assertThatThrownBy(() -> h.purge(s)).isInstanceOf(IllegalStateException.class);

    assertThat(h.seekerViews.has(s)).isTrue();
    assertThat(h.matches.count(s)).isEqualTo(matches);
    assertThat(h.recommendations.of(s)).hasSize(recommendations);
    assertThat(h.behavior.has(s)).isTrue();
    assertThat(h.outcomes.of(s)).isNotEmpty();
    assertThat(h.tasks.forTarget(s.value())).hasSize(tasks);
    assertThat(h.purged.isPurged(s)).isFalse();
    assertThat(acks()).isEmpty();

    h.publisher.heal();
    assertThat(h.purge(s).isSuccess()).isTrue();
    assertNothingOf(s);
    assertThat(acks()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC11-A51 AC-BC11-47 INV-BC11-36 after the purge, late #12, #6, #7, #9, #37, #40, #42, #47 and #48 for the seeker are Success without effect (no view, match, outcome, behavior or task row, no #14), and so are a stale SEEKER, SEEKER_CLEANUP and SHORTLIST task")
  void lateEventsAndTasksAfterPurgeCreateNothing() {
    givenSeekerData();
    assertThat(h.purge(s).isSuccess()).isTrue();
    int crossings = h.published(MatchGenerated.class).size();

    h.seeker(s, Fixtures.centurion());
    assertThat(h.preferences(s, MatchingHarness.preferredSalary(1, 2)).isSuccess()).isTrue();
    assertThat(h.visibility(s, "PUBLIC").isSuccess()).isTrue();
    assertThat(h.deactivate(s).isSuccess()).isTrue();
    assertThat(h.consent(s, true).isSuccess()).isTrue();
    assertThat(h.signal(s, j1, "saved", 1.0).isSuccess()).isTrue();
    assertThat(h.applied(s, j1, employer).isSuccess()).isTrue();
    assertThat(h.hired(s, j1).isSuccess()).isTrue();
    assertThat(h.reactivate(s).isSuccess()).isTrue();

    assertNothingOf(s);

    h.tasks.enqueue(TaskType.SEEKER, s.value(), h.clock.instant());
    h.tasks.enqueue(TaskType.SEEKER_CLEANUP, s.value(), h.clock.instant());
    h.tasks.enqueue(TaskType.SHORTLIST, j1.value(), h.clock.instant());
    h.settle();

    assertThat(h.tasks.pendingFor(TaskType.SEEKER, s.value())).isEmpty();
    assertThat(h.tasks.pendingFor(TaskType.SEEKER_CLEANUP, s.value())).isEmpty();
    assertThat(h.seekerViews.has(s)).isFalse();
    assertThat(h.matches.count(s)).isZero();
    assertThat(h.shortlists.all())
        .allSatisfy(
            l -> assertThat(l.entries()).extracting(e -> e.jobSeekerId()).doesNotContain(s));
    assertThat(h.published(MatchGenerated.class)).hasSize(crossings);
  }

  @Test
  @DisplayName(
      "T-BC11-A52 AC-BC11-47 T-SAGA-AccountDeletion-14 #8 for a seeker that is already purged, and for one never known, is Success with exactly one #46 (MR) per delivery and no other change")
  void repeatedAndUnknownDeletionIsAcknowledged() {
    givenSeekerData();
    JobSeekerId stranger = h.newSeeker();

    assertThat(h.purge(stranger).isSuccess()).isTrue();

    assertThat(acks()).hasSize(1);
    assertThat(acks().get(0).jobSeekerId()).isEqualTo(stranger);
    assertThat(acks().get(0).context()).isEqualTo(PurgeContext.MR);
    assertThat(h.seekerViews.has(stranger)).isFalse();
    assertThat(h.matches.count(s)).isGreaterThan(0);

    assertThat(h.purge(s).isSuccess()).isTrue();
    assertThat(acks()).hasSize(2);
    long viewsAfter = h.seekerViews.all().size();

    assertThat(h.purge(s).isSuccess()).isTrue();

    assertThat(acks()).hasSize(3);
    assertThat(acks().get(2).jobSeekerId()).isEqualTo(s);
    assertThat(h.seekerViews.all()).hasSize((int) viewsAfter);
    assertThat(h.seekerViews.has(bystander)).isTrue();
  }
}
