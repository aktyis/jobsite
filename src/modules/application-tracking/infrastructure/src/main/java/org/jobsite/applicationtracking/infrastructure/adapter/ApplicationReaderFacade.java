package org.jobsite.applicationtracking.infrastructure.adapter;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.applicationtracking.application.query.FindApplicationSummary;
import org.jobsite.applicationtracking.contracts.api.ApplicationReader;
import org.jobsite.applicationtracking.contracts.api.ApplicationSummaryView;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;

/**
 * {@link ApplicationReader} over the query bus (K-47 provider). A failed query is an unchecked
 * {@link IllegalStateException}. The bus is used at call time only.
 */
public final class ApplicationReaderFacade implements ApplicationReader {

  private final QueryBus queries;

  public ApplicationReaderFacade(QueryBus queries) {
    this.queries = Objects.requireNonNull(queries, "queries");
  }

  @Override
  public Optional<ApplicationSummaryView> findById(UUID applicationId) {
    Objects.requireNonNull(applicationId, "applicationId");
    Result<Optional<ApplicationSummaryView>> result =
        queries.ask(new FindApplicationSummary(applicationId));
    if (result.isFailure()) {
      throw new IllegalStateException(
          "application tracking query failed: " + result.error().code());
    }
    return result.value();
  }
}
