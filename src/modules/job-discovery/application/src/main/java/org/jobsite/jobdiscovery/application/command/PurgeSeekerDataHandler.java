package org.jobsite.jobdiscovery.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.port.SavedSearchQueryIndex;
import org.jobsite.jobdiscovery.domain.port.SeekerLock;
import org.jobsite.jobdiscovery.domain.repository.InterestedListRepository;
import org.jobsite.jobdiscovery.domain.repository.PurgedSeekerRepository;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchMatchRepository;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchRepository;
import org.jobsite.jobdiscovery.domain.repository.SeekerAlertStateRepository;

/**
 * #8 (INV-BC12-12): deletes everything of one seeker and writes the tombstone. The percolator
 * documents are deleted inside the transaction and before the caller publishes the acknowledgement;
 * if that fails the whole purge fails UNAVAILABLE and is retried (Q-BC12-P07).
 */
public final class PurgeSeekerDataHandler implements CommandHandler<PurgeSeekerData, Void> {

  private final InterestedListRepository lists;
  private final SavedSearchRepository searches;
  private final SavedSearchMatchRepository matches;
  private final SeekerAlertStateRepository alertStates;
  private final PurgedSeekerRepository purged;
  private final SavedSearchQueryIndex percolator;
  private final SeekerLock lock;
  private final Clock clock;

  public PurgeSeekerDataHandler(
      InterestedListRepository lists,
      SavedSearchRepository searches,
      SavedSearchMatchRepository matches,
      SeekerAlertStateRepository alertStates,
      PurgedSeekerRepository purged,
      SavedSearchQueryIndex percolator,
      SeekerLock lock,
      Clock clock) {
    this.lists = Objects.requireNonNull(lists, "lists");
    this.searches = Objects.requireNonNull(searches, "searches");
    this.matches = Objects.requireNonNull(matches, "matches");
    this.alertStates = Objects.requireNonNull(alertStates, "alertStates");
    this.purged = Objects.requireNonNull(purged, "purged");
    this.percolator = Objects.requireNonNull(percolator, "percolator");
    this.lock = Objects.requireNonNull(lock, "lock");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<PurgeSeekerData> commandType() {
    return PurgeSeekerData.class;
  }

  @Override
  public Result<Void> handle(PurgeSeekerData c) {
    JobSeekerId seeker = c.seeker();
    lock.lock(seeker);
    // A tombstoned seeker, or one without saved searches, has nothing in the index: never touch
    // it, so an account deletion does not depend on OpenSearch for such a seeker (R-SAGA-2).
    boolean indexNeeded = !purged.isPurged(seeker) && searches.existsByOwner(seeker);
    lists.deleteBySeeker(seeker);
    matches.deleteBySeeker(seeker);
    searches.deleteByOwner(seeker);
    alertStates.deleteBySeeker(seeker);
    purged.markPurged(seeker, clock.instant());
    if (indexNeeded) {
      // Last step: a failing index call leaves nothing to undo (the kernel rolls everything back).
      try {
        percolator.deleteByOwner(seeker);
      } catch (RuntimeException e) {
        return Result.failure(JobDiscoveryErrors.indexUnavailable());
      }
      // a concurrent command's deferred write may recreate a document after this commit
      percolator.deleteByOwnerAfterCommit(seeker);
    }
    return Result.success();
  }
}
