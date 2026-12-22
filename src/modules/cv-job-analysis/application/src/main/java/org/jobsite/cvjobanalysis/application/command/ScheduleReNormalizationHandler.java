package org.jobsite.cvjobanalysis.application.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.domain.model.ReNormalizationTask;
import org.jobsite.cvjobanalysis.domain.model.TaskTargetType;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyCodeRef;
import org.jobsite.cvjobanalysis.domain.policy.ReNormalizationPolicy;

/** #36: one task per profile that uses a changed or retired code (never for ADDED alone). */
public final class ScheduleReNormalizationHandler
    implements CommandHandler<ScheduleReNormalization, Integer> {

  private final CommandDependencies d;
  private final ReNormalizationPolicy policy = new ReNormalizationPolicy();

  public ScheduleReNormalizationHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<ScheduleReNormalization> commandType() {
    return ScheduleReNormalization.class;
  }

  @Override
  public Result<Integer> handle(ScheduleReNormalization c) {
    Set<TaxonomyCodeRef> codes = policy.affectedCodes(c.changes());
    if (codes.isEmpty()) {
      return Result.success(0);
    }
    List<ReNormalizationTask> tasks = new ArrayList<>();
    d.seekerAnalyses()
        .findUsingAnyCode(codes)
        .forEach(id ->
            tasks.add(
                ReNormalizationTask.pending(
                    d.ids().newUuid(), TaskTargetType.SEEKER, id.value(), c.changes().version())));
    d.jobAnalyses()
        .findUsingAnyCode(codes)
        .forEach(id ->
            tasks.add(
                ReNormalizationTask.pending(
                    d.ids().newUuid(), TaskTargetType.JOB, id.value(), c.changes().version())));
    if (tasks.isEmpty()) {
      return Result.success(0);
    }
    return Result.success(d.tasks().enqueue(tasks));
  }
}
