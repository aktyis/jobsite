package org.jobsite.jobdiscovery.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobdiscovery.domain.model.AlertSetting;
import org.jobsite.jobdiscovery.domain.model.DuplicateSavedSearchNameException;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.model.SavedSearch;
import org.jobsite.jobdiscovery.domain.model.SavedSearchName;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.domain.model.StaleSavedSearchException;
import org.jobsite.jobdiscovery.domain.policy.SearchCriteriaValidator;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchRepository;

/** Edits a saved search of the owner (optimistic lock on {@code expectedVersion}). */
public final class UpdateSavedSearchHandler implements CommandHandler<UpdateSavedSearch, Void> {

  private final SavedSearchRepository searches;
  private final SearchCriteriaValidator validator;
  private final SeekerGuard guard;
  private final PercolatorSync percolator;
  private final Clock clock;

  public UpdateSavedSearchHandler(
      SavedSearchRepository searches,
      SearchCriteriaValidator validator,
      SeekerGuard guard,
      PercolatorSync percolator,
      Clock clock) {
    this.searches = Objects.requireNonNull(searches, "searches");
    this.validator = Objects.requireNonNull(validator, "validator");
    this.guard = Objects.requireNonNull(guard, "guard");
    this.percolator = Objects.requireNonNull(percolator, "percolator");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<UpdateSavedSearch> commandType() {
    return UpdateSavedSearch.class;
  }

  @Override
  public Result<Void> handle(UpdateSavedSearch c) {
    Result<Void> entered = guard.enter(c.owner());
    if (!entered.isSuccess()) {
      return Result.failure(entered.error());
    }
    SavedSearch current = searches.findById(c.id()).orElse(null);
    if (current == null) {
      return Result.failure(JobDiscoveryErrors.savedSearchNotFound());
    }
    Result<Void> owner = current.assertOwner(c.owner());
    if (!owner.isSuccess()) {
      return owner;
    }
    if (current.version() != c.expectedVersion()) {
      return Result.failure(JobDiscoveryErrors.concurrentModification());
    }
    Result<SavedSearchName> name = SavedSearchName.of(c.name());
    if (!name.isSuccess()) {
      return Result.failure(name.error());
    }
    Result<SearchCriteria> criteria = validator.validate(c.criteria());
    if (!criteria.isSuccess()) {
      return Result.failure(criteria.error());
    }
    Result<SavedSearch> updated =
        current.update(
            name.value(),
            criteria.value(),
            new AlertSetting(c.alertEnabled(), c.delivery()),
            clock.instant());
    if (!updated.isSuccess()) {
      return Result.failure(updated.error());
    }
    if (searches.nameTaken(c.owner(), name.value().normalized(), c.id())) {
      return Result.failure(JobDiscoveryErrors.nameTaken());
    }
    try {
      searches.save(updated.value());
    } catch (StaleSavedSearchException e) {
      return Result.failure(JobDiscoveryErrors.concurrentModification());
    } catch (DuplicateSavedSearchNameException e) {
      return Result.failure(JobDiscoveryErrors.nameTaken());
    }
    percolator.upsert(updated.value());
    return Result.success();
  }
}
