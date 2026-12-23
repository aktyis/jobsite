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
 *
 * <p>Every round takes a permit of the shared {@link RoundLimiter}, so at most {@code
 * maxConcurrentRounds} rounds (relay and inbox, all modules) hold database connections at once (§L
 * P1-REV-POOL). A round that throws anything except a {@link VirtualMachineError} (other than
 * {@link StackOverflowError}) is logged and the thread keeps polling (review S1).
 */
final class ModulePollers {

  private static final Logger log = LoggerFactory.getLogger(ModulePollers.class);
  private static final int MAX_ROUNDS_WITHOUT_PAUSE = 1000;
  private static final long STOP_TIMEOUT_MS = TimeUnit.SECONDS.toMillis(10);

  private final String name;
  private final Duration interval;
  private final Predicate<ModuleId> round;
  private final RoundLimiter limiter;
  private final Map<ModuleId, Semaphore> wakeUps = new LinkedHashMap<>();
  private final List<Thread> threads = new ArrayList<>();
  private volatile boolean running;

  /**
   * @param name thread name prefix
   * @param modules the polled modules
   * @param interval sleep between idle rounds
   * @param limiter shared bound on concurrent rounds
   * @param round one round for a module; returns {@code true} if it found work
   */
  ModulePollers(
      String name,
      List<ModuleId> modules,
      Duration interval,
      RoundLimiter limiter,
      Predicate<ModuleId> round) {
    this.name = Objects.requireNonNull(name, "name");
    this.interval = Objects.requireNonNull(interval, "interval");
    this.limiter = Objects.requireNonNull(limiter, "limiter");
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
              .uncaughtExceptionHandler(
                  (thread, ex) -> log.error("{} thread {} died", name, thread.getName(), ex))
              .unstarted(() -> loop(e.getKey(), e.getValue()));
      threads.add(t);
      t.start();
    }
  }

  /** Stops all threads: signal, wait up to 10 s in total, then interrupt the rest. */
  synchronized void stop() {
    if (!running) {
      return;
    }
    running = false;
    wakeUps.values().forEach(Semaphore::release);
    long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(STOP_TIMEOUT_MS);
    try {
      for (Thread t : threads) {
        long left = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
        if (left > 0) {
          t.join(left);
        }
      }
      threads.stream().filter(Thread::isAlive).forEach(Thread::interrupt);
      for (Thread t : threads) {
        t.join(TimeUnit.SECONDS.toMillis(2));
      }
    } catch (InterruptedException ie) {
      Thread.currentThread().interrupt();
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
        while (running && limitedRound(module) && ++rounds < MAX_ROUNDS_WITHOUT_PAUSE) {
          // keep draining while there is work
        }
      } catch (InterruptedException ie) {
        Thread.currentThread().interrupt();
        return;
      } catch (VirtualMachineError e) {
        if (!(e instanceof StackOverflowError)) {
          throw e;
        }
        logRoundFailure(module, e);
      } catch (Throwable e) { // review S1: a poison round must not kill the module's poller
        logRoundFailure(module, e);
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

  private boolean limitedRound(ModuleId module) throws InterruptedException {
    limiter.acquire();
    try {
      return round.test(module);
    } finally {
      limiter.release();
    }
  }

  private void logRoundFailure(ModuleId module, Throwable e) {
    if (running) {
      log.warn("{} round for module {} failed; retrying after the poll interval", name, module, e);
    }
  }
}
