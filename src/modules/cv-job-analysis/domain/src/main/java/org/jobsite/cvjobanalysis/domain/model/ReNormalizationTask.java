package org.jobsite.cvjobanalysis.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/** One profile that must be rebuilt after a taxonomy release (package §11, Q-BC09-P09). */
public record ReNormalizationTask(
    UUID id,
    TaskTargetType targetType,
    UUID targetId,
    TaxonomyVersion taxonomyVersion,
    int attempts) {

  /** The attempts after which a task is no longer retried. */
  public static final int MAX_ATTEMPTS = 5;

  public ReNormalizationTask {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(targetType, "targetType");
    Objects.requireNonNull(targetId, "targetId");
    Objects.requireNonNull(taxonomyVersion, "taxonomyVersion");
    if (attempts < 0) {
      throw new IllegalArgumentException("attempts must be >= 0");
    }
  }

  /** A new task without attempts. */
  public static ReNormalizationTask pending(
      UUID id, TaskTargetType type, UUID targetId, TaxonomyVersion version) {
    return new ReNormalizationTask(id, type, targetId, version, 0);
  }

  /** Rebuilds a stored task with its attempt count. */
  public static ReNormalizationTask restore(
      UUID id, TaskTargetType type, UUID targetId, TaxonomyVersion version, int attempts) {
    return new ReNormalizationTask(id, type, targetId, version, attempts);
  }

  /** True when one more failed attempt exhausts the task (attempts + 1 >= 5). */
  public boolean exhaustedAfterNextFailure() {
    return attempts + 1 >= MAX_ATTEMPTS;
  }
}
