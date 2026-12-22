package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.TaskType;

/** #48: restores the withdrawn matches by a seeker recalculation. */
public final class ReactivateSeekerHandler implements CommandHandler<ReactivateSeeker, Void> {

  private final CommandDependencies d;
  private final PurgedSeekerGuard guard;

  public ReactivateSeekerHandler(CommandDependencies deps, PurgedSeekerGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
  }

  @Override
  public Class<ReactivateSeeker> commandType() {
    return ReactivateSeeker.class;
  }

  @Override
  public Result<Void> handle(ReactivateSeeker c) {
    if (guard.blocks(c.id(), "ReactivateSeeker")) {
      return Result.success();
    }
    Optional<SeekerMatchingView> existing = d.seekerViews().findById(c.id());
    if (existing.isEmpty() || existing.get().active()) {
      return Result.success();
    }
    Instant now = d.clock().instant();
    d.seekerViews().save(existing.get().withActive(true, now));
    d.tasks().enqueue(TaskType.SEEKER, c.id().value(), now);
    return Result.success();
  }
}
