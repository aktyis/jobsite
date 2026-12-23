package org.jobsite.jobdiscovery.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.port.SeekerLock;
import org.jobsite.jobdiscovery.domain.repository.PurgedSeekerRepository;

/**
 * Rule 8 / INV-BC12-15: every writer takes the seeker lock first and then checks the tombstone, so
 * a command cannot slip in between the purge and its commit.
 */
public final class SeekerGuard {

  private final SeekerLock lock;
  private final PurgedSeekerRepository purged;

  public SeekerGuard(SeekerLock lock, PurgedSeekerRepository purged) {
    this.lock = Objects.requireNonNull(lock, "lock");
    this.purged = Objects.requireNonNull(purged, "purged");
  }

  /** Takes the lock; true when the seeker has been purged (the caller stops). */
  public boolean lockAndCheckPurged(JobSeekerId seeker) {
    lock.lock(seeker);
    return purged.isPurged(seeker);
  }

  /** Takes the lock; NOT_FOUND when the seeker has been purged. */
  public Result<Void> enter(JobSeekerId seeker) {
    return lockAndCheckPurged(seeker)
        ? Result.failure(JobDiscoveryErrors.notFound())
        : Result.success();
  }
}
