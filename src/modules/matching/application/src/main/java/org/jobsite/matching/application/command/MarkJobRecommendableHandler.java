package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.TaskType;

/** #22: an idempotent upsert; queues the candidate recalculation and the shortlist view. */
public final class MarkJobRecommendableHandler
    implements CommandHandler<MarkJobRecommendable, Void> {

  private final CommandDependencies d;

  public MarkJobRecommendableHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<MarkJobRecommendable> commandType() {
    return MarkJobRecommendable.class;
  }

  @Override
  public Result<Void> handle(MarkJobRecommendable c) {
    Instant now = d.clock().instant();
    JobMatchingView view =
        d.jobViews().findById(c.id()).orElseGet(() -> JobMatchingView.unpublished(c.id(), now));
    JobMatchingView updated = view.published(c.employerId(), now);
    d.jobViews().save(updated);
    if (updated.recommendable()) {
      d.tasks().enqueue(TaskType.JOB, c.id().value(), now);
    }
    if (updated.employerId() != null) {
      d.tasks().enqueue(TaskType.SHORTLIST_VIEW, c.id().value(), now);
    }
    return Result.success();
  }
}
