package org.jobsite.applicationtracking.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** The stored copy of the confirmed profile (insert-only, deleted on purge). */
public record ProfileSnapshotBody(
    UUID id,
    ApplicationId applicationId,
    String profileJson,
    long profileRevision,
    Instant capturedAt) {

  public ProfileSnapshotBody {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(applicationId, "applicationId");
    Objects.requireNonNull(profileJson, "profileJson");
    Objects.requireNonNull(capturedAt, "capturedAt");
  }
}
