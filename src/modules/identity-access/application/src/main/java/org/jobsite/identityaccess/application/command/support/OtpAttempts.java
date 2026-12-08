package org.jobsite.identityaccess.application.command.support;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.OtpChallenge;

/**
 * Stores the outcome of a wrong code atomically (P3-BC01-CR-B1): the attempt is counted on the
 * stored row, and the answer follows the stored state, so N parallel wrong codes cannot exceed the
 * maximum and a stale copy never reopens the challenge.
 */
public final class OtpAttempts {

  private OtpAttempts() {}

  /**
   * Called inside an {@link IndependentUnit} after {@code verify} failed.
   *
   * @param attemptsBefore the attempt count before {@code verify}
   * @param verified the failed result of {@code verify}
   * @return {@code OTP_ATTEMPTS_EXCEEDED} when the stored challenge is now invalidated, {@code
   *     OTP_INVALID} when it was counted or no longer open, else {@code verified} (e.g. expired)
   */
  public static Result<Void> recordWrong(
      IdentityToolkit kit, OtpChallenge challenge, int attemptsBefore, Result<Void> verified) {
    if (challenge.attemptCount() <= attemptsBefore) {
      return verified;
    }
    return kit.otpChallenges()
        .recordFailedAttempt(challenge, kit.now())
        .<Result<Void>>map(stored ->
            stored.invalidatedAt() != null
                ? Result.failure(IdentityAccessErrors.otpAttemptsExceeded())
                : Result.failure(IdentityAccessErrors.otpInvalid()))
        .orElseGet(() -> Result.failure(IdentityAccessErrors.otpInvalid()));
  }
}
