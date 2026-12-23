package org.jobsite.jobdiscovery.application.command;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobdiscovery.contracts.events.SavedSearchMatched;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobdiscovery.domain.model.SavedSearch;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.port.JobListingIndex;
import org.jobsite.jobdiscovery.domain.port.SavedSearchQueryIndex;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchMatchRepository;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchRepository;
import org.jobsite.jobdiscovery.domain.repository.SeekerAlertStateRepository;
import org.jobsite.jobdiscovery.domain.service.SavedSearchMatcher;

/**
 * Emits {@code SavedSearchMatched} (#33) for the saved searches a newly published job matches
 * (INV-BC12-10). The percolator only pre-filters; PostgreSQL decides: alerts on, not suspended, the
 * seeker not purged, and the pair not alerted before. At most {@code maxAlertsPerJob} alerts.
 */
public final class MatchSavedSearchesHandler
    implements CommandHandler<MatchSavedSearches, Integer> {

  private static final System.Logger LOG =
      System.getLogger(MatchSavedSearchesHandler.class.getName());

  /**
   * At most this many candidates per allowed alert are locked and read (bounds the transaction).
   */
  static final int SCAN_FACTOR = 2;

  private final JobListingIndex listings;
  private final SavedSearchQueryIndex percolator;
  private final SavedSearchRepository searches;
  private final SeekerAlertStateRepository alertStates;
  private final SavedSearchMatchRepository matches;
  private final SeekerGuard guard;
  private final SavedSearchMatcher matcher;
  private final EventPublisher publisher;
  private final Clock clock;
  private final int maxAlertsPerJob;

  public MatchSavedSearchesHandler(
      JobListingIndex listings,
      SavedSearchQueryIndex percolator,
      SavedSearchRepository searches,
      SeekerAlertStateRepository alertStates,
      SavedSearchMatchRepository matches,
      SeekerGuard guard,
      SavedSearchMatcher matcher,
      EventPublisher publisher,
      Clock clock,
      int maxAlertsPerJob) {
    this.listings = Objects.requireNonNull(listings, "listings");
    this.percolator = Objects.requireNonNull(percolator, "percolator");
    this.searches = Objects.requireNonNull(searches, "searches");
    this.alertStates = Objects.requireNonNull(alertStates, "alertStates");
    this.matches = Objects.requireNonNull(matches, "matches");
    this.guard = Objects.requireNonNull(guard, "guard");
    this.matcher = Objects.requireNonNull(matcher, "matcher");
    this.publisher = Objects.requireNonNull(publisher, "publisher");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.maxAlertsPerJob = maxAlertsPerJob;
  }

  @Override
  public Class<MatchSavedSearches> commandType() {
    return MatchSavedSearches.class;
  }

  @Override
  public Result<Integer> handle(MatchSavedSearches c) {
    JobListingDocument listing;
    List<SavedSearchId> candidates;
    try {
      listing = listings.findById(c.job()).orElse(null);
      if (listing == null || !listing.searchable()) {
        return Result.success(0);
      }
      candidates = percolator.percolate(listing);
    } catch (RuntimeException e) {
      return Result.failure(JobDiscoveryErrors.indexUnavailable());
    }
    int scanCap = (int) Math.min(Integer.MAX_VALUE, (long) maxAlertsPerJob * SCAN_FACTOR);
    if (candidates.size() > scanCap) {
      LOG.log(
          System.Logger.Level.WARNING,
          "saved-search candidates truncated: "
              + candidates.size()
              + " percolated, scanning "
              + scanCap);
      candidates = candidates.subList(0, scanCap);
    }
    List<SavedSearch> found = new ArrayList<>();
    for (SavedSearchId id : candidates) {
      searches.findById(id).ifPresent(found::add);
    }
    // Owners in a fixed order: concurrent matches never lock the same two seekers crosswise.
    found.sort(
        Comparator.comparing((SavedSearch s) -> s.ownerId().value())
            .thenComparing(s -> s.id().value()));
    int emitted = 0;
    for (SavedSearch candidate : found) {
      if (emitted >= maxAlertsPerJob) {
        LOG.log(
            System.Logger.Level.WARNING,
            "saved-search alerts capped at " + maxAlertsPerJob + " for one job");
        break;
      }
      if (guard.lockAndCheckPurged(candidate.ownerId())) {
        continue;
      }
      // reload after the lock: the saved search may have changed while we waited
      SavedSearch search = searches.findById(candidate.id()).orElse(null);
      if (search == null
          || !matcher.shouldEmit(
              search, alertStates.isSuspended(search.ownerId()), listing.searchable(), false)) {
        continue;
      }
      if (matches.insertIfAbsent(search.id(), c.job(), search.ownerId(), clock.instant())) {
        publisher.publish(
            new SavedSearchMatched(
                search.ownerId(), search.id().value(), c.job(), search.alert().delivery().name()));
        emitted++;
      }
    }
    return Result.success(emitted);
  }
}
