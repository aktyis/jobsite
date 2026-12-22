package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.MatchOutcome;
import org.jobsite.matching.domain.model.Recommendation;

/** #40: remembers the application and moves the open recommendations of the pair to APPLIED. */
public final class RecordApplicationHandler implements CommandHandler<RecordApplication, Void> {

  private final CommandDependencies d;
  private final PurgedSeekerGuard guard;

  public RecordApplicationHandler(CommandDependencies deps, PurgedSeekerGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
  }

  @Override
  public Class<RecordApplication> commandType() {
    return RecordApplication.class;
  }

  @Override
  public Result<Void> handle(RecordApplication c) {
    if (guard.blocks(c.seeker(), "RecordApplication")) {
      return Result.success();
    }
    MatchOutcome outcome =
        d.outcomes()
            .find(c.seeker(), c.job())
            .map(o -> o.withApplied(c.applicationId(), c.appliedAt()))
            .orElseGet(
                () -> MatchOutcome.applied(c.seeker(), c.job(), c.applicationId(), c.appliedAt()));
    d.outcomes().save(outcome);
    Instant now = d.clock().instant();
    for (Recommendation r : d.recommendations().findOpenByPair(c.seeker(), c.job())) {
      r.markApplied(now);
      d.recommendations().save(r);
    }
    return Result.success();
  }
}
