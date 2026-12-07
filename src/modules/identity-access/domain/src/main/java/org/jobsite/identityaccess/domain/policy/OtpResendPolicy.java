package org.jobsite.identityaccess.domain.policy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;

/** Resend limits (INV-BC01-06): minimum interval and maximum codes per hour. */
public final class OtpResendPolicy {

  private static final Duration WINDOW = Duration.ofHours(1);

  private OtpResendPolicy() {}

  /** Start of the hourly window ending at {@code now}. */
  public static Instant windowStart(Instant now) {
    return now.minus(WINDOW);
  }

  /**
   * Whether one more code may be issued at {@code now}, given the issue times of earlier codes.
   *
   * @return success, or {@code IDENTITY_ACCESS_OTP_RESEND_RATE_LIMITED}
   */
  public static Result<Void> mayResend(OtpPolicy policy, List<Instant> recentIssues, Instant now) {
    Instant hourAgo = windowStart(now);
    int inWindow = 0;
    for (Instant issued : recentIssues) {
      if (issued.plus(policy.resendMinInterval()).isAfter(now)) {
        return Result.failure(IdentityAccessErrors.otpResendRateLimited());
      }
      if (!issued.isBefore(hourAgo)) {
        inWindow++;
      }
    }
    return inWindow >= policy.maxResendsPerHour()
        ? Result.failure(IdentityAccessErrors.otpResendRateLimited())
        : Result.success();
  }
}
