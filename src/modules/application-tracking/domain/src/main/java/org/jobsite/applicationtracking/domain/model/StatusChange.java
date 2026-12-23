package org.jobsite.applicationtracking.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** One entry of the append-only status history; sequence 1 is the submission. */
public record StatusChange(
    int sequence,
    ApplicationStatus from,
    ApplicationStatus to,
    StatusActorType actorType,
    UserAccountId actorUserAccountId,
    ClosureReason closureReason,
    Instant at) {

  public StatusChange {
    if (sequence < 1) {
      throw new IllegalArgumentException("sequence must be >= 1, was " + sequence);
    }
    Objects.requireNonNull(to, "to");
    Objects.requireNonNull(actorType, "actorType");
    Objects.requireNonNull(at, "at");
  }

  /** The same entry without the applicant's user id (purge); other actors are kept. */
  StatusChange withoutApplicant() {
    if (actorType != StatusActorType.APPLICANT) {
      return this;
    }
    return new StatusChange(sequence, from, to, actorType, null, closureReason, at);
  }
}
