package org.jobsite.matching.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class WeeklyRecommendationSchedulerTest {

  private static final ZoneId HEBRON = ZoneId.of("Asia/Hebron");

  @Test
  void theWeekStartsOnMondayInTheConfiguredZone() {
    // Monday 2026-12-21 06:00 local is the batch moment.
    assertThat(WeeklyRecommendationScheduler.weekOf(Instant.parse("2026-12-21T04:00:00Z"), HEBRON))
        .isEqualTo(LocalDate.of(2026, 12, 21));
    assertThat(WeeklyRecommendationScheduler.weekOf(Instant.parse("2026-12-27T10:00:00Z"), HEBRON))
        .isEqualTo(LocalDate.of(2026, 12, 21));
    assertThat(WeeklyRecommendationScheduler.weekOf(Instant.parse("2026-12-28T10:00:00Z"), HEBRON))
        .isEqualTo(LocalDate.of(2026, 12, 28));
  }

  @Test
  void theZoneDecidesTheDayAroundMidnight() {
    Instant sundayNightUtc = Instant.parse("2026-12-20T23:30:00Z");
    assertThat(WeeklyRecommendationScheduler.weekOf(sundayNightUtc, ZoneId.of("UTC")))
        .isEqualTo(LocalDate.of(2026, 12, 14));
    assertThat(WeeklyRecommendationScheduler.weekOf(sundayNightUtc, ZoneId.of("Asia/Tokyo")))
        .isEqualTo(LocalDate.of(2026, 12, 21));
  }
}
