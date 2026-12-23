package org.jobsite.jobdiscovery.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobdiscovery.contracts.events.SearchSaved;
import org.jobsite.jobdiscovery.domain.model.AlertSetting;
import org.jobsite.jobdiscovery.domain.model.DuplicateSavedSearchNameException;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.model.SavedSearch;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchName;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.domain.policy.SearchCriteriaValidator;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchRepository;
import org.jobsite.jobdiscovery.domain.repository.SeekerAlertStateRepository;

/**
 * US-08: stores the current search under a name; a seeker with suspended alerts saves suspended.
 */
public final class SaveSearchHandler implements CommandHandler<SaveSearch, SavedSearchId> {

  private final SavedSearchRepository searches;
  private final SeekerAlertStateRepository alertStates;
  private final SearchCriteriaValidator validator;
  private final SeekerGuard guard;
  private final PercolatorSync percolator;
  private final EventPublisher publisher;
  private final Clock clock;
  private final IdGenerator ids;

  public SaveSearchHandler(
      SavedSearchRepository searches,
      SeekerAlertStateRepository alertStates,
      SearchCriteriaValidator validator,
      SeekerGuard guard,
      PercolatorSync percolator,
      EventPublisher publisher,
      Clock clock,
      IdGenerator ids) {
    this.searches = Objects.requireNonNull(searches, "searches");
    this.alertStates = Objects.requireNonNull(alertStates, "alertStates");
    this.validator = Objects.requireNonNull(validator, "validator");
    this.guard = Objects.requireNonNull(guard, "guard");
    this.percolator = Objects.requireNonNull(percolator, "percolator");
    this.publisher = Objects.requireNonNull(publisher, "publisher");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  public Class<SaveSearch> commandType() {
    return SaveSearch.class;
  }

  @Override
  public Result<SavedSearchId> handle(SaveSearch c) {
    Result<Void> entered = guard.enter(c.owner());
    if (!entered.isSuccess()) {
      return Result.failure(entered.error());
    }
    Result<SavedSearchName> name = SavedSearchName.of(c.name());
    if (!name.isSuccess()) {
      return Result.failure(name.error());
    }
    Result<SearchCriteria> criteria = validator.validate(c.criteria());
    if (!criteria.isSuccess()) {
      return Result.failure(criteria.error());
    }
    SavedSearchId id = new SavedSearchId(ids.newUuid());
    Result<SavedSearch> created =
        SavedSearch.create(
            id,
            c.owner(),
            name.value(),
            criteria.value(),
            new AlertSetting(c.alertEnabled(), c.delivery()),
            alertStates.isSuspended(c.owner()),
            clock.instant());
    if (!created.isSuccess()) {
      return Result.failure(created.error());
    }
    SavedSearch search = created.value();
    if (searches.nameTaken(c.owner(), name.value().normalized(), null)) {
      return Result.failure(JobDiscoveryErrors.nameTaken());
    }
    try {
      searches.save(search);
    } catch (DuplicateSavedSearchNameException e) {
      return Result.failure(JobDiscoveryErrors.nameTaken());
    }
    search.pullDomainEvents();
    publisher.publish(new SearchSaved(c.owner(), id.value()));
    percolator.upsert(search);
    return Result.success(id);
  }
}
