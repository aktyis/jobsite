package org.jobsite.activitytracking.domain.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.activitytracking.domain.model.PurgeRun;

/** The purge-run log (never purged itself). */
public interface PurgeRunRepository {

  /** Inserts or replaces the run by its id. */
  void save(PurgeRun run);

  Optional<PurgeRun> find(UUID runId);

  /** The most recent runs, newest start first. */
  List<PurgeRun> findRecent(int limit);
}
