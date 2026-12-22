package org.jobsite.matching.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.Shortlist;
import org.jobsite.matching.domain.model.TalentPool;

/**
 * #8 (INV-BC11-30, named exception G-XQ-19): deletes everything of one seeker and records the
 * tombstone. Never a business failure; the calling subscriber publishes the acknowledgement (R10).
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
    JobSeekerId seeker = c.seeker();
    d.seekerLock().lock(seeker);
    int deleted = 0;
    for (Shortlist shortlist : d.shortlists().findContaining(seeker)) {
      shortlist.forgetSeeker(seeker);
      d.shortlists().save(shortlist);
      deleted++;
    }
    for (TalentPool pool : d.talentPools().findContaining(seeker)) {
      pool.dropSeeker(seeker);
      d.talentPools().save(pool);
      deleted++;
    }
    deleted += d.matches().deleteBySeeker(seeker);
    deleted += d.recommendations().deleteBySeeker(seeker);
    deleted += d.behavior().deleteBySeeker(seeker);
    deleted += d.outcomes().deleteBySeeker(seeker);
    deleted += d.seekerViews().delete(seeker);
    deleted += d.tasks().deleteForTarget(seeker.value());
    deleted += d.inboxPurger().deleteSeekerPayloadsOf(seeker);
    d.purged().markPurged(seeker, d.clock().instant());
    return Result.success(deleted);
  }
}
