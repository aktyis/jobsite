package org.jobsite.jobposting.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.employer.contracts.events.EmployerDeactivated;
import org.jobsite.employer.contracts.events.EmployerReactivated;
import org.jobsite.jobposting.acceptance.support.InMemoryJobPostingRepository.Unit;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness.Emp;
import org.jobsite.jobposting.acceptance.support.LogCapture;
import org.jobsite.jobposting.application.command.PauseJobPostingCommand;
import org.jobsite.jobposting.contracts.api.JobPostingStatusChangeView;
import org.jobsite.jobposting.contracts.events.JobPaused;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S9 (SAGA-DC-1) — #21d EmployerDeactivated: the subscriber records one pause task per
 * ACTIVE posting; {@code EmployerPostingPauseWorker} pauses one posting per transaction. "Per
 * transaction" is read from the tracked units of {@code InMemoryJobPostingRepository}: every
 * top-level send of the worker and every delivery is one unit.
 */
@Tag("BC-07")
class EmployerDeactivationAcceptanceTest {

  private static final String REASON = "Banned after complaint by Khalil Nasser";

  private final JobPostingHarness h = new JobPostingHarness();

  private JobPostingStatusChangeView last(JobPostingId id) {
    List<JobPostingStatusChangeView> history = h.history(id);
    return history.get(history.size() - 1);
  }

