package org.jobsite.content.application;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.application.query.DashboardNewsView;
import org.jobsite.content.application.query.FindArticleUrl;
import org.jobsite.content.application.query.GetAudienceNews;
import org.jobsite.content.application.query.GetFeaturedJobPostingIds;
import org.jobsite.content.application.query.GetLatestNews;
import org.jobsite.content.contracts.api.ArticleKind;
import org.jobsite.content.contracts.api.AudienceRole;
import org.jobsite.content.contracts.api.ContentQueries;
import org.jobsite.content.contracts.api.NewsSummaryView;
import org.jobsite.content.domain.model.ContentErrors;

/**
 * {@link ContentQueries} over the {@link QueryBus} (K-47, plan rule 3). Never fails: a failure (CMS
 * down with a cold cache) becomes an empty result, logged at WARN (plan rule 6).
 */
final class ContentQueryService implements ContentQueries {

  private static final Logger LOG = System.getLogger(ContentQueryService.class.getName());
  private static final int MAX_LIMIT = 20;

  private final QueryBus queries;

  ContentQueryService(QueryBus queries) {
    this.queries = Objects.requireNonNull(queries, "queries");
  }

  @Override
  public List<NewsSummaryView> latestNews(
      Optional<ArticleKind> kind, Language language, int limit) {
    if (limit <= 0) {
      return List.of();
    }
    return orElse(
        queries.ask(
            new GetLatestNews(
                kind == null ? null : kind.orElse(null), language, Math.min(limit, MAX_LIMIT))),
        List.of(),
        "latestNews");
  }

  @Override
  public List<NewsSummaryView> dashboardNews(
      AudienceRole role,
      Optional<String> sectorCode,
      Optional<String> governorateCode,
      Language language,
      int limit) {
    if (limit <= 0) {
      return List.of();
    }
    Result<DashboardNewsView> r =
        queries.ask(
            new GetAudienceNews(
                role,
                sectorCode == null ? null : sectorCode.orElse(null),
                governorateCode == null ? null : governorateCode.orElse(null),
                language,
                Math.min(limit, MAX_LIMIT)));
    return orElse(r.map(DashboardNewsView::items), List.of(), "dashboardNews");
  }

  @Override
  public List<JobPostingId> featuredJobPostingIds() {
    return orElse(queries.ask(new GetFeaturedJobPostingIds()), List.of(), "featuredJobPostingIds");
  }

  @Override
  public Optional<URI> findArticleUrl(String slug, Language language) {
    return orElse(
        queries.ask(new FindArticleUrl(slug, language)), Optional.empty(), "findArticleUrl");
  }

  private static <T> T orElse(Result<T> result, T fallback, String operation) {
    if (result.isSuccess()) {
      return result.value();
    }
    if (ContentErrors.INVALID_QUERY.equals(result.error().code())) {
      // a caller bug (e.g. no language), not a CMS outage
      LOG.log(
          Level.ERROR,
          "ContentQueries.{0} called with invalid input: {1}",
          operation,
          result.error().message());
      return fallback;
    }
    LOG.log(
        Level.WARNING,
        "ContentQueries.{0} degraded to an empty result: {1}",
        operation,
        result.error().code());
    return fallback;
  }
}
