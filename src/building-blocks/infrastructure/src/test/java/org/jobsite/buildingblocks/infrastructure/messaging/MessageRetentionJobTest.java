package org.jobsite.buildingblocks.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** {@link MessageRetentionJob} run logic with fake steps (no database). */
class MessageRetentionJobTest {

  private static final ModuleId A = new ModuleId("alpha");
  private static final ModuleId B = new ModuleId("beta");
  private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");

  /** One recorded batch call. */
  record Call(String step, ModuleId module, Instant cutoff, Instant now, int limit) {}

  private final List<Call> calls = new ArrayList<>();
  private final MutableClock clock = new MutableClock(NOW);

  private MessageRetentionJob.Step step(String name, Duration age, int... results) {
    AtomicInteger i = new AtomicInteger();
    return new MessageRetentionJob.Step(
        name,
        now -> now.minus(age),
        (module, cutoff, now, limit) -> {
          calls.add(new Call(name, module, cutoff, now, limit));
          int k = i.getAndIncrement();
          return k < results.length ? results[k] : 0;
        });
  }

  private MessageRetentionJob job(int batchSize, MessageRetentionJob.Step... steps) {
    return new MessageRetentionJob(
        List.of(A, B),
        List.of(steps),
        clock,
        new MessageRetentionProperties(null, null, null, batchSize),
        RoundLimiter.forPool(10, null));
  }

  @Test
  @DisplayName("each module and step runs with the business-clock cutoff and the batch size")
  void cutoffFromClock() {
    long total =
        job(5, step("outbox", Duration.ofDays(14)), step("inbox", Duration.ofDays(7))).runOnce();

    assertThat(total).isZero();
    assertThat(calls)
        .containsExactly(
            new Call("outbox", A, NOW.minus(Duration.ofDays(14)), NOW, 5),
            new Call("inbox", A, NOW.minus(Duration.ofDays(7)), NOW, 5),
            new Call("outbox", B, NOW.minus(Duration.ofDays(14)), NOW, 5),
            new Call("inbox", B, NOW.minus(Duration.ofDays(7)), NOW, 5));

    calls.clear();
    clock.advance(Duration.ofHours(1));
    job(5, step("outbox", Duration.ofDays(14))).runOnce();
    assertThat(calls.get(0).now()).isEqualTo(NOW.plus(Duration.ofHours(1)));
  }

  @Test
  @DisplayName("batches repeat while full and stop at the first partial batch")
  void batches() {
    long total = job(2, step("outbox", Duration.ofDays(14), 2, 2, 1, 2)).runOnce();

    // module A: 2 + 2 + 1 (partial, stop); module B: continues with the next results: 2, 0
    assertThat(total).isEqualTo(7);
    assertThat(calls.stream().filter(c -> c.module().equals(A))).hasSize(3);
    assertThat(calls.stream().filter(c -> c.module().equals(B))).hasSize(2);
  }

  @Test
  @DisplayName("a run is bounded: at most MAX_BATCHES_PER_RUN batches per module and step")
  void bounded() {
    MessageRetentionJob.Step endless =
        new MessageRetentionJob.Step(
            "endless",
            now -> now,
            (module, cutoff, now, limit) -> {
              calls.add(new Call("endless", module, cutoff, now, limit));
              return limit;
            });

    long total = job(1, endless).runOnce();

    assertThat(total).isEqualTo(2L * MessageRetentionJob.MAX_BATCHES_PER_RUN);
  }

  @Test
  @DisplayName("a failing step or module is skipped; the others still run")
  void failureIsolated() {
    MessageRetentionJob.Step failing =
        new MessageRetentionJob.Step(
            "failing",
            now -> now,
            (module, cutoff, now, limit) -> {
              if (module.equals(A)) {
                throw new IllegalStateException("schema missing");
              }
              calls.add(new Call("failing", module, cutoff, now, limit));
              return 1;
            });

    long total = job(10, failing, step("inbox", Duration.ofDays(14), 3, 4)).runOnce();

    assertThat(total).isEqualTo(1 + 3 + 4);
    assertThat(calls)
        .extracting(c -> c.step() + "@" + c.module().folder())
        .containsExactly("inbox@alpha", "failing@beta", "inbox@beta");
  }

  @Test
  @DisplayName("an interrupted run returns what it did so far and keeps the interrupt flag")
  void interrupted() {
    try {
      Thread.currentThread().interrupt();
      long total = job(10, step("outbox", Duration.ofDays(14), 5)).runOnce();
      assertThat(total).isZero();
      assertThat(Thread.currentThread().isInterrupted()).isTrue();
    } finally {
      Thread.interrupted(); // clear for the next test
    }
  }
}
