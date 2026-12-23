package org.jobsite.applicationtracking.application.command;

import java.util.Objects;
import org.jobsite.applicationtracking.domain.port.SeekerLock;
import org.jobsite.applicationtracking.domain.repository.PurgedSeekerRepository;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * INV-BC13-17: takes the seeker lock and then asks for the tombstone, so a purge on another node
 * and a late seeker command never interleave. Logs ids only.
 */
public final class PurgedSeekerGuard {

  private static final System.Logger LOG = System.getLogger(PurgedSeekerGuard.class.getName());

  private final SeekerLock lock;
  private final PurgedSeekerRepository purged;

  public PurgedSeekerGuard(SeekerLock lock, PurgedSeekerRepository purged) {
    this.lock = Objects.requireNonNull(lock, "lock");
    this.purged = Objects.requireNonNull(purged, "purged");
  }

  /** Locks the seeker; true when the seeker was purged and the caller must do nothing. */
  public boolean blocks(JobSeekerId seeker, String operation) {
    lock.lock(seeker);
    boolean blocked = purged.isPurged(seeker);
    if (blocked) {
      LOG.log(
          System.Logger.Level.DEBUG,
          "purged seeker, nothing done: operation=" + operation + " jobSeekerId=" + seeker.value());
    }
    return blocked;
  }
}
