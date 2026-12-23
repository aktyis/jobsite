package org.jobsite.jobseekerprofile.domain.model.deletion;

import java.time.Duration;
import java.util.Objects;

/**
 * Timeouts of the AccountDeletion process (Q-BC04-PL-02). The constructor requires {@code 0 <
 * ackTimeout < escalateAfter < legalDeadline} and {@code retryInterval > 0}, so a misconfiguration
 * fails at startup (code review S2).
 *
 * @param ackTimeout STALLED after requestedAt + this (72 h)
 * @param retryInterval re-publish #8 at most this often while STALLED (24 h)
 * @param escalateAfter escalate once at requestedAt + this (7 d)
 * @param legalDeadline the legal deadline shown to admins (30 d)
 */
public record AccountDeletionTimeoutPolicy(
    Duration ackTimeout, Duration retryInterval, Duration escalateAfter, Duration legalDeadline) {

  public AccountDeletionTimeoutPolicy {
    Objects.requireNonNull(ackTimeout, "ackTimeout");
    Objects.requireNonNull(retryInterval, "retryInterval");
    Objects.requireNonNull(escalateAfter, "escalateAfter");
    Objects.requireNonNull(legalDeadline, "legalDeadline");
    if (!ackTimeout.isPositive() || !retryInterval.isPositive()) {
      throw new IllegalArgumentException("ack-timeout and retry-interval must be positive");
    }
    if (ackTimeout.compareTo(escalateAfter) >= 0) {
      throw new IllegalArgumentException("ack-timeout must be shorter than escalate-after");
    }
    if (escalateAfter.compareTo(legalDeadline) >= 0) {
      throw new IllegalArgumentException("escalate-after must be shorter than legal-deadline");
    }
  }
}
