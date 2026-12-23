package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.TaskType;

/** #9: the matches are withdrawn and the shortlists cleaned up in the background. */
public final class DeactivateSeekerHandler implements CommandHandler<DeactivateSeeker, Void> {

  private final CommandDependencies d;
  private final PurgedSeekerGuard guard;

  public DeactivateSeekerHandler(CommandDependencies deps, PurgedSeekerGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
  }

  @Override
  public Class<DeactivateSeeker> commandType() {
    return DeactivateSeeker.class;
  }

  @Override
  public Result<Void> handle(DeactivateSeeker c) {
    if (guard.blocks(c.id(), "DeactivateSeeker")) {
      return Result.success();
    }
    Instant now = d.clock().instant();
    Optional<SeekerMatchingView> existing = d.seekerViews().findById(c.id());
    SeekerMatchingView view =
        existing.orElseGet(() -> SeekerMatchingView.initial(c.id(), d.defaultVisible(), now));
    if (existing.isPresent() && !view.active()) {
      return Result.success();
    }
    d.seekerViews().save(view.withActive(false, now));
    d.tasks().enqueue(TaskType.SEEKER, c.id().value(), now);
    d.tasks().enqueue(TaskType.SEEKER_CLEANUP, c.id().value(), now);
    return Result.success();
  }
}
