package org.jobsite.jobseekerprofile.domain.model;

import java.time.Instant;

/** Behavior-tracking consent; default not given (INV-BC04-16). */
public record BehaviorConsent(boolean given, Instant changedAt) {

  public static BehaviorConsent notGiven() {
    return new BehaviorConsent(false, null);
  }
}
