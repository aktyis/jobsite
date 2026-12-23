package org.jobsite.jobseekerprofile.domain.model.deletion;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** One received purge acknowledgment (#46). */
public record PurgeAck(
    DeletionContext context, Instant purgedAt, UUID sourceEventId, Instant recordedAt) {

  public PurgeAck {
    Objects.requireNonNull(context, "context");
  }
}
