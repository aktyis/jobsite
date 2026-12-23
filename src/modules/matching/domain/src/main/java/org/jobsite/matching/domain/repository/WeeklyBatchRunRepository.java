package org.jobsite.matching.domain.repository;

import java.time.LocalDate;
import java.util.Optional;
import org.jobsite.matching.domain.model.WeeklyBatchRun;

/** Progress of the weekly batch. */
public interface WeeklyBatchRunRepository {

  Optional<WeeklyBatchRun> find(LocalDate week);

  void save(WeeklyBatchRun run);

  /**
   * Claims the week for {@code owner} until {@code until}. False when another owner holds an
   * unexpired claim or the week is complete; the same owner renews. The default (always claimed)
   * suits single-node fakes.
   */
  default boolean tryClaim(
      LocalDate week, String owner, java.time.Instant now, java.time.Instant until) {
    return true;
  }
}
