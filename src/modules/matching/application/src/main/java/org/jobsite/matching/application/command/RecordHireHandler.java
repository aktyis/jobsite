package org.jobsite.matching.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchId;
import org.jobsite.matching.domain.model.MatchOutcome;

/** #42: remembers the hire with the score and policy version of the match at that moment. */
public final class RecordHireHandler implements CommandHandler<RecordHire, Void> {

  private final CommandDependencies d;
  private final PurgedSeekerGuard guard;

  public RecordHireHandler(CommandDependencies deps, PurgedSeekerGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
  }

  @Override
  public Class<RecordHire> commandType() {
    return RecordHire.class;
  }

  @Override
  public Result<Void> handle(RecordHire c) {
    if (guard.blocks(c.seeker(), "RecordHire")) {
      return Result.success();
    }
    Optional<Match> match = d.matches().findById(new MatchId(c.seeker(), c.job()));
    Integer score = match.map(m -> m.score().overall()).orElse(null);
    Integer policy = match.map(m -> m.computedWith().policyVersion().value()).orElse(null);
    MatchOutcome outcome =
        d.outcomes()
            .find(c.seeker(), c.job())
            .orElseGet(() -> MatchOutcome.applied(c.seeker(), c.job(), c.applicationId(), null));
    d.outcomes().save(outcome.withHire(c.applicationId(), c.hiredAt(), score, policy));
    return Result.success();
  }
}
