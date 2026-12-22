package org.jobsite.activitytracking.domain.model;

import org.jobsite.buildingblocks.domain.Error;

/**
 * Error catalogue of BC-10 (package §10, slice plan rule 8). Messages carry no event content.
 * {@code UNMAPPED_EVENT} and {@code INVALID_PAYLOAD} are logged and acked, {@code PURGE_FAILED} is
 * stored on the run: none of these is an HTTP status.
 */
public final class ActivityTrackingErrors {

  public static final String INVALID_LIMIT = "ACTIVITY_TRACKING_INVALID_LIMIT";
  public static final String INVALID_PERIOD = "ACTIVITY_TRACKING_INVALID_PERIOD";
  public static final String UNKNOWN_ACTIVITY_TYPE = "ACTIVITY_TRACKING_UNKNOWN_ACTIVITY_TYPE";
  public static final String UNMAPPED_EVENT = "ACTIVITY_TRACKING_UNMAPPED_EVENT";
  public static final String INVALID_PAYLOAD = "ACTIVITY_TRACKING_INVALID_PAYLOAD";
  public static final String PURGE_FAILED = "ACTIVITY_TRACKING_PURGE_FAILED";
  public static final String PURGE_RUN_NOT_FOUND = "ACTIVITY_TRACKING_PURGE_RUN_NOT_FOUND";

  private ActivityTrackingErrors() {}

  public static Error invalidLimit(int limit, int min, int max) {
    return Error.validation(
        INVALID_LIMIT, "limit must be " + min + " to " + max + ", was " + limit);
  }

  public static Error invalidPeriod() {
    return Error.validation(INVALID_PERIOD, "from must not be after to.");
  }

  public static Error unknownActivityType(String name) {
    return Error.validation(UNKNOWN_ACTIVITY_TYPE, "Unknown activity or target type: " + name);
  }

  public static Error unmappedEvent(String eventType) {
    return Error.validation(UNMAPPED_EVENT, "No activity mapping for event " + eventType);
  }

  public static Error purgeFailed(String reason) {
    return Error.invalidState(PURGE_FAILED, "The retention purge failed: " + reason);
  }

  public static Error purgeRunNotFound() {
    return Error.notFound(PURGE_RUN_NOT_FOUND, "Purge run not found.");
  }
}
