package org.jobsite.backoffice.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.jobsite.backoffice.acceptance.support.BackOfficeHarness;
import org.jobsite.backoffice.acceptance.support.LogCapture;
import org.jobsite.backoffice.application.command.RejectEmployerVerification;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S3 (SAGA-EV-5): the verification queue age (Q-SAGA-05, INV-BC14-15): T-BC14-A42 (=
 * T-SAGA-EmployerVerification-08) and A43. Working days are Sunday to Thursday in UTC (Q-BC14-P17);
 * the gauge is the wall-clock age of the oldest open entry in seconds.
 *
 * <p>Calendar facts used (UTC): 2026-12-20 is a Sunday, 2026-12-24 a Thursday. Five working days
 * after Sunday 10:00 is the following Sunday 10:00; five working days after Thursday 16:00 is the
 * Thursday of the next week at 16:00 (Friday and Saturday do not count).
 */
class VerificationQueueAgeAcceptanceTest {

  private static final Instant SUNDAY_10 = Instant.parse("2026-12-20T10:00:00Z");
  private static final Instant THURSDAY_16 = Instant.parse("2026-12-24T16:00:00Z");
  private static final String REASON = "auto-check failed";

  private BackOfficeHarness h;

  @BeforeEach
  void setUp() {
    h = new BackOfficeHarness();
  }

  private static long secondsBetween(Instant from, Instant to) {
    return Duration.between(from, to).getSeconds();
  }

  private static long warningsFor(LogCapture log, EmployerId employer) {
    return log.lines().stream()
        .filter(l -> l.level().equals("WARN") && l.message().contains(employer.value().toString()))
        .count();
  }

  // ------------------------------------------------------------------ A42

