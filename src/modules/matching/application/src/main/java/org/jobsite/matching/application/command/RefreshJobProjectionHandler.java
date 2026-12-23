package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.TaskType;
import org.jobsite.matching.domain.port.JobProfileSnapshot;

/** #13: fetches the profile of the job from BC-09 and queues a candidate recalculation. */
public final class RefreshJobProjectionHandler
    implements CommandHandler<RefreshJobProjection, Void> {

  private final CommandDependencies d;

  public RefreshJobProjectionHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<RefreshJobProjection> commandType() {
    return RefreshJobProjection.class;
  }

  @Override
  public Result<Void> handle(RefreshJobProjection c) {
    Instant now = d.clock().instant();
    JobMatchingView view =
        d.jobViews().findById(c.id()).orElseGet(() -> JobMatchingView.unpublished(c.id(), now));
    if (view.profile() != null && view.profileVersion() >= c.profileVersion()) {
      return Result.success();
    }
    Result<Optional<JobProfileSnapshot>> source = d.profileSource().jobProfile(c.id());
    if (!source.isSuccess()) {
      return Result.failure(source.error());
    }
    if (source.value().isEmpty()) {
      return Result.success();
    }
    JobProfileSnapshot snapshot = source.value().get();
    if (view.profile() != null && view.profileVersion() >= snapshot.profileVersion()) {
      return Result.success();
    }
    JobMatchingView updated =
        view.withProfile(snapshot.profile(), snapshot.profileVersion(), snapshot.employerId(), now);
    d.jobViews().save(updated);
    if (updated.recommendable()) {
      d.tasks().enqueue(TaskType.JOB, c.id().value(), now);
    }
    return Result.success();
  }
}
