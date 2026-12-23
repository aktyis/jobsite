package org.jobsite.matching.domain.repository;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.matching.domain.model.RecalculationTask;
import org.jobsite.matching.domain.model.TaskType;

/** The background work queue. */
public interface RecalculationTaskRepository {

  /** Debounced: false if a PENDING row of the same type and target already exists. */
  boolean enqueue(TaskType type, UUID target, Instant now);

  /** Claims a due PENDING task, or a RUNNING one whose lease expired, for {@code lease}. */
  Optional<RecalculationTask> claimNext(Instant now, Duration lease);

  void markDone(long id);

  void markRetry(long id, String errorCode, Instant availableAt);

  void markFailed(long id, String errorCode);

  /** Removes the rows of every status of the target (purge). */
  int deleteForTarget(UUID target);
}
