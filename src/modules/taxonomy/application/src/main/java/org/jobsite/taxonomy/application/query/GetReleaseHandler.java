package org.jobsite.taxonomy.application.query;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.contracts.api.TaxonomyReleaseView;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.repository.TaxonomyReleaseRepository;

/** {@link GetRelease}; unknown version (or none yet) → {@code TAXONOMY_RELEASE_NOT_FOUND}. */
public final class GetReleaseHandler implements QueryHandler<GetRelease, TaxonomyReleaseView> {

  private final TaxonomyReleaseRepository releases;

  public GetReleaseHandler(TaxonomyReleaseRepository releases) {
    this.releases = Objects.requireNonNull(releases, "releases");
  }

  @Override
  public Class<GetRelease> queryType() {
    return GetRelease.class;
  }

  @Override
  public Result<TaxonomyReleaseView> handle(GetRelease query) {
    Optional<org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion> version =
        query.version() == null ? releases.latestVersion() : Optional.of(query.version());
    return version
        .flatMap(releases::findByVersion)
        .map(ContractViews::release)
        .map(Result::success)
        .orElseGet(() -> Result.failure(TaxonomyErrors.releaseNotFound()));
  }
}
