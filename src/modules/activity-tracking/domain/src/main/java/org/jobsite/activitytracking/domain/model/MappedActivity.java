package org.jobsite.activitytracking.domain.model;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * What {@code ActivityMapping} makes of one source event (package §5.4): the activity's shape
 * without identity or times, and the signal it may give rise to ({@code null} = none).
 */
public record MappedActivity(
    ActivityActorType actorType,
    UUID actorId,
    String guestSessionId,
    UUID subjectSeekerId,
    ActivityType activityType,
    TargetRef target,
    Map<String, String> details,
    SignalCandidate signal) {

  public MappedActivity {
    Objects.requireNonNull(actorType, "actorType");
    Objects.requireNonNull(activityType, "activityType");
    details = Map.copyOf(details == null ? Map.of() : details);
  }

  /** The signal candidate, if any. */
  public Optional<SignalCandidate> candidate() {
    return Optional.ofNullable(signal);
  }

  /** The seeker who acted, or {@code null} when the actor is not a seeker. */
  public UUID actorSeeker() {
    return actorType == ActivityActorType.SEEKER ? actorId : null;
  }
}
