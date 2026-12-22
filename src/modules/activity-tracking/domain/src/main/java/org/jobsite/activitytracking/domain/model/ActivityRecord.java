package org.jobsite.activitytracking.domain.model;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * One recorded activity (package §5.1). Immutable (INV-BC10-01): no setters; the only change is
 * {@link #anonymize()}, used by the seeker purge for business records.
 */
public record ActivityRecord(
    ActivityId id,
    ActivityActorType actorType,
    UUID actorId,
    String guestSessionId,
    UUID subjectSeekerId,
    ActivityType activityType,
    TargetRef target,
    Map<String, String> details,
    Instant occurredAt,
    UUID sourceEventId,
    Instant recordedAt,
    boolean anonymized) {

  public ActivityRecord {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(actorType, "actorType");
    Objects.requireNonNull(activityType, "activityType");
    Objects.requireNonNull(occurredAt, "occurredAt");
    Objects.requireNonNull(sourceEventId, "sourceEventId");
    Objects.requireNonNull(recordedAt, "recordedAt");
    details = Map.copyOf(details == null ? Map.of() : details);
  }

  /** A new record of a mapped activity, from the source event's id and time. */
  public static ActivityRecord from(
      MappedActivity mapped,
      ActivityId id,
      UUID sourceEventId,
      Instant occurredAt,
      Instant recordedAt) {
    return new ActivityRecord(
        id,
        mapped.actorType(),
        mapped.actorId(),
        mapped.guestSessionId(),
        mapped.subjectSeekerId(),
        mapped.activityType(),
        mapped.target(),
        mapped.details(),
        occurredAt,
        sourceEventId,
        recordedAt,
        false);
  }

  /**
   * The anonymised form (INV-BC10-01 exception, INV-BC10-03): the actor id is dropped if the actor
   * was the seeker, the subject seeker and a seeker target are removed; type, time and the rest
   * stay.
   */
  public ActivityRecord anonymize() {
    UUID remainingActor = actorType == ActivityActorType.SEEKER ? null : actorId;
    TargetRef remainingTarget =
        target != null && target.type() == TargetType.JOB_SEEKER ? null : target;
    return new ActivityRecord(
        id,
        actorType,
        remainingActor,
        guestSessionId,
        null,
        activityType,
        remainingTarget,
        details,
        occurredAt,
        sourceEventId,
        recordedAt,
        true);
  }
}
