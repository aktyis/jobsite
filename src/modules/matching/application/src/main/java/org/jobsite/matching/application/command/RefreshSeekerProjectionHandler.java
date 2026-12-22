package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.TaskType;
import org.jobsite.matching.domain.port.SeekerProfileSnapshot;

/** #12: fetches the profile of the seeker from BC-09 and queues a recalculation. */
public final class RefreshSeekerProjectionHandler
    implements CommandHandler<RefreshSeekerProjection, Void> {

  private final CommandDependencies d;
  private final PurgedSeekerGuard guard;

  public RefreshSeekerProjectionHandler(CommandDependencies deps, PurgedSeekerGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
  }

  @Override
  public Class<RefreshSeekerProjection> commandType() {
    return RefreshSeekerProjection.class;
  }

  @Override
  public Result<Void> handle(RefreshSeekerProjection c) {
    if (guard.blocks(c.id(), "RefreshSeekerProjection")) {
      return Result.success();
    }
    Optional<SeekerMatchingView> existing = d.seekerViews().findById(c.id());
    if (existing.isPresent() && !existing.get().isNewerProfile(c.profileVersion())) {
      return Result.success();
    }
    Result<Optional<SeekerProfileSnapshot>> source = d.profileSource().seekerProfile(c.id());
    if (!source.isSuccess()) {
      return Result.failure(source.error());
    }
    if (source.value().isEmpty()) {
      return Result.success();
    }
    SeekerProfileSnapshot snapshot = source.value().get();
    Instant now = d.clock().instant();
    SeekerMatchingView view =
        existing.orElseGet(() -> SeekerMatchingView.initial(c.id(), d.defaultVisible(), now));
    if (!view.isNewerProfile(snapshot.profileVersion())) {
      return Result.success();
    }
    d.seekerViews().save(view.withProfile(snapshot.profile(), snapshot.profileVersion(), now));
    d.tasks().enqueue(TaskType.SEEKER, c.id().value(), now);
    return Result.success();
  }
}
