package org.jobsite.applicationtracking.application.command;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.applicationtracking.domain.model.ApplicantVisibility;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * The shared rule of #9 and #48: seeker lock, tombstone (a purged seeker is a no-op, INV-BC13-17),
 * then a state-based upsert that ignores an event that is not strictly newer than the stored row.
 */
final class VisibilityChange {

  private final CommandDependencies d;
  private final PurgedSeekerGuard guard;
  private final boolean hidden;

  VisibilityChange(CommandDependencies deps, PurgedSeekerGuard guard, boolean hidden) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
    this.hidden = hidden;
  }

  Result<Void> apply(JobSeekerId seeker, Instant eventAt, String operation) {
    if (guard.blocks(seeker, operation)) {
      return Result.success();
    }
    Optional<ApplicantVisibility> current = d.visibility().find(seeker);
    if (current.isPresent() && !current.get().accepts(eventAt)) {
      return Result.success();
    }
    d.visibility().save(new ApplicantVisibility(seeker, hidden, eventAt));
    return Result.success();
  }
}
