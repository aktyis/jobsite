package org.jobsite.jobposting.acceptance.support;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.domain.repository.EmployerPauseTaskRepository;

/**
 * In-memory {@code employer_pause_task} (SAGA-DC-1, plan S9, Q-BC07-P13): PK {@code (employer_id,
 * job_posting_id)}, {@link #addIfAbsent} = {@code INSERT … ON CONFLICT DO NOTHING}; {@link
 * #lockPending} stands in for {@code FOR UPDATE SKIP LOCKED} (single-threaded here: a PENDING task
 * can always be locked, a DONE or missing one cannot).
 */
public final class InMemoryEmployerPauseTaskRepository implements EmployerPauseTaskRepository {

  private static final class Task {
    final EmployerId employerId;
    final JobPostingId jobPostingId;
    final Instant createdAt;
    String status = "PENDING";
    int attempts;
    Instant doneAt;

    Task(EmployerId employerId, JobPostingId jobPostingId, Instant createdAt) {
      this.employerId = employerId;
      this.jobPostingId = jobPostingId;
      this.createdAt = createdAt;
    }
  }

  private record Key(EmployerId employerId, JobPostingId jobPostingId) {}

  private final Map<Key, Task> tasks = new LinkedHashMap<>();

  @Override
  public synchronized boolean addIfAbsent(
      EmployerId employerId, JobPostingId jobPostingId, Instant createdAt) {
    Key key = new Key(Objects.requireNonNull(employerId), Objects.requireNonNull(jobPostingId));
    if (tasks.containsKey(key)) {
      return false;
    }
    tasks.put(key, new Task(employerId, jobPostingId, Objects.requireNonNull(createdAt)));
    return true;
  }

  @Override
  public synchronized List<JobPostingId> findPending(int limit) {
    List<Task> pending = new ArrayList<>();
    for (Task t : tasks.values()) {
      if (t.status.equals("PENDING")) {
        pending.add(t);
      }
    }
    pending.sort((a, b) -> a.createdAt.compareTo(b.createdAt));
    return pending.stream().limit(limit).map(t -> t.jobPostingId).toList();
  }

  @Override
  public synchronized boolean lockPending(JobPostingId jobPostingId) {
    Task t = find(jobPostingId);
    return t != null && t.status.equals("PENDING");
  }

  @Override
  public synchronized void markDone(JobPostingId jobPostingId, Instant doneAt) {
    Task t = find(jobPostingId);
    if (t != null) {
      t.status = "DONE";
      t.doneAt = Objects.requireNonNull(doneAt);
    }
  }

  @Override
  public synchronized int recordFailure(JobPostingId jobPostingId) {
    Task t = find(jobPostingId);
    if (t == null) {
      return 0;
    }
    t.attempts++;
    return t.attempts;
  }

  private Task find(JobPostingId jobPostingId) {
    for (Task t : tasks.values()) {
      if (t.jobPostingId.equals(jobPostingId)) {
        return t;
      }
    }
    return null;
  }

  // ------------------------------------------------------------------ read-back

  public synchronized int size() {
    return tasks.size();
  }

  public synchronized long pendingCount() {
    return tasks.values().stream().filter(t -> t.status.equals("PENDING")).count();
  }

  /** {@code PENDING}, {@code DONE}, or {@code null} when there is no task for the posting. */
  public synchronized String status(JobPostingId jobPostingId) {
    Task t = find(jobPostingId);
    return t == null ? null : t.status;
  }

  public synchronized int attempts(JobPostingId jobPostingId) {
    Task t = find(jobPostingId);
    if (t == null) {
      throw new AssertionError("no pause task for " + jobPostingId);
    }
    return t.attempts;
  }

  public synchronized Instant doneAt(JobPostingId jobPostingId) {
    Task t = find(jobPostingId);
    return t == null ? null : t.doneAt;
  }

  /** The employer of the task of a posting, or {@code null}. */
  public synchronized EmployerId employerOf(JobPostingId jobPostingId) {
    Task t = find(jobPostingId);
    return t == null ? null : t.employerId;
  }
}
