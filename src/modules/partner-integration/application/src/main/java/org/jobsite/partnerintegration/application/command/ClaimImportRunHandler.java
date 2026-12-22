package org.jobsite.partnerintegration.application.command;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.partnerintegration.domain.model.ClaimedImportRun;
import org.jobsite.partnerintegration.domain.repository.ImportRunRepository;

/** Claims the next run (SAGA-PI-1 reclaim first); a reclaim logs one WARN with IDs only. */
public final class ClaimImportRunHandler
    implements CommandHandler<ClaimImportRunCommand, Optional<ClaimedImportRun>> {

  private static final System.Logger LOG = System.getLogger(ClaimImportRunHandler.class.getName());

  private final ImportRunRepository runs;
  private final Clock clock;
  private final Duration stuckAfter;

  public ClaimImportRunHandler(ImportRunRepository runs, Clock clock, Duration stuckAfter) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.stuckAfter = Objects.requireNonNull(stuckAfter, "stuckAfter");
  }

  @Override
  public Class<ClaimImportRunCommand> commandType() {
    return ClaimImportRunCommand.class;
  }

  @Override
  public Result<Optional<ClaimedImportRun>> handle(ClaimImportRunCommand c) {
    Optional<ClaimedImportRun> claimed = runs.claimNext(clock.instant(), stuckAfter);
    claimed
        .filter(ClaimedImportRun::reclaimed)
        .ifPresent(r ->
            LOG.log(
                System.Logger.Level.WARNING,
                "partner import run reclaimed runId=" + r.id() + " partnerId=" + r.partnerId()));
    return Result.success(claimed);
  }
}
