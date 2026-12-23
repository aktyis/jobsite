package org.jobsite.jobdiscovery.application;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.jobdiscovery.application.command.AlertStateUpdater;
import org.jobsite.jobdiscovery.application.command.DeleteSavedSearchHandler;
import org.jobsite.jobdiscovery.application.command.MatchSavedSearchesHandler;
import org.jobsite.jobdiscovery.application.command.PercolatorSync;
import org.jobsite.jobdiscovery.application.command.PurgeSeekerDataHandler;
import org.jobsite.jobdiscovery.application.command.RecordJobSearchedHandler;
import org.jobsite.jobdiscovery.application.command.RecordJobViewedHandler;
import org.jobsite.jobdiscovery.application.command.ResumeAlertsForSeekerHandler;
import org.jobsite.jobdiscovery.application.command.SaveSearchHandler;
import org.jobsite.jobdiscovery.application.command.SeekerGuard;
import org.jobsite.jobdiscovery.application.command.SuspendAlertsForSeekerHandler;
import org.jobsite.jobdiscovery.application.command.ToggleSavedJobHandler;
import org.jobsite.jobdiscovery.application.command.UpdateSavedSearchHandler;
import org.jobsite.jobdiscovery.application.query.FilterValueCache;
import org.jobsite.jobdiscovery.application.query.GetFilterValuesHandler;
import org.jobsite.jobdiscovery.application.query.GetHomepageJobsHandler;
import org.jobsite.jobdiscovery.application.query.GetInterestedListHandler;
import org.jobsite.jobdiscovery.application.query.GetJobDetailHandler;
import org.jobsite.jobdiscovery.application.query.ListSavedSearchesHandler;
import org.jobsite.jobdiscovery.application.query.SearchJobsHandler;
import org.jobsite.jobdiscovery.application.subscriber.EmployerListingHandler;
import org.jobsite.jobdiscovery.application.subscriber.JobStatusChangeHandler;
import org.jobsite.jobdiscovery.application.subscriber.ListingProjector;
import org.jobsite.jobdiscovery.application.subscriber.OnAccountDeletionRequested;
import org.jobsite.jobdiscovery.application.subscriber.OnEmployerProfileUpdated;
import org.jobsite.jobdiscovery.application.subscriber.OnEmployerVerificationRevoked;
import org.jobsite.jobdiscovery.application.subscriber.OnEmployerVerified;
import org.jobsite.jobdiscovery.application.subscriber.OnJobArchived;
import org.jobsite.jobdiscovery.application.subscriber.OnJobDeadlineExtended;
import org.jobsite.jobdiscovery.application.subscriber.OnJobExpired;
import org.jobsite.jobdiscovery.application.subscriber.OnJobPaused;
import org.jobsite.jobdiscovery.application.subscriber.OnJobPublished;
import org.jobsite.jobdiscovery.application.subscriber.OnJobSeekerDeactivated;
import org.jobsite.jobdiscovery.application.subscriber.OnJobSeekerReactivated;
import org.jobsite.jobdiscovery.application.subscriber.OnJobSuspended;
import org.jobsite.jobdiscovery.application.subscriber.OnJobUpdated;
import org.jobsite.jobdiscovery.application.subscriber.OnProfileVisibilityChanged;
import org.jobsite.jobdiscovery.application.subscriber.OnTaxonomyUpdated;
import org.jobsite.jobdiscovery.domain.policy.SearchCriteriaValidator;
import org.jobsite.jobdiscovery.domain.service.JobSearchQueryBuilder;
import org.jobsite.jobdiscovery.domain.service.MatchRanker;
import org.jobsite.jobdiscovery.domain.service.NoResultSuggester;
import org.jobsite.jobdiscovery.domain.service.SavedSearchMatcher;
import org.jobsite.jobdiscovery.domain.service.SeoDataFactory;

/** Wires the BC-12 handlers (trace TS-3). */
public final class JobDiscoveryApplicationModule {

  public static final ModuleId ID = new ModuleId("job-discovery");

  private JobDiscoveryApplicationModule() {}

