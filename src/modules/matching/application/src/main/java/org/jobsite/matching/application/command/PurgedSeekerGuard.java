package org.jobsite.matching.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.port.SeekerLock;
import org.jobsite.matching.domain.repository.PurgedSeekerRepository;

/**
 * INV-BC11-36: takes the seeker lock and then asks for the tombstone, so a purge and a late event
 * of the same seeker never interleave. Logs ids only.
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
