package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchState;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.TaskType;

/** #7: PRIVATE queues the membership cleanup, PUBLIC queues a shortlist refresh per match. */
public final class ChangeSeekerVisibilityHandler
    implements CommandHandler<ChangeSeekerVisibility, Void> {

  private final CommandDependencies d;
  private final PurgedSeekerGuard guard;

  public ChangeSeekerVisibilityHandler(CommandDependencies deps, PurgedSeekerGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
  }

  @Override
  public Class<ChangeSeekerVisibility> commandType() {
    return ChangeSeekerVisibility.class;
  }

  @Override
  public Result<Void> handle(ChangeSeekerVisibility c) {
    if (guard.blocks(c.id(), "ChangeSeekerVisibility")) {
      return Result.success();
    }
    Instant now = d.clock().instant();
    Optional<SeekerMatchingView> existing = d.seekerViews().findById(c.id());
    SeekerMatchingView view =
        existing.orElseGet(() -> SeekerMatchingView.initial(c.id(), d.defaultVisible(), now));
    if (existing.isPresent() && view.visibleToEmployers() == c.visible()) {
      return Result.success();
    }
    boolean changed = view.visibleToEmployers() != c.visible();
    d.seekerViews().save(view.withVisible(c.visible(), now));
    if (!changed) {
      return Result.success();
    }
    if (c.visible()) {
      for (Match m : d.matches().findBySeeker(c.id())) {
        if (m.state() == MatchState.ABOVE_THRESHOLD && m.employerId() != null) {
          d.tasks().enqueue(TaskType.SHORTLIST, m.id().jobPostingId().value(), now);
        }
      }
    } else {
      d.tasks().enqueue(TaskType.SEEKER_CLEANUP, c.id().value(), now);
    }
    return Result.success();
  }
}
