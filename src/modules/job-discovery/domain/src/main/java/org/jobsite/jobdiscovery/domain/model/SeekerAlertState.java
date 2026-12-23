package org.jobsite.jobdiscovery.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Whether a seeker's alerts are suspended (package 5.4); the source of truth for the copies on the
 * saved searches. An event older than the last applied one is ignored (INV-BC12-14).
 */
public final class SeekerAlertState extends AggregateRoot<JobSeekerId> {

  private boolean suspended;
  private Instant changedAt;

  private SeekerAlertState(JobSeekerId seeker, long version, boolean suspended, Instant changedAt) {
    super(seeker, version);
    this.suspended = suspended;
    this.changedAt = Objects.requireNonNull(changedAt, "changedAt");
  }

  /** A fresh state (not suspended) as of {@code at}. */
  public static SeekerAlertState initial(JobSeekerId seeker, Instant at) {
    return new SeekerAlertState(seeker, 0L, false, at);
  }

  /** Rehydrates a stored state. */
  public static SeekerAlertState rehydrate(
      JobSeekerId seeker, long version, boolean suspended, Instant changedAt) {
    return new SeekerAlertState(seeker, version, suspended, changedAt);
  }

  /**
   * Applies an event. Returns true when the suspended flag changed. An event older than the last
   * applied one is ignored; a newer one with the same value only moves the guard time.
   */
  public boolean apply(boolean newSuspended, Instant eventAt) {
    if (eventAt.isBefore(changedAt)) {
      return false;
    }
    changedAt = eventAt;
    boolean changed = suspended != newSuspended;
    suspended = newSuspended;
    return changed;
  }

  public JobSeekerId jobSeekerId() {
    return id();
  }

  public boolean suspended() {
    return suspended;
  }

  public Instant changedAt() {
    return changedAt;
  }
}
