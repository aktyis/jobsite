package org.jobsite.activitytracking.application.query;

import java.util.Map;
import java.util.TreeMap;
import org.jobsite.activitytracking.contracts.api.PurgeRunView;
import org.jobsite.activitytracking.domain.model.PurgeRun;

/** The one mapping from a stored {@link PurgeRun} to its published view. */
public final class PurgeRunViews {

  private PurgeRunViews() {}

  /** Only types with a non-zero count appear in {@code deletedCounts}. */
  public static PurgeRunView of(PurgeRun run) {
    Map<String, Long> counts = new TreeMap<>();
    run.deletedCounts()
        .forEach((type, n) -> {
          if (n != 0L) {
            counts.put(type.name(), n);
          }
        });
    return new PurgeRunView(
        run.runId(),
        run.startedAt(),
        run.finishedAt(),
        run.status().name(),
        Map.copyOf(counts),
        run.totalDeleted());
  }
}
