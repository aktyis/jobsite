package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.TaskType;

/** #6: the newest preferences win; queues a seeker recalculation. */
public final class ApplyJobPreferencesHandler implements CommandHandler<ApplyJobPreferences, Void> {

  private final CommandDependencies d;
  private final PurgedSeekerGuard guard;

  public ApplyJobPreferencesHandler(CommandDependencies deps, PurgedSeekerGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
  }

  @Override
  public Class<ApplyJobPreferences> commandType() {
    return ApplyJobPreferences.class;
  }

  @Override
  public Result<Void> handle(ApplyJobPreferences c) {
    if (guard.blocks(c.id(), "ApplyJobPreferences")) {
      return Result.success();
    }
    Instant now = d.clock().instant();
    SeekerMatchingView view =
        d.seekerViews()
            .findById(c.id())
            .orElseGet(() -> SeekerMatchingView.initial(c.id(), d.defaultVisible(), now));
    if (!view.acceptsPreferenceAt(c.changedAt())) {
      return Result.success();
    }
    d.seekerViews().save(view.withPreference(c.preference(), c.changedAt(), now));
    d.tasks().enqueue(TaskType.SEEKER, c.id().value(), now);
    return Result.success();
  }
}
