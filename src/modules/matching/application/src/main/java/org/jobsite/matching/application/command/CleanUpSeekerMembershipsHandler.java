package org.jobsite.matching.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.Shortlist;
import org.jobsite.matching.domain.model.TalentPool;

/**
 * Removes the seeker from ONE shortlist or talent pool per call (INV-BC11-35); true means more
 * aggregates remain. A private seeker leaves shortlists and pools, a deactivated one only the
 * shortlists (the pool read hides it).
 */
public final class CleanUpSeekerMembershipsHandler
    implements CommandHandler<CleanUpSeekerMemberships, Boolean> {

  private final CommandDependencies d;
  private final PurgedSeekerGuard guard;

  public CleanUpSeekerMembershipsHandler(CommandDependencies deps, PurgedSeekerGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
  }

  @Override
  public Class<CleanUpSeekerMemberships> commandType() {
    return CleanUpSeekerMemberships.class;
  }

  @Override
  public Result<Boolean> handle(CleanUpSeekerMemberships c) {
    if (guard.blocks(c.seeker(), "CleanUpSeekerMemberships")) {
      return Result.success(false);
    }
    Optional<SeekerMatchingView> found = d.seekerViews().findById(c.seeker());
    if (found.isEmpty()) {
      return Result.success(false);
    }
    boolean dropPools = !found.get().visibleToEmployers();
    boolean dropShortlists = dropPools || !found.get().active();
    if (dropShortlists) {
      Optional<Shortlist> shortlist = d.shortlists().findFirstContaining(c.seeker());
      if (shortlist.isPresent()) {
        shortlist.get().dropSeeker(c.seeker());
        d.shortlists().save(shortlist.get());
        return Result.success(remains(c.seeker(), dropPools));
      }
    }
    if (dropPools) {
      Optional<TalentPool> pool = d.talentPools().findFirstContaining(c.seeker());
      if (pool.isPresent()) {
        pool.get().dropSeeker(c.seeker());
        d.talentPools().save(pool.get());
        return Result.success(remains(c.seeker(), true));
      }
    }
    return Result.success(false);
  }

  private boolean remains(JobSeekerId seeker, boolean pools) {
    return d.shortlists().findFirstContaining(seeker).isPresent()
        || (pools && d.talentPools().findFirstContaining(seeker).isPresent());
  }
}
