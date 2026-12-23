package org.jobsite.backoffice.infrastructure.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code jobsite.back-office.*} (the names are a contract with the integration tests): {@code
 * follow-up.enabled}, {@code follow-up.retry-interval}, {@code follow-up.give-up-after}, {@code
 * follow-up.batch}, {@code verification-sla-working-days}, {@code verification-age-check-interval},
 * {@code verification-age.enabled}.
 */
@ConfigurationProperties("jobsite.back-office")
public record BackOfficeProperties(
    FollowUp followUp,
    Integer verificationSlaWorkingDays,
    Duration verificationAgeCheckInterval,
    VerificationAge verificationAge) {

  public BackOfficeProperties {
    followUp = followUp == null ? new FollowUp(null, null, null, null) : followUp;
    verificationSlaWorkingDays =
        verificationSlaWorkingDays == null ? 5 : verificationSlaWorkingDays;
    verificationAgeCheckInterval =
        verificationAgeCheckInterval == null
            ? Duration.ofMinutes(15)
            : verificationAgeCheckInterval;
    verificationAge = verificationAge == null ? new VerificationAge(null) : verificationAge;
  }

  /** The IAM follow-up retrier (Q-SAGA-03). */
  public record FollowUp(
      Boolean enabled, Duration retryInterval, Duration giveUpAfter, Integer batch) {
    public FollowUp {
      enabled = enabled == null || enabled;
      retryInterval = retryInterval == null ? Duration.ofMinutes(5) : retryInterval;
      giveUpAfter = giveUpAfter == null ? Duration.ofHours(24) : giveUpAfter;
      batch = batch == null ? 50 : batch;
    }
  }

  /** The queue age monitor (Q-SAGA-05). */
  public record VerificationAge(Boolean enabled) {
    public VerificationAge {
      enabled = enabled == null || enabled;
    }
  }
}
