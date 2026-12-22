package org.jobsite.cvjobanalysis.acceptance.support;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.domain.model.ReNormalizationTask;
import org.jobsite.cvjobanalysis.domain.model.TaskTargetType;
import org.jobsite.cvjobanalysis.domain.repository.ReNormalizationTaskRepository;

/**
 * In-memory {@link ReNormalizationTaskRepository}. The task objects are kept as the module made
 * them (the fake never builds one); state, attempts and the error code live in side maps. {@code
 * enqueue} is "insert ... on conflict do nothing" on (target type, target id, taxonomy version).
 */
public final class InMemoryReNormalizationTaskRepository
    implements ReNormalizationTaskRepository, Snapshottable {

  /** Side state of one task. */
  public record State(String status, int attempts, String lastError) {}

  private record Image(Map<UUID, ReNormalizationTask> tasks, Map<UUID, State> states) {}

  private Map<UUID, ReNormalizationTask> tasks = new LinkedHashMap<>();
  private Map<UUID, State> states = new HashMap<>();

  private static String key(ReNormalizationTask t) {
    return t.targetType() + "/" + t.targetId() + "/" + t.taxonomyVersion().value();
  }

  @Override
  public int enqueue(List<ReNormalizationTask> toInsert) {
    int inserted = 0;
    for (ReNormalizationTask t : toInsert) {
      boolean exists = tasks.values().stream().anyMatch(o -> key(o).equals(key(t)));
      if (!exists) {
        tasks.put(t.id(), t);
        states.put(t.id(), new State("PENDING", 0, null));
        inserted++;
      }
    }
    return inserted;
  }

  @Override
  public List<ReNormalizationTask> fetchPending(int limit) {
    return tasks.values().stream()
        .filter(t -> states.get(t.id()).status().equals("PENDING"))
        .limit(limit)
        .map(this::withAttempts)
        .toList();
  }

  @Override
  public Optional<ReNormalizationTask> findById(UUID id) {
    return Optional.ofNullable(tasks.get(id)).map(this::withAttempts);
  }

  /** The task as a JDBC-backed repository returns it: rebuilt with the stored attempt count. */
  private ReNormalizationTask withAttempts(ReNormalizationTask t) {
    return ReNormalizationTask.restore(
        t.id(), t.targetType(), t.targetId(), t.taxonomyVersion(), states.get(t.id()).attempts());
  }

  @Override
  public void markDone(UUID id, Instant at) {
    State s = states.get(id);
    states.put(id, new State("DONE", s.attempts(), s.lastError()));
  }

  @Override
  public void markFailed(UUID id, String errorCode, Instant at) {
    State s = states.get(id);
    states.put(id, new State("FAILED", s.attempts() + 1, errorCode));
  }

  @Override
  public void markRetry(UUID id, String errorCode) {
    State s = states.get(id);
    states.put(id, new State("PENDING", s.attempts() + 1, errorCode));
  }

  @Override
  public int deleteForSeeker(JobSeekerId seeker) {
    List<UUID> gone =
        tasks.values().stream()
            .filter(t -> t.targetType() == TaskTargetType.SEEKER)
            .filter(t -> t.targetId().equals(seeker.value()))
            .map(ReNormalizationTask::id)
            .toList();
    gone.forEach(id -> {
      tasks.remove(id);
      states.remove(id);
    });
    return gone.size();
  }

  // -------------------------------------------------------------- read-back for tests

  public List<ReNormalizationTask> all() {
    return new ArrayList<>(tasks.values());
  }

  public List<ReNormalizationTask> forTarget(UUID targetId) {
    return tasks.values().stream().filter(t -> t.targetId().equals(targetId)).toList();
  }

  public State state(UUID taskId) {
    return states.get(taskId);
  }

  public long pendingCount() {
    return states.values().stream().filter(s -> s.status().equals("PENDING")).count();
  }

  @Override
  public Object snapshot() {
    return new Image(new LinkedHashMap<>(tasks), new HashMap<>(states));
  }

  @Override
  public void restore(Object snapshot) {
    Image image = (Image) snapshot;
    tasks = new LinkedHashMap<>(image.tasks());
    states = new HashMap<>(image.states());
  }
}
