package org.jobsite.identityaccess.domain.policy;

import java.time.Duration;
import java.util.Objects;
import org.jobsite.identityaccess.domain.model.OtpPurpose;

/**
 * One-time code rules (package §5.3).
 *
 * @param codeLength digits of a code (fixed 6)
 * @param ttl lifetime of an activation code
 * @param maxAttempts wrong codes before the challenge is invalidated
 * @param resendMinInterval minimum time between two issued codes
 * @param maxResendsPerHour codes issued per hour at most
 * @param resetCodeTtl lifetime of a password reset code
 * @param emailLinkTtl lifetime of an email verification link
 */
public record OtpPolicy(
    int codeLength,
    Duration ttl,
    int maxAttempts,
    Duration resendMinInterval,
    int maxResendsPerHour,
    Duration resetCodeTtl,
    Duration emailLinkTtl) {

  public OtpPolicy {
    Objects.requireNonNull(ttl, "ttl");
    Objects.requireNonNull(resendMinInterval, "resendMinInterval");
    Objects.requireNonNull(resetCodeTtl, "resetCodeTtl");
    Objects.requireNonNull(emailLinkTtl, "emailLinkTtl");
    if (codeLength <= 0 || maxAttempts <= 0 || maxResendsPerHour <= 0) {
      throw new IllegalArgumentException("OTP policy values must be > 0");
    }
  }

  /** Lifetime of a challenge of the given purpose. */
  public Duration ttlOf(OtpPurpose purpose) {
    return switch (purpose) {
      case ACCOUNT_ACTIVATION -> ttl;
      case PASSWORD_RESET -> resetCodeTtl;
      case EMAIL_VERIFICATION -> emailLinkTtl;
      case MFA_LOGIN -> Duration.ofMinutes(5);
    };
  }
}
