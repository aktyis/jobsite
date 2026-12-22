package org.jobsite.matching.acceptance.support;

import java.time.LocalDate;
import java.util.Optional;
import org.jobsite.matching.domain.model.WeeklyBatchRun;
import org.jobsite.matching.domain.repository.WeeklyBatchRunRepository;

public final class InMemoryWeeklyBatchRunRepository extends MapStore<LocalDate, WeeklyBatchRun>
    implements WeeklyBatchRunRepository {

  @Override
  public Optional<WeeklyBatchRun> find(LocalDate week) {
    return Optional.ofNullable(rows.get(week));
  }

  @Override
  public void save(WeeklyBatchRun run) {
    rows.put(run.batchWeek(), run);
    countSave();
  }
}