  @Test
  @DisplayName(
      "T-BC14-A42 T-SAGA-EmployerVerification-08 AC-BC14-31 INV-BC14-15 E queued Sunday 10:00, E2 a day later: the gauge shows E's age; no WARN one minute before the SLA of 5 working days; exactly one WARN for E after it, none repeated on later runs and none for E2; after an accepted reject for E the gauge shows E2's age; the monitor never decides, audits or calls BC-05")
  void ageGaugeAndOneWarnPerEntry() {
    EmployerId e = h.newEmployer();
    EmployerId e2 = h.newEmployer();
    Instant e2Enqueued = SUNDAY_10.plus(Duration.ofDays(1));
    h.enqueue(e, SUNDAY_10);
    h.enqueue(e2, e2Enqueued);
    int callsBefore = h.calls.size();
    int auditBefore = h.audit.size();

    try (LogCapture log = new LogCapture()) {
      Instant beforeSla = SUNDAY_10.plus(Duration.ofDays(7)).minus(Duration.ofMinutes(1));
      h.clock.set(beforeSla);
      h.monitor.run();
      assertThat(h.metrics.last())
          .as("age of E, one minute before the SLA")
          .isEqualTo(secondsBetween(SUNDAY_10, beforeSla));
      assertThat(warningsFor(log, e)).as("no WARN before the SLA").isZero();

      Instant afterSla = beforeSla.plus(Duration.ofMinutes(2));
      h.clock.set(afterSla);
      h.monitor.run();
      assertThat(h.metrics.last()).isEqualTo(secondsBetween(SUNDAY_10, afterSla));
      assertThat(warningsFor(log, e)).as("one WARN after the SLA").isOne();
      assertThat(warningsFor(log, e2)).isZero();

      Instant later = afterSla.plus(Duration.ofHours(1));
      h.clock.set(later);
      h.monitor.run();
      h.monitor.run();
      assertThat(warningsFor(log, e)).as("the WARN is not repeated").isOne();
      assertThat(warningsFor(log, e2)).isZero();
      assertThat(h.queue.warnedAt(e)).as("sla_warned_at is set once").isPresent();

      assertSuccess(h.bus.send(new RejectEmployerVerification(e, "documents forged", h.officer)));
      assertThat(h.queue.contains(e)).isFalse();
      h.monitor.run();
      assertThat(h.metrics.last())
          .as("E2 is now the oldest")
          .isEqualTo(secondsBetween(e2Enqueued, later));
      assertThat(warningsFor(log, e2)).isZero();
    }
    assertThat(h.queue.contains(e2)).as("nothing is decided automatically").isTrue();
    assertThat(h.calls.size() - callsBefore)
        .as("only the officer's own reject reached an owner")
        .isOne();
    assertThat(h.audit.size() - auditBefore)
        .as("only the officer's own reject was audited")
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC14-A42 INV-BC14-15 the gauge follows the age of the oldest entry on every run and an empty queue shows no age (0 or never set)")
  void gaugeFollowsTheOldest() {
    h.monitor.run();
    assertThat(h.metrics.last()).as("empty queue").isLessThanOrEqualTo(0);

    EmployerId e = h.newEmployer();
    h.enqueue(e, SUNDAY_10);
    h.clock.set(SUNDAY_10.plusSeconds(3600));
    h.monitor.run();
    assertThat(h.metrics.last()).isEqualTo(3600);

    h.clock.set(SUNDAY_10.plusSeconds(7200));
    h.monitor.run();
    assertThat(h.metrics.last()).isEqualTo(7200);
  }

  @Test
  @DisplayName(
      "T-BC14-A42 INV-BC14-15 the WARN names the employer; it carries no reason text of the queue entry")
  void warnNamesTheEmployerAndNothingElse() {
    EmployerId e = h.newEmployer();
    h.enqueue(e, SUNDAY_10);
    h.clock.set(SUNDAY_10.plus(Duration.ofDays(8)));

    try (LogCapture log = new LogCapture()) {
      h.monitor.run();

      List<LogCapture.Line> warnings =
          log.lines().stream().filter(l -> l.level().equals("WARN")).toList();
      assertThat(warnings).hasSize(1);
      assertThat(warnings.get(0).message()).contains(e.value().toString());
      assertThat(log.texts()).noneMatch(t -> t.contains(REASON));
    }
  }

  // ------------------------------------------------------------------ A43

  @Test
  @DisplayName(
      "T-BC14-A43 AC-BC14-31 an entry enqueued Thursday 16:00: no WARN at the next Wednesday 15:59 (Friday and Saturday are not working days), one WARN at the next Thursday 16:01")
  void fiveWorkingDaysSkipFridayAndSaturday() {
    EmployerId e = h.newEmployer();
    h.enqueue(e, THURSDAY_16);

    try (LogCapture log = new LogCapture()) {
      h.clock.set(Instant.parse("2026-12-30T15:59:00Z"));
      h.monitor.run();
      assertThat(warningsFor(log, e)).as("Wednesday 15:59").isZero();

      h.clock.set(Instant.parse("2026-12-31T16:01:00Z"));
      h.monitor.run();
      assertThat(warningsFor(log, e)).as("Thursday 16:01").isOne();
    }
  }

  @Test
  @DisplayName(
      "T-BC14-A43 INV-BC14-15 the SLA is reached AT five working days: exactly the next Thursday 16:00 already warns")
  void warnsExactlyAtTheSla() {
    EmployerId e = h.newEmployer();
    h.enqueue(e, THURSDAY_16);
    h.clock.set(Instant.parse("2026-12-31T16:00:00Z"));

    try (LogCapture log = new LogCapture()) {
      h.monitor.run();

      assertThat(warningsFor(log, e)).isOne();
    }
  }

  @Test
  @DisplayName(
      "T-BC14-A43 INV-BC14-15 Friday and Saturday are not working days: a Sunday 10:00 entry does not warn after 5 or 6 calendar days (Friday, Saturday) and warns after 7 (the next Sunday)")
  void weekendIsNotCounted() {
    EmployerId e = h.newEmployer();
    h.enqueue(e, SUNDAY_10);

    try (LogCapture log = new LogCapture()) {
      h.clock.set(SUNDAY_10.plus(Duration.ofDays(5)).plus(Duration.ofMinutes(1)));
      h.monitor.run();
      assertThat(warningsFor(log, e)).as("5 calendar days later (Friday)").isZero();

      h.clock.set(SUNDAY_10.plus(Duration.ofDays(6)).plus(Duration.ofMinutes(1)));
      h.monitor.run();
      assertThat(warningsFor(log, e)).as("6 calendar days later (Saturday)").isZero();

      h.clock.set(SUNDAY_10.plus(Duration.ofDays(7)).plus(Duration.ofMinutes(1)));
      h.monitor.run();
      assertThat(warningsFor(log, e)).as("7 calendar days later (Sunday)").isOne();
    }
  }
}
