package org.jobsite.documentlanguage.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-03")
class SignedUrlPolicyTest {

  @Test
  @DisplayName("T-BC03-U06 1 h is capped to 15 min; null gives 5 min; 15 min and 2 min stay")
  void ttl() {
    assertThat(SignedUrlPolicy.effectiveTtl(Duration.ofHours(1))).isEqualTo(Duration.ofMinutes(15));
    assertThat(SignedUrlPolicy.effectiveTtl(null)).isEqualTo(Duration.ofMinutes(5));
    assertThat(SignedUrlPolicy.effectiveTtl(Duration.ofMinutes(15)))
        .isEqualTo(Duration.ofMinutes(15));
    assertThat(SignedUrlPolicy.effectiveTtl(Duration.ofMinutes(2)))
        .isEqualTo(Duration.ofMinutes(2));
    assertThat(SignedUrlPolicy.effectiveTtl(Duration.ZERO)).isEqualTo(Duration.ofMinutes(5));
    assertThat(SignedUrlPolicy.effectiveTtl(Duration.ofSeconds(-1)))
        .isEqualTo(Duration.ofMinutes(5));
  }
}
