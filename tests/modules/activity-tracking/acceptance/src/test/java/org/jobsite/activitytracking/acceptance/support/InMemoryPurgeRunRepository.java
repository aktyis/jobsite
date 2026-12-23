package org.jobsite.activitytracking.acceptance.support;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.activitytracking.domain.model.PurgeRun;
import org.jobsite.activitytracking.domain.repository.PurgeRunRepository;

/** In-memory {@link PurgeRunRepository}: upsert by run id, newest first by start time. */
public final class InMemoryPurgeRunRepository implements PurgeRunRepository {

  private final Map<UUID, PurgeRun> rows = new LinkedHashMap<>();

  @Override
  public synchronized void save(PurgeRun run) {
    rows.put(run.runId(), run);
  }

  @Override
  public synchronized Optional<PurgeRun> find(UUID runId) {
    return Optional.ofNullable(rows.get(runId));
  }

  @Override
  public synchronized List<PurgeRun> findRecent(int limit) {
    return new ArrayList<>(rows.values())
        .stream()
            .sorted(Comparator.comparing(PurgeRun::startedAt).reversed())
            .limit(limit)
            .toList();
  }

  public synchronized List<PurgeRun> all() {
    return List.copyOf(rows.values());
  }
}
