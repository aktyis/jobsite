package org.jobsite.matching.application.process;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.application.Stubs;
import org.jobsite.matching.application.Stubs.Call;
import org.jobsite.matching.domain.repository.SeekerMatchingViewRepository;
import org.jobsite.matching.domain.repository.WeeklyBatchRunRepository;
import org.junit.jupiter.api.Test;

class WeeklyRecommendationRunnerTest {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
  private static final LocalDate WEEK = LocalDate.of(2026, 11, 30);

  private final List<Call> log = new ArrayList<>();

  private WeeklyRecommendationRunner runner(boolean claimed) {
    return new WeeklyRecommendationRunner(
        Stubs.of(CommandBus.class, log, c -> Result.success(List.of())),
        Stubs.of(SeekerMatchingViewRepository.class, log),
        Stubs.of(
            WeeklyBatchRunRepository.class,
            log,
            c -> c.method().equals("tryClaim") ? claimed : Stubs.DEFAULT),
        Clock.fixed(NOW, ZoneOffset.UTC),
        10,
        "node-1");
  }

  @Test
  void aNodeThatCannotClaimTheWeekDoesNothing() {
    runner(false).run(WEEK);
    assertThat(log).hasSize(1);
    assertThat(log.get(0).name()).isEqualTo("WeeklyBatchRunRepository.tryClaim");
  }

  @Test
  void theClaimIsRenewedForEveryPageWithATenMinuteLease() {
    runner(true).run(WEEK);
    List<Call> claims =
        log.stream().filter(c -> c.name().equals("WeeklyBatchRunRepository.tryClaim")).toList();
    assertThat(claims).hasSize(2);
    assertThat(claims.get(0).args())
        .containsExactly(WEEK, "node-1", NOW, NOW.plus(Duration.ofMinutes(10)));
    assertThat(WeeklyRecommendationRunner.CLAIM_LEASE).isEqualTo(Duration.ofMinutes(10));
    assertThat(log.stream().filter(c -> c.name().equals("WeeklyBatchRunRepository.save")))
        .hasSize(1);
  }
}