  /** All command, query and subscriber handlers of the module. */
  public static HandlerSet handlers(JobDiscoveryDependencies d) {
    Objects.requireNonNull(d, "deps");
    JobDiscoverySettings settings = d.settings();
    JobSearchQueryBuilder queries = new JobSearchQueryBuilder(d.clock());
    SearchCriteriaValidator validator = new SearchCriteriaValidator(d.taxonomy());
    SeekerGuard guard = new SeekerGuard(d.seekerLock(), d.purgedSeekers());
    PercolatorSync percolator = new PercolatorSync(d.savedSearchIndex(), queries);
    FilterValueCache filterCache =
        new FilterValueCache(d.taxonomy(), d.clock(), settings.filterCacheTtl());

    ToggleSavedJobHandler toggle =
        new ToggleSavedJobHandler(
            d.interestedLists(), d.listings(), guard, d.publisher(), d.clock());
    SaveSearchHandler save =
        new SaveSearchHandler(
            d.savedSearches(),
            d.alertStates(),
            validator,
            guard,
            percolator,
            d.publisher(),
            d.clock(),
            d.ids());
    UpdateSavedSearchHandler update =
        new UpdateSavedSearchHandler(d.savedSearches(), validator, guard, percolator, d.clock());
    DeleteSavedSearchHandler delete =
        new DeleteSavedSearchHandler(d.savedSearches(), guard, percolator);
    RecordJobSearchedHandler searched = new RecordJobSearchedHandler(d.publisher());
    RecordJobViewedHandler viewed = new RecordJobViewedHandler(d.publisher());
    MatchSavedSearchesHandler match =
        new MatchSavedSearchesHandler(
            d.listings(),
            d.savedSearchIndex(),
            d.savedSearches(),
            d.alertStates(),
            d.savedSearchMatches(),
            guard,
            new SavedSearchMatcher(),
            d.publisher(),
            d.clock(),
            settings.maxAlertsPerJob());
    PurgeSeekerDataHandler purge =
        new PurgeSeekerDataHandler(
            d.interestedLists(),
            d.savedSearches(),
            d.savedSearchMatches(),
            d.alertStates(),
            d.purgedSeekers(),
            d.savedSearchIndex(),
            d.seekerLock(),
            d.clock());
    AlertStateUpdater alertState =
        new AlertStateUpdater(d.alertStates(), d.savedSearches(), guard, percolator);
    SuspendAlertsForSeekerHandler suspend = new SuspendAlertsForSeekerHandler(alertState);
    ResumeAlertsForSeekerHandler resume = new ResumeAlertsForSeekerHandler(alertState);

    List<CommandHandler<?, ?>> commands =
        List.of(toggle, save, update, delete, searched, viewed, match, purge, suspend, resume);

    List<QueryHandler<?, ?>> queryHandlers =
        List.of(
            new SearchJobsHandler(
                d.listings(),
                d.queryUnderstanding(),
                d.matching(),
                validator,
                queries,
                new NoResultSuggester(),
                new MatchRanker(),
                settings.topN(),
                settings.maxPageSize()),
            new GetJobDetailHandler(d.listings(), d.matching(), new SeoDataFactory()),
            new GetHomepageJobsHandler(d.listings(), d.featured(), settings.maxPageSize()),
            new GetFilterValuesHandler(filterCache, d.listings(), d.taxonomy()),
            new GetInterestedListHandler(d.interestedLists(), d.listings()),
            new ListSavedSearchesHandler(d.savedSearches()));

    ListingProjector projector =
        new ListingProjector(d.postings(), d.employers(), d.logos(), d.taxonomy(), d.listings());
    JobStatusChangeHandler status = new JobStatusChangeHandler(d.listings());
    EmployerListingHandler employer =
        new EmployerListingHandler(d.listings(), d.employers(), projector);

    List<IntegrationEventHandler<?>> events =
        List.of(
            new OnJobPublished(projector, match),
            new OnJobUpdated(projector),
            new OnJobDeadlineExtended(status),
            new OnJobPaused(status),
            new OnJobExpired(status),
            new OnJobArchived(status),
            new OnJobSuspended(status),
            new OnEmployerVerified(employer),
            new OnEmployerProfileUpdated(employer),
            new OnEmployerVerificationRevoked(employer),
            new OnAccountDeletionRequested(purge, d.publisher(), d.clock()),
            new OnJobSeekerDeactivated(suspend),
            new OnJobSeekerReactivated(resume),
            new OnProfileVisibilityChanged(),
            new OnTaxonomyUpdated(filterCache));
    return new HandlerSet(ID, commands, queryHandlers, events);
  }
}
