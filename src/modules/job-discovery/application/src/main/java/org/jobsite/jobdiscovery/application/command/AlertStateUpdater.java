package org.jobsite.jobdiscovery.application.command;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.SeekerAlertState;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchRepository;
import org.jobsite.jobdiscovery.domain.repository.SeekerAlertStateRepository;

/** The shared logic of #9 and #48: update the seeker's alert state and its saved-search copies. */
public final class AlertStateUpdater {

  private final SeekerAlertStateRepository states;
  private final SavedSearchRepository searches;
  private final SeekerGuard guard;
  private final PercolatorSync percolator;

  public AlertStateUpdater(
      SeekerAlertStateRepository states,
      SavedSearchRepository searches,
      SeekerGuard guard,
      PercolatorSync percolator) {
    this.states = Objects.requireNonNull(states, "states");
    this.searches = Objects.requireNonNull(searches, "searches");
    this.guard = Objects.requireNonNull(guard, "guard");
    this.percolator = Objects.requireNonNull(percolator, "percolator");
  }

  /**
   * Applies the event unless the seeker is purged (INV-BC12-15: a Success without a new row) or the
   * event is older than the last applied one (INV-BC12-14). Returns how many saved searches
   * changed.
   */
  public Result<Integer> apply(JobSeekerId seeker, boolean suspended, Instant eventAt) {
    if (guard.lockAndCheckPurged(seeker)) {
      return Result.success(0);
    }
    SeekerAlertState state =
        states.findById(seeker).orElseGet(() -> SeekerAlertState.initial(seeker, Instant.EPOCH));
    boolean changed = state.apply(suspended, eventAt);
    states.save(state);
    if (!changed) {
      return Result.success(0);
    }
    int count = searches.setAlertsSuspendedByOwner(seeker, suspended);
    percolator.setSuspended(seeker, suspended);
    return Result.success(count);
  }
}
