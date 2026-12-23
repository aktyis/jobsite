package org.jobsite.employer.application.query;

import static org.assertj.core.api.Assertions.assertThat;

import org.jobsite.employer.domain.model.VerificationState;
import org.jobsite.employer.domain.model.VerificationStatus;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Q-BC05-P16 and review S6: the status decides first, then the latest request. */
class NextStepTest {

  @ParameterizedTest
  @CsvSource(
      nullValues = "-",
      value = {
        "REVOKED, VERIFIED, verification.revoked",
        "REVOKED, -, verification.revoked",
        "VERIFIED, VERIFIED, verification.verified",
        "VERIFIED, -, verification.verified",
        "PENDING, AUTO_CHECK_PENDING, verification.auto-check",
        "PENDING, MANUAL_REVIEW, verification.manual-review",
        "PENDING, CONTACTED, verification.contacted",
        "PENDING, VERIFIED, verification.verified",
        "UNVERIFIED, REJECTED, verification.rejected",
        "UNVERIFIED, VERIFIED, verification.request-again",
        "UNVERIFIED, -, verification.request-again"
      })
  void keyFor(VerificationStatus status, VerificationState state, String key) {
    assertThat(EmployerQueries.nextStep(status, state)).isEqualTo(key);
  }
}