  @Test
  @DisplayName(
      "T-BC07-A12 T-SAGA-AccountDeactivationCascade-05 AC-BC07-27 AC-BC07-35 AC-BC07-29 #21d for an employer with 3 ACTIVE, 1 DRAFT, 1 SUSPENDED (plus another employer's ACTIVE): 3 tasks, the handler changes no posting; the worker pauses each posting in its own transaction (actor SYSTEM, reason EMPLOYER_DEACTIVATED), 3 JobPaused; a redelivered #21d (new eventId) adds no task and no event")
  void deactivationPausesEachPostingAlone() {
    Emp e = h.givenEmployer();
    Emp other = h.givenEmployer();
    JobPostingId a1 = h.givenActive(e);
    JobPostingId a2 = h.givenActive(e);
    JobPostingId a3 = h.givenActive(e);
    JobPostingId draft = h.givenDraft(e);
    JobPostingId suspended = h.givenActive(e);
    h.givenSuspended(suspended);
    JobPostingId foreign = h.givenActive(other);
    h.events.clear();
    h.postings.clearUnits();

    assertSuccess(h.deliverEmployerDeactivated(h.employerDeactivated(e.employerId(), REASON)));

    assertThat(h.pauseTasks.size()).isEqualTo(3);
    for (JobPostingId id : List.of(a1, a2, a3)) {
      assertThat(h.pauseTasks.status(id)).isEqualTo("PENDING");
      assertThat(h.pauseTasks.attempts(id)).isZero();
      assertThat(h.pauseTasks.employerOf(id)).isEqualTo(e.employerId());
      assertThat(h.view(id).status()).as("handler changes no posting").isEqualTo("ACTIVE");
    }
    assertThat(h.pauseTasks.status(draft)).isNull();
    assertThat(h.pauseTasks.status(suspended)).isNull();
    assertThat(h.pauseTasks.status(foreign)).isNull();
    assertThat(h.postings.units()).hasSize(1);
    assertThat(h.postings.units().get(0).written()).isEmpty();
    assertThat(h.events.events()).isEmpty();
    h.postings.clearUnits();

    h.clock.advance(Duration.ofMinutes(1));
    Instant now = h.clock.instant();
    h.pauseWorker.runOnce();

    List<Unit> writing = h.postings.units().stream().filter(u -> !u.written().isEmpty()).toList();
    assertThat(writing).hasSize(3);
    assertThat(writing).allSatisfy(u -> assertThat(u.written()).hasSize(1));
    assertThat(writing.stream().map(u -> u.written().get(0)))
        .containsExactlyInAnyOrder(a1, a2, a3);
    assertThat(h.events.eventsOfType(JobPaused.class))
        .containsExactlyInAnyOrder(new JobPaused(a1), new JobPaused(a2), new JobPaused(a3));
    assertThat(h.events.events()).hasSize(3);
    for (JobPostingId id : List.of(a1, a2, a3)) {
      assertThat(h.view(id).status()).isEqualTo("PAUSED");
      assertThat(h.pauseTasks.status(id)).isEqualTo("DONE");
      assertThat(h.pauseTasks.doneAt(id)).isEqualTo(now);
      JobPostingStatusChangeView change = last(id);
      assertThat(change.fromStatus()).isEqualTo("ACTIVE");
      assertThat(change.toStatus()).isEqualTo("PAUSED");
      assertThat(change.actorType()).isEqualTo("SYSTEM");
      assertThat(change.actorId()).isNull();
      assertThat(change.reason()).isEqualTo("EMPLOYER_DEACTIVATED");
    }
    assertThat(h.view(draft).status()).isEqualTo("DRAFT");
    assertThat(h.view(suspended).status()).isEqualTo("SUSPENDED");
    assertThat(h.view(foreign).status()).isEqualTo("ACTIVE");

    h.events.clear();
    assertSuccess(h.deliverEmployerDeactivated(h.employerDeactivated(e.employerId(), REASON)));
    h.pauseWorker.runOnce();
    assertThat(h.pauseTasks.size()).isEqualTo(3);
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC07-29 AC-BC07-35 a #21d redelivered before the worker ran adds no task; the worker then pauses each posting once")
  void redeliveryBeforeWorker() {
    Emp e = h.givenEmployer();
    JobPostingId a1 = h.givenActive(e);
    JobPostingId a2 = h.givenActive(e);
    h.events.clear();
    EventEnvelope<EmployerDeactivated> first = h.employerDeactivated(e.employerId(), REASON);

    assertSuccess(h.deliverEmployerDeactivated(first));
    assertSuccess(h.deliverEmployerDeactivated(first));
    assertSuccess(h.deliverEmployerDeactivated(h.employerDeactivated(e.employerId(), REASON)));
    assertThat(h.pauseTasks.size()).isEqualTo(2);

    h.pauseWorker.runOnce();
    h.pauseWorker.runOnce();

    assertThat(h.events.eventsOfType(JobPaused.class))
        .containsExactlyInAnyOrder(new JobPaused(a1), new JobPaused(a2));
    assertThat(h.events.events()).hasSize(2);
  }

  @Test
  @DisplayName(
      "T-BC07-A27 T-SAGA-AccountDeactivationCascade-06 AC-BC07-35 3 pause tasks; the store fails once while the worker handles the first: the other 2 are paused, the failed task stays PENDING with attempts 1; the restarted worker pauses it; 3 JobPaused in total")
  void crashLeavesRemainingTasks() {
    Emp e = h.givenEmployer();
    JobPostingId a1 = h.givenActive(e);
    JobPostingId a2 = h.givenActive(e);
    JobPostingId a3 = h.givenActive(e);
    h.events.clear();
    assertSuccess(h.deliverEmployerDeactivated(h.employerDeactivated(e.employerId(), REASON)));
    h.postings.throwOnFind(a1, 1);

    h.pauseWorker.runOnce();

    assertThat(h.view(a1).status()).isEqualTo("ACTIVE");
    assertThat(h.pauseTasks.status(a1)).isEqualTo("PENDING");
    assertThat(h.pauseTasks.attempts(a1)).isEqualTo(1);
    assertThat(h.view(a2).status()).isEqualTo("PAUSED");
    assertThat(h.view(a3).status()).isEqualTo("PAUSED");
    assertThat(h.events.events()).hasSize(2);

    h.pauseWorker.runOnce();

    assertThat(h.view(a1).status()).isEqualTo("PAUSED");
    assertThat(h.pauseTasks.status(a1)).isEqualTo("DONE");
    assertThat(h.events.eventsOfType(JobPaused.class))
        .containsExactlyInAnyOrder(new JobPaused(a1), new JobPaused(a2), new JobPaused(a3));
    assertThat(h.events.events()).hasSize(3);
  }

  @Test
  @DisplayName(
      "T-BC07-A28 a pause task whose posting the employer already PAUSED -> task DONE, no JobPaused; a posting the store cannot reach fails on every run: attempts 1, 2, 3, 4 and exactly one WARN (ids only) when attempts reaches 3")
  void alreadyPausedAndRepeatedFailure() {
    Emp e = h.givenEmployer();
    JobPostingId paused = h.givenActive(e);
    JobPostingId broken = h.givenActive(e);
    assertSuccess(h.deliverEmployerDeactivated(h.employerDeactivated(e.employerId(), REASON)));
    assertSuccess(h.bus.send(new PauseJobPostingCommand(e.actor(), paused)));
    h.events.clear();
    h.postings.unreachable(broken);

    List<Integer> warnings = new java.util.ArrayList<>();
    List<String> texts;
    try (LogCapture logs = new LogCapture()) {
      for (int run = 1; run <= 4; run++) {
        h.pauseWorker.runOnce();
        assertThat(h.pauseTasks.attempts(broken)).as("run %d", run).isEqualTo(run);
        warnings.add(logs.warningsContaining(broken.value().toString()).size());
      }
      texts = logs.texts();
    }

    assertThat(h.pauseTasks.status(paused)).isEqualTo("DONE");
    assertThat(h.events.events()).isEmpty();
    assertThat(h.pauseTasks.status(broken)).isEqualTo("PENDING");
    assertThat(warnings).containsExactly(0, 0, 1, 1);
    assertThat(texts).noneMatch(t -> t.contains("Khalil") || t.contains("complaint"));
    List<JobPostingStatusChangeView> history = h.history(paused);
    assertThat(history.get(history.size() - 1).actorType()).isEqualTo("EMPLOYER");

    h.postings.reachable(broken);
    h.pauseWorker.runOnce();
    assertThat(h.view(broken).status()).isEqualTo("PAUSED");
    assertThat(h.events.events()).containsExactly(new JobPaused(broken));
  }

  @Test
  @DisplayName(
      "AC-BC07-27 EmployerReactivated (#51) resumes nothing: BC-07 has no subscription for it, the paused postings stay PAUSED; the #21d reason is neither stored nor logged (rule 9)")
  void reactivationResumesNothing() {
    Emp e = h.givenEmployer();
    JobPostingId id = h.givenActive(e);
    try (LogCapture logs = new LogCapture()) {
      assertSuccess(h.deliverEmployerDeactivated(h.employerDeactivated(e.employerId(), REASON)));
      h.pauseWorker.runOnce();
      assertThat(logs.texts()).noneMatch(t -> t.contains("Khalil") || t.contains("complaint"));
    }
    h.events.clear();

    List<?> results =
        h.bus.publish(
            h.envelopes.envelope(new EmployerReactivated(e.employerId(), h.clock.instant())));

    assertThat(results).isEmpty();
    assertThat(h.view(id).status()).isEqualTo("PAUSED");
    assertThat(h.events.events()).isEmpty();
    assertThat(h.history(id)).allSatisfy(c -> assertThat(String.valueOf(c.reason())).doesNotContain("Khalil"));
  }
}
