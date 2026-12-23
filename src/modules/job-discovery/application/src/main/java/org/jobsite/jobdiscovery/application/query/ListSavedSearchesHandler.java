package org.jobsite.jobdiscovery.application.query;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobdiscovery.domain.model.SavedSearch;
import org.jobsite.jobdiscovery.domain.model.SavedSearchView;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchRepository;

/** US-08: the saved searches of the seeker, oldest first. */
public final class ListSavedSearchesHandler
    implements QueryHandler<ListSavedSearches, List<SavedSearchView>> {

  private final SavedSearchRepository searches;

  public ListSavedSearchesHandler(SavedSearchRepository searches) {
    this.searches = Objects.requireNonNull(searches, "searches");
  }

  @Override
  public Class<ListSavedSearches> queryType() {
    return ListSavedSearches.class;
  }

  @Override
  public Result<List<SavedSearchView>> handle(ListSavedSearches q) {
    return Result.success(
        searches.findByOwner(q.owner()).stream()
            .sorted(
                Comparator.comparing(SavedSearch::createdAt)
                    .thenComparing(s -> s.name().normalized()))
            .map(ListSavedSearchesHandler::view)
            .toList());
  }

  private static SavedSearchView view(SavedSearch s) {
    return new SavedSearchView(
        s.id().value(),
        s.name().value(),
        s.criteria(),
        s.alert().enabled(),
        s.alert().delivery(),
        s.alertsSuspended(),
        s.version(),
        s.createdAt(),
        s.updatedAt());
  }
}
