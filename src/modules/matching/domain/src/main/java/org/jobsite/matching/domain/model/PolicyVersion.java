package org.jobsite.matching.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.AdminId;

/** One immutable version of the platform matching policy (package 5.1). */
public record PolicyVersion(
    PolicyVersionNumber number,
    MatchingWeights weights,
    MatchThreshold threshold,
    ShortlistSize shortlistSize,
    PolicyStatus status,
    AdminId changedBy,
    Instant changedAt,
    String reason,
    PolicyVersionNumber rolledBackFrom)
    implements ValueObject {

  public PolicyVersion {
    Objects.requireNonNull(number, "number");
    Objects.requireNonNull(weights, "weights");
    Objects.requireNonNull(threshold, "threshold");
    Objects.requireNonNull(shortlistSize, "shortlistSize");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(changedAt, "changedAt");
    Objects.requireNonNull(reason, "reason");
  }

  PolicyVersion superseded() {
    return new PolicyVersion(
        number,
        weights,
        threshold,
        shortlistSize,
        PolicyStatus.SUPERSEDED,
        changedBy,
        changedAt,
        reason,
        rolledBackFrom);
  }
}
