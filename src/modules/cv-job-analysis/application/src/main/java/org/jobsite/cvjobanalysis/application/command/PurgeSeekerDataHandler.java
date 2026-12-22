package org.jobsite.cvjobanalysis.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;

/**
 * #8: deletes everything of the seeker and records the tombstone (INV-BC09-18, INV-BC09-27). Never
 * a business failure; the calling subscriber publishes the acknowledgement.
 */
public final class PurgeSeekerDataHandler implements CommandHandler<PurgeSeekerData, Integer> {

  private final CommandDependencies d;

  public PurgeSeekerDataHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<PurgeSeekerData> commandType() {
    return PurgeSeekerData.class;
  }

  @Override
  public Result<Integer> handle(PurgeSeekerData c) {
    d.seekerLock().lock(c.jobSeekerId());
    int deleted =
        d.parsedResumes().deleteAllForSeeker(c.jobSeekerId())
            + d.seekerAnalyses().delete(c.jobSeekerId())
            + d.tasks().deleteForSeeker(c.jobSeekerId());
    d.purged().markPurged(c.jobSeekerId(), d.clock().instant());
    return Result.success(deleted);
  }
}
