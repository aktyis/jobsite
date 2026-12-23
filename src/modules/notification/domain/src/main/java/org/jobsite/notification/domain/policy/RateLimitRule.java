package org.jobsite.notification.domain.policy;

import org.jobsite.notification.domain.model.ChannelRow;

/**
 * At most {@code maxPerUserPerDay} non-mandatory emails or SMS a day; the rest goes to the digest.
 */
public final class RateLimitRule {

  private final int maxPerUserPerDay;

  public RateLimitRule(int maxPerUserPerDay) {
    if (maxPerUserPerDay < 1) {
      throw new IllegalArgumentException("maxPerUserPerDay must be >= 1");
    }
    this.maxPerUserPerDay = maxPerUserPerDay;
  }

  /** Whether one more immediate delivery would pass the limit; mandatory types are exempt. */
  public boolean overDailyLimit(ChannelRow row, long sentToday) {
    return !row.mandatory() && sentToday >= maxPerUserPerDay;
  }
}
