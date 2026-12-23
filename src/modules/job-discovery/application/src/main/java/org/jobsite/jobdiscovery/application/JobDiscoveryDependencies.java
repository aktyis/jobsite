package org.jobsite.jobdiscovery.application;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.jobdiscovery.domain.port.EmployerPublicProfilePort;
import org.jobsite.jobdiscovery.domain.port.FeaturedJobsPort;
import org.jobsite.jobdiscovery.domain.port.JobListingIndex;
import org.jobsite.jobdiscovery.domain.port.JobPostingReaderPort;
import org.jobsite.jobdiscovery.domain.port.LogoUrlPort;
import org.jobsite.jobdiscovery.domain.port.MatchingQueryPort;
import org.jobsite.jobdiscovery.domain.port.QueryUnderstandingPort;
import org.jobsite.jobdiscovery.domain.port.SavedSearchQueryIndex;
import org.jobsite.jobdiscovery.domain.port.SeekerLock;
import org.jobsite.jobdiscovery.domain.port.TaxonomyPort;
import org.jobsite.jobdiscovery.domain.repository.InterestedListRepository;
import org.jobsite.jobdiscovery.domain.repository.PurgedSeekerRepository;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchMatchRepository;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchRepository;
import org.jobsite.jobdiscovery.domain.repository.SeekerAlertStateRepository;

/** Everything the application layer needs from the outside (trace TS-1, exact order). */
public record JobDiscoveryDependencies(
    InterestedListRepository interestedLists,
    SavedSearchRepository savedSearches,
    SeekerAlertStateRepository alertStates,
    SavedSearchMatchRepository savedSearchMatches,
    PurgedSeekerRepository purgedSeekers,
    JobListingIndex listings,
    SavedSearchQueryIndex savedSearchIndex,
    MatchingQueryPort matching,
    QueryUnderstandingPort queryUnderstanding,
    JobPostingReaderPort postings,
    EmployerPublicProfilePort employers,
    TaxonomyPort taxonomy,
    FeaturedJobsPort featured,
    LogoUrlPort logos,
    SeekerLock seekerLock,
    JobDiscoverySettings settings,
    Clock clock,
    IdGenerator ids,
    EventPublisher publisher) {

  public JobDiscoveryDependencies {
    Objects.requireNonNull(interestedLists, "interestedLists");
    Objects.requireNonNull(savedSearches, "savedSearches");
    Objects.requireNonNull(alertStates, "alertStates");
    Objects.requireNonNull(savedSearchMatches, "savedSearchMatches");
    Objects.requireNonNull(purgedSeekers, "purgedSeekers");
    Objects.requireNonNull(listings, "listings");
    Objects.requireNonNull(savedSearchIndex, "savedSearchIndex");
    Objects.requireNonNull(matching, "matching");
    Objects.requireNonNull(queryUnderstanding, "queryUnderstanding");
    Objects.requireNonNull(postings, "postings");
    Objects.requireNonNull(employers, "employers");
    Objects.requireNonNull(taxonomy, "taxonomy");
    Objects.requireNonNull(featured, "featured");
    Objects.requireNonNull(logos, "logos");
    Objects.requireNonNull(seekerLock, "seekerLock");
    Objects.requireNonNull(settings, "settings");
    Objects.requireNonNull(clock, "clock");
    Objects.requireNonNull(ids, "ids");
    Objects.requireNonNull(publisher, "publisher");
  }
}
