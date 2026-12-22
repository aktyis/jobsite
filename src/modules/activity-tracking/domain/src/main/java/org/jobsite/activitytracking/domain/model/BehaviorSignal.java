package org.jobsite.activitytracking.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** A weighted behavior signal about a seeker (package §5.2). */
public record BehaviorSignal(
    JobSeekerId jobSeekerId,
    SignalType signalType,
    JobPostingId jobPostingId,
    double weight,
    Instant occurredAt,
    UUID sourceEventId) {

  public BehaviorSignal {
    Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    Objects.requireNonNull(signalType, "signalType");
    Objects.requireNonNull(occurredAt, "occurredAt");
    Objects.requireNonNull(sourceEventId, "sourceEventId");
    if (!Double.isFinite(weight)) {
      throw new IllegalArgumentException("weight must be finite");
    }
  }
}
