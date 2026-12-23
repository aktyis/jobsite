package org.jobsite.matching.application.command;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchState;

/** Withdraws one chunk of the live matches of a job (the worker repeats until none is left). */
public final class WithdrawMatchesForJobHandler
    implements CommandHandler<WithdrawMatchesForJob, Integer> {

  private final CommandDependencies d;

  public WithdrawMatchesForJobHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<WithdrawMatchesForJob> commandType() {
    return WithdrawMatchesForJob.class;
  }

  @Override
  public Result<Integer> handle(WithdrawMatchesForJob c) {
    List<Match> live =
        d.matches().findByJob(c.id()).stream()
            .filter(m -> m.state() != MatchState.WITHDRAWN)
            .limit(d.chunkSize())
            .toList();
    live.forEach(Match::withdraw);
    if (!live.isEmpty()) {
      d.matches().saveAll(live);
    }
    return Result.success(live.size());
  }
}
