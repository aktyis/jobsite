package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.TaskType;

/** #25, #26, #27, #28: the matches of the job are withdrawn in the background. */
public final class MarkJobNotRecommendableHandler
    implements CommandHandler<MarkJobNotRecommendable, Void> {

  private final CommandDependencies d;

  public MarkJobNotRecommendableHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<MarkJobNotRecommendable> commandType() {
    return MarkJobNotRecommendable.class;
  }

  @Override
  public Result<Void> handle(MarkJobNotRecommendable c) {
    Instant now = d.clock().instant();
    JobMatchingView view =
        d.jobViews().findById(c.id()).orElseGet(() -> JobMatchingView.unpublished(c.id(), now));
    boolean archive = c.cause() == NotRecommendableCause.ARCHIVED;
    d.jobViews().save(view.notRecommendable(archive, now));
    d.tasks().enqueue(TaskType.JOB_WITHDRAW, c.id().value(), now);
    if (archive && view.employerId() != null) {
      d.tasks().enqueue(TaskType.SHORTLIST_VIEW, c.id().value(), now);
    }
    return Result.success();
  }
}
