package org.jobsite.matching.acceptance.support;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.matching.domain.model.RecalculationTask;
import org.jobsite.matching.domain.model.TaskStatus;
import org.jobsite.matching.domain.model.TaskType;
import org.jobsite.matching.domain.repository.RecalculationTaskRepository;

/**
 * The task queue (seam TS-8): {@code enqueue} is the debounce ({@code uq_task_pending}: a PENDING
 * row of the same type and target makes it a no-op, returns false); {@code claimNext} takes the
 * lowest id that is PENDING and due, or RUNNING with an expired lease, and makes it RUNNING until
 * {@code now + lease}; {@code markRetry} adds 1 to the attempts and makes it PENDING again; {@code
 * markFailed} adds 1 and makes it FAILED; {@code deleteForTarget} removes every row (any status)
 * with that target.
 */
public final class InMemoryRecalculationTaskRepository
    implements RecalculationTaskRepository, Snapshottable {

  private List<RecalculationTask> rows = new ArrayList<>();
  private long nextId = 1;

  public List<RecalculationTask> all() {
    return List.copyOf(rows);
  }

  public List<RecalculationTask> pending(TaskType type) {
    return rows.stream().filter(t -> t.type() == type && t.status() == TaskStatus.PENDING).toList();
  }

  public List<RecalculationTask> pendingFor(TaskType type, UUID target) {
    return pending(type).stream().filter(t -> Objects.equals(t.targetId(), target)).toList();
  }

  public List<RecalculationTask> forTarget(UUID target) {
    return rows.stream().filter(t -> Objects.equals(t.targetId(), target)).toList();
  }

  public long count(TaskType type, TaskStatus status) {
    return rows.stream().filter(t -> t.type() == type && t.status() == status).count();
  }

  @Override
  public boolean enqueue(TaskType type, UUID target, Instant now) {
    boolean duplicate =
        rows.stream()
            .anyMatch(t ->
                t.type() == type
                    && t.status() == TaskStatus.PENDING
                    && Objects.equals(t.targetId(), target));
    if (duplicate) {
      return false;
    }
    rows.add(
        new RecalculationTask(nextId++, type, target, TaskStatus.PENDING, 0, now, now, null, null));
    return true;
  }

  @Override
  public Optional<RecalculationTask> claimNext(Instant now, Duration lease) {
    for (int i = 0; i < rows.size(); i++) {
      RecalculationTask t = rows.get(i);
      boolean due = t.status() == TaskStatus.PENDING && !t.availableAt().isAfter(now);
      boolean expired =
          t.status() == TaskStatus.RUNNING
              && t.claimedUntil() != null
              && t.claimedUntil().isBefore(now);
      if (due || expired) {
        RecalculationTask claimed =
            new RecalculationTask(
                t.id(),
                t.type(),
                t.targetId(),
                TaskStatus.RUNNING,
                t.attempts(),
                t.availableAt(),
                t.createdAt(),
                t.lastError(),
                now.plus(lease));
        rows.set(i, claimed);
        return Optional.of(claimed);
      }
    }
    return Optional.empty();
  }

  private void replace(long id, java.util.function.UnaryOperator<RecalculationTask> f) {
    for (int i = 0; i < rows.size(); i++) {
      if (rows.get(i).id() == id) {
        rows.set(i, f.apply(rows.get(i)));
        return;
      }
    }
  }

  @Override
  public void markDone(long id) {
    replace(
        id,
        t ->
            new RecalculationTask(
                t.id(),
                t.type(),
                t.targetId(),
                TaskStatus.DONE,
                t.attempts(),
                t.availableAt(),
                t.createdAt(),
                t.lastError(),
                null));
  }

  @Override
  public void markRetry(long id, String errorCode, Instant availableAt) {
    replace(
        id,
        t ->
            new RecalculationTask(
                t.id(),
                t.type(),
                t.targetId(),
                TaskStatus.PENDING,
                t.attempts() + 1,
                availableAt,
                t.createdAt(),
                errorCode,
                null));
  }

  @Override
  public void markFailed(long id, String errorCode) {
    replace(
        id,
        t ->
            new RecalculationTask(
                t.id(),
                t.type(),
                t.targetId(),
                TaskStatus.FAILED,
                t.attempts() + 1,
                t.availableAt(),
                t.createdAt(),
                errorCode,
                null));
  }

  @Override
  public int deleteForTarget(UUID target) {
    int before = rows.size();
    rows.removeIf(t -> Objects.equals(t.targetId(), target));
    return before - rows.size();
  }

  @Override
  public Object snapshot() {
    return List.of(new ArrayList<>(rows), nextId);
  }

  @Override
  @SuppressWarnings("unchecked") // made by snapshot()
  public void restore(Object snapshot) {
    List<Object> parts = (List<Object>) snapshot;
    rows = new ArrayList<>((List<RecalculationTask>) parts.get(0));
    nextId = (Long) parts.get(1);
  }
}
