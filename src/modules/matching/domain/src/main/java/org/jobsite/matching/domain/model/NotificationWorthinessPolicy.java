package org.jobsite.matching.domain.model;

/** Decides whether a state change is worth a #14 (INV-BC11-22). */
public final class NotificationWorthinessPolicy {

  private NotificationWorthinessPolicy() {}

  /** True exactly when the match is ABOVE_THRESHOLD now and was not before ({@code null} = new). */
  public static boolean shouldPublish(MatchState before, MatchState after) {
    return after == MatchState.ABOVE_THRESHOLD && before != MatchState.ABOVE_THRESHOLD;
  }
}
