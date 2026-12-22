package org.jobsite.jobposting.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** One immutable status change (INV-BC07-07); {@code from} is null on creation. */
public record StatusHistoryEntry(
    int sequence,
    JobPostingStatus from,
    JobPostingStatus to,
    Instant at,
    StatusActorType actor,
    UUID actorId,
    String reason,
    String moderatorNote) {
  public StatusHistoryEntry {
    Objects.requireNonNull(to, "to");
    Objects.requireNonNull(at, "at");
    Objects.requireNonNull(actor, "actor");
  }
}
