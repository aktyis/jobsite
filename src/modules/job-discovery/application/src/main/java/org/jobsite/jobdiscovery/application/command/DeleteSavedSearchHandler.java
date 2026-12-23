package org.jobsite.jobdiscovery.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.model.SavedSearch;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchRepository;

/** Deletes a saved search of the owner; its percolator document goes with it. */
public final class DeleteSavedSearchHandler implements CommandHandler<DeleteSavedSearch, Void> {

  private final SavedSearchRepository searches;
  private final SeekerGuard guard;
  private final PercolatorSync percolator;

  public DeleteSavedSearchHandler(
      SavedSearchRepository searches, SeekerGuard guard, PercolatorSync percolator) {
    this.searches = Objects.requireNonNull(searches, "searches");
    this.guard = Objects.requireNonNull(guard, "guard");
    this.percolator = Objects.requireNonNull(percolator, "percolator");
  }

  @Override
  public Class<DeleteSavedSearch> commandType() {
    return DeleteSavedSearch.class;
  }

  @Override
  public Result<Void> handle(DeleteSavedSearch c) {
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
    searches.delete(c.id());
    percolator.delete(c.id());
    return Result.success();
  }
}
