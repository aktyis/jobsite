package org.jobsite.buildingblocks.infrastructure.messaging;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import org.jobsite.buildingblocks.application.ModuleId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One polling thread per module (Foundations §6.2 item 4, §6.3 item 3): runs a round, repeats while
 * the round found work, then sleeps for the poll interval or until {@link #wake(ModuleId)}. A round
 * never runs on the thread that signals (questions.md §K P1-KRN-C4).
 */
final class ModulePollers {

  private static final Logger log = LoggerFactory.getLogger(ModulePollers.class);
  private static final int MAX_ROUNDS_WITHOUT_PAUSE = 1000;

  private final String name;
  private final Duration interval;
  private final Predicate<ModuleId> round;
  private final Map<ModuleId, Semaphore> wakeUps = new LinkedHashMap<>();
  private final List<Thread> threads = new ArrayList<>();
  private volatile boolean running;

  /**
   * @param name thread name prefix
   * @param modules the polled modules
   * @param interval sleep between idle rounds
   * @param round one round for a module; returns {@code true} if it found work
   */
  ModulePollers(String name, List<ModuleId> modules, Duration interval, Predicate<ModuleId> round) {
    this.name = Objects.requireNonNull(name, "name");
    this.interval = Objects.requireNonNull(interval, "interval");
    this.round = Objects.requireNonNull(round, "round");
    modules.forEach(m -> wakeUps.put(m, new Semaphore(0)));
  }

  synchronized void start() {
    if (running) {
      return;
    }
    running = true;
    for (Map.Entry<ModuleId, Semaphore> e : wakeUps.entrySet()) {
      Thread t =
          Thread.ofPlatform()
              .name(name + "-" + e.getKey().folder())
              .daemon(true)
              .unstarted(() -> loop(e.getKey(), e.getValue()));
      threads.add(t);
      t.start();
    }
  }

  synchronized void stop() {
    if (!running) {
      return;
    }
    running = false;
    wakeUps.values().forEach(Semaphore::release);
    for (Thread t : threads) {
      try {
        t.join(TimeUnit.SECONDS.toMillis(10));
        if (t.isAlive()) {
          t.interrupt();
          t.join(TimeUnit.SECONDS.toMillis(5));
        }
      } catch (InterruptedException ie) {
        Thread.currentThread().interrupt();
        break;
      }
    }
    threads.clear();
  }

  boolean isRunning() {
    return running && threads.stream().allMatch(Thread::isAlive);
  }

  /** Wakes the module's thread (no-op for an unknown module or when stopped). */
  void wake(ModuleId module) {
    Semaphore s = wakeUps.get(module);
    if (s != null) {
      s.release();
    }
  }

  private void loop(ModuleId module, Semaphore wakeUp) {
    while (running) {
      try {
        int rounds = 0;
        while (running && round.test(module) && ++rounds < MAX_ROUNDS_WITHOUT_PAUSE) {
          // keep draining while there is work
        }
      } catch (RuntimeException e) {
        if (running) {
          log.warn(
              "{} round for module {} failed; retrying after the poll interval", name, module, e);
        }
      }
      try {
        if (wakeUp.tryAcquire(interval.toMillis(), TimeUnit.MILLISECONDS)) {
          wakeUp.drainPermits();
        }
      } catch (InterruptedException ie) {
        Thread.currentThread().interrupt();
        return;
      }
    }
  }
}
