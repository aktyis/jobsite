package org.jobsite.jobseekerprofile.application.process;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.application.command.FlagRetiredSkillsCommand;
import org.jobsite.jobseekerprofile.domain.model.RetiredSkillTask;
import org.jobsite.jobseekerprofile.domain.repository.RetiredSkillTaskRepository;

/**
 * Works off the retired-skill tasks (Q-BC04-PL-03). Each task is isolated (arch review S-3): a
 * failure or an exception postpones that task with exponential backoff (1 min doubling, at most 1
 * h) and the run goes on with the next one; after {@value #MAX_ATTEMPTS} failed attempts the task
 * is dropped with a WARN. A task is tried at most once per run. Flagging is state-based, so a task
 * re-run after a crash between flag and delete is harmless.
 */
public final class RetiredSkillFlagRunner {

  private static final Logger LOG = System.getLogger(RetiredSkillFlagRunner.class.getName());
  static final int BATCH = 50;
  static final int MAX_ATTEMPTS = 10;
  static final Duration FIRST_BACKOFF = Duration.ofMinutes(1);
  static final Duration MAX_BACKOFF = Duration.ofHours(1);

  private final RetiredSkillTaskRepository tasks;
  private final CommandBus bus;
  private final Clock clock;

  public RetiredSkillFlagRunner(RetiredSkillTaskRepository tasks, CommandBus bus, Clock clock) {
    this.tasks = tasks;
    this.bus = bus;
    this.clock = clock;
  }

  public void run() {
    Set<Key> tried = new HashSet<>();
    while (true) {
      List<RetiredSkillTask> fresh =
          tasks.findDue(BATCH, clock.instant()).stream()
              .filter(t -> !tried.contains(Key.of(t)))
              .toList();
      if (fresh.isEmpty()) {
        return;
      }
      for (RetiredSkillTask t : fresh) {
        tried.add(Key.of(t));
        work(t);
      }
    }
  }

  private void work(RetiredSkillTask t) {
    String failure;
    try {
      Result<Void> r = bus.send(new FlagRetiredSkillsCommand(t.jobSeekerId(), t.skillCodes()));
      if (r.isSuccess()) {
        tasks.delete(t.jobSeekerId(), t.taxonomyVersion());
        return;
      }
      failure = r.error().code();
    } catch (RuntimeException e) {
      failure = e.getClass().getSimpleName();
    }
    failed(t, failure);
  }

  private void failed(RetiredSkillTask t, String failure) {
    Instant now = clock.instant();
    int attempts =
        tasks.recordFailure(t.jobSeekerId(), t.taxonomyVersion(), n -> now.plus(backoff(n)));
    if (attempts >= MAX_ATTEMPTS) {
      tasks.delete(t.jobSeekerId(), t.taxonomyVersion());
      LOG.log(
          Level.WARNING,
          "Retired-skill flagging abandoned after {0} attempts: jobSeekerId={1} failure={2}",
          attempts,
          t.jobSeekerId().value(),
          failure);
      return;
    }
    Instant retryAt = now.plus(backoff(attempts));
    LOG.log(
        Level.WARNING,
        "Retired-skill flagging failed: jobSeekerId={0} failure={1} attempt={2} retryAt={3}",
        t.jobSeekerId().value(),
        failure,
        attempts,
        retryAt);
  }

  /** 1 min, 2 min, 4 min … capped at 1 h. */
  static Duration backoff(int attempts) {
    int shift = Math.min(Math.max(attempts - 1, 0), 6);
    Duration d = FIRST_BACKOFF.multipliedBy(1L << shift);
    return d.compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : d;
  }

  private record Key(Object jobSeekerId, Object taxonomyVersion) {
    static Key of(RetiredSkillTask t) {
      return new Key(t.jobSeekerId(), t.taxonomyVersion());
    }
  }
}
