package org.jobsite.matching.domain.repository;

import java.time.LocalDate;
import java.util.Optional;
import org.jobsite.matching.domain.model.WeeklyBatchRun;

/** Progress of the weekly batch. */
public interface WeeklyBatchRunRepository {

  Optional<WeeklyBatchRun> find(LocalDate week);

  void save(WeeklyBatchRun run);
}
