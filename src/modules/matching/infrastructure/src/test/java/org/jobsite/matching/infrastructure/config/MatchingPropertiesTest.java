package org.jobsite.matching.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class MatchingPropertiesTest {

  @Test
  void defaultsFollowTheSlicePlan() {
    MatchingProperties p = new MatchingProperties(null, null, null, null, null, null);
    assertThat(p.defaultVisible()).isTrue();
    assertThat(p.recalculationChunkSize()).isEqualTo(200);
    assertThat(p.worker().enabled()).isTrue();
    assertThat(p.worker().pollInterval()).isEqualTo(Duration.ofMillis(200));
    assertThat(p.worker().lease()).isEqualTo(Duration.ofMinutes(2));
    assertThat(p.worker().maxAttempts()).isEqualTo(5);
    assertThat(p.weeklyCron()).isEqualTo("0 0 6 * * MON");
    assertThat(p.weeklyZone()).isEqualTo("Asia/Hebron");
    assertThat(p.weeklyBatch()).isEqualTo(200);
  }

  @Test
  void privateDefaultVisibilityIsHonoured() {
    assertThat(new MatchingProperties("private", null, null, null, null, null).defaultVisible())
        .isFalse();
    assertThat(new MatchingProperties("PUBLIC", null, null, null, null, null).defaultVisible())
        .isTrue();
  }
}
