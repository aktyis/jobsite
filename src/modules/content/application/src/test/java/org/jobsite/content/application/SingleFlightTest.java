package org.jobsite.content.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.jobsite.content.application.CachingContentReaderTest.MapCache;
import org.jobsite.content.application.CachingContentReaderTest.MutableClock;
import org.jobsite.content.application.query.ContentSourceUnavailableException;
import org.jobsite.content.application.query.FakeReader;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Mutation audit T1 and R-1: waiter results, waiter stale path, maxStale boundary, Errors. */
@Tag("BC-06")
class SingleFlightTest {

  private static final Duration TTL = Duration.ofSeconds(60);
  private final MutableClock clock = new MutableClock();
  private final MapCache cache = new MapCache();
  private final CachingContentReader reader =
      new CachingContentReader(
          new FakeReader().reader(), cache, clock, TTL, Duration.ofSeconds(90));

  /** Runs a blocking leader load, then a waiter on the same key, then releases the leader. */
  private List<Future<String>> leaderAndWaiter(Supplier<String> afterRelease) throws Exception {
    CountDownLatch entered = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      Future<String> leader =
          pool.submit(() ->
              reader.load(
                  "op",
                  "k",
                  () -> {
                    entered.countDown();
                    try {
                      release.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                      Thread.currentThread().interrupt();
                    }
                    return afterRelease.get();
                  }));
      assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
      Future<String> waiter =
          pool.submit(() ->
              reader.<String>load(
                  "op",
                  "k",
                  () -> {
                    throw new AssertionError("the waiter must not call the CMS");
                  }));
      Thread.sleep(150);
      release.countDown();
      return List.of(leader, waiter);
    } finally {
      pool.shutdown();
    }
  }

  @Test
  void waitersGetTheLeadersValue() throws Exception {
    List<Future<String>> f = leaderAndWaiter(() -> "fresh");
    assertThat(f.get(0).get(5, TimeUnit.SECONDS)).isEqualTo("fresh");
    assertThat(f.get(1).get(5, TimeUnit.SECONDS)).isEqualTo("fresh");
  }

  @Test
  void waitersGetTheStaleValueWhenTheLeaderFails() throws Exception {
    Instant t0 = clock.now;
    reader.load("op", "k", () -> "old");
    clock.now = t0.plusSeconds(70);
    List<Future<String>> f =
        leaderAndWaiter(() -> {
          throw new IllegalStateException("down");
        });
    assertThat(f.get(0).get(5, TimeUnit.SECONDS)).isEqualTo("old");
    assertThat(f.get(1).get(5, TimeUnit.SECONDS)).isEqualTo("old");
  }

  @Test
  void anErrorInTheLoaderReleasesWaiters() throws Exception {
    List<Future<String>> f =
        leaderAndWaiter(() -> {
          throw new OutOfMemoryError("simulated");
        });
    assertThatThrownBy(() -> f.get(0).get(5, TimeUnit.SECONDS))
        .hasCauseInstanceOf(OutOfMemoryError.class);
    assertThatThrownBy(() -> f.get(1).get(5, TimeUnit.SECONDS))
        .hasCauseInstanceOf(ContentSourceUnavailableException.class);
  }

  @Test
  void backOffStillServesAtExactlyMaxStale() {
    AtomicInteger calls = new AtomicInteger();
    Instant t0 = clock.now;
    reader.load("op", "k", () -> "v");
    clock.now = t0.plusSeconds(80);
    Supplier<String> failing =
        () -> {
          calls.incrementAndGet();
          throw new IllegalStateException("down");
        };
    assertThat(reader.load("op", "k", failing)).isEqualTo("v");
    clock.now = t0.plusSeconds(90);
    assertThat(reader.load("op", "k", failing)).isEqualTo("v");
    assertThat(calls).as("no CMS call inside back-off at age == maxStale").hasValue(1);
  }
}
