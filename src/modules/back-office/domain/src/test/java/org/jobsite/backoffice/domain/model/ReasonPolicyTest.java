package org.jobsite.backoffice.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ReasonPolicyTest {

  @Test
  @DisplayName("T-BC14-U07 blank, too long, and trimmed reasons")
  void reasons() {
    assertThat(ReasonPolicy.requireReason(null).error().code())
        .isEqualTo(BackOfficeErrors.REASON_REQUIRED);
    assertThat(ReasonPolicy.requireReason("   ").error().code())
        .isEqualTo(BackOfficeErrors.REASON_REQUIRED);
    assertThat(ReasonPolicy.requireReason("x".repeat(1001)).error().code())
        .isEqualTo(BackOfficeErrors.REASON_TOO_LONG);
    assertThat(ReasonPolicy.requireReason("x".repeat(1000)).isFailure()).isFalse();
    assertThat(ReasonPolicy.requireReason(" ok ").value()).isEqualTo("ok");
  }

  @Test
  @DisplayName("trimming happens before the length check")
  void trimBeforeLength() {
    assertThat(ReasonPolicy.requireReason(" " + "x".repeat(1000) + " ").value()).hasSize(1000);
  }
}
