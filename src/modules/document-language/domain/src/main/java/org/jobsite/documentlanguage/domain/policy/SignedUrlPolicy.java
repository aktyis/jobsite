package org.jobsite.documentlanguage.domain.policy;

import java.time.Duration;

/** Signed URL lifetime (package §7, INV-BC03-05): at most 15 minutes, 5 minutes by default. */
public final class SignedUrlPolicy {

  public static final Duration MAX_TTL = Duration.ofMinutes(15);
  public static final Duration DEFAULT_TTL = Duration.ofMinutes(5);

  private SignedUrlPolicy() {}

  /** {@code min(requested, 15 min)}; {@code null}, zero or negative gives the default. */
  public static Duration effectiveTtl(Duration requested) {
    if (requested == null || requested.isZero() || requested.isNegative()) {
      return DEFAULT_TTL;
    }
    return requested.compareTo(MAX_TTL) > 0 ? MAX_TTL : requested;
  }
}
