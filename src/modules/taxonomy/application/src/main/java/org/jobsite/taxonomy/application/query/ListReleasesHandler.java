package org.jobsite.taxonomy.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.contracts.api.TaxonomyReleaseView;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.repository.TaxonomyReleaseRepository;

/** {@link ListReleases}; invalid paging → {@code TAXONOMY_INVALID_QUERY}. */
public final class ListReleasesHandler
    implements QueryHandler<ListReleases, Page<TaxonomyReleaseView>> {

  private final TaxonomyReleaseRepository releases;

  public ListReleasesHandler(TaxonomyReleaseRepository releases) {
    this.releases = Objects.requireNonNull(releases, "releases");
  }

  @Override
  public Class<ListReleases> queryType() {
    return ListReleases.class;
  }

  @Override
  public Result<Page<TaxonomyReleaseView>> handle(ListReleases query) {
    if (query.page() < 0 || query.size() < 1 || query.size() > 100) {
      return Result.failure(TaxonomyErrors.invalidQuery());
    }
    var items =
        releases.findPage(query.page(), query.size()).stream().map(ContractViews::release).toList();
    return Result.success(new Page<>(items, query.page(), query.size(), releases.count()));
  }
}
