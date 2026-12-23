package org.jobsite.notification.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class NotificationSchedulerTest {

  @Test
  void disabledSchedulerNeverStarts() {
    var s = NotificationScheduler.fixedDelay("t", () -> {}, Duration.ofMillis(10), false);
    s.start();
    assertThat(s.isRunning()).isFalse();
  }

  @Test
  void enabledSchedulerRunsRepeatedlyAndStops() throws InterruptedException {
    CountDownLatch twice = new CountDownLatch(2);
    var s = NotificationScheduler.fixedDelay("t", twice::countDown, Duration.ofMillis(20), true);
    s.start();
    s.start();
    assertThat(s.isRunning()).isTrue();
    assertThat(twice.await(5, TimeUnit.SECONDS)).isTrue();
    s.stop();
    assertThat(s.isRunning()).isFalse();
  }

  @Test
  void aFailingRunDoesNotCancelTheSchedule() throws InterruptedException {
    AtomicInteger runs = new AtomicInteger();
    CountDownLatch three = new CountDownLatch(3);
    var s =
        NotificationScheduler.fixedDelay(
            "t",
            () -> {
              runs.incrementAndGet();
              three.countDown();
              throw new IllegalStateException("boom");
            },
            Duration.ofMillis(20),
            true);
    s.start();
    assertThat(three.await(5, TimeUnit.SECONDS)).isTrue();
    s.stop();
    assertThat(runs.get()).isGreaterThanOrEqualTo(3);
  }

  @Test
  void runOnceSwallowsExceptions() {
    var s =
        NotificationScheduler.fixedDelay(
            "t",
            () -> {
              throw new IllegalStateException("boom");
            },
            Duration.ofSeconds(1),
            true);
    s.runOnce();
  }

  @Test
  void cronSchedulerStartsAndStops() {
    Clock clock = Clock.fixed(Instant.parse("2026-12-01T04:00:00Z"), ZoneOffset.UTC);
    var s = NotificationScheduler.cron("c", () -> {}, "0 0 5 * * *", clock, true);
    s.start();
    assertThat(s.isRunning()).isTrue();
    s.stop();
    s.stop();
    assertThat(s.isRunning()).isFalse();
  }
}
