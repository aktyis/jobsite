package org.jobsite.content.application.query;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.content.contracts.api.NewsSummaryView;
import org.jobsite.content.domain.policy.ContentVisibilityPolicy;
import org.jobsite.content.domain.port.ContentReader;

/**
 * GetLatestNews: one cached CMS read per kind and language (a fixed fetch size), visibility,
 * publishedAt desc, then the limit.
 */
public final class GetLatestNewsHandler
    implements NonTransactionalQueryHandler<GetLatestNews, List<NewsSummaryView>> {

  /** Fetched per (kind, language) and cached; covers the maximum limit after filtering. */
  static final int FETCH = 50;

  private final ContentReader reader;

  public GetLatestNewsHandler(ContentReader reader) {
    this.reader = Objects.requireNonNull(reader, "reader");
  }

  @Override
  public Class<GetLatestNews> queryType() {
    return GetLatestNews.class;
  }

  @Override
  public Result<List<NewsSummaryView>> handle(GetLatestNews q) {
    Result<List<NewsSummaryView>> invalid = Reads.checkLimit(q.lang(), q.limit());
    if (invalid != null) {
      return invalid;
    }
    return Reads.guarded(() ->
        Result.success(
            reader
                .latestNews(Optional.ofNullable(ContentViews.domain(q.kind())), q.lang(), FETCH)
                .stream()
                .filter(ContentVisibilityPolicy::isVisible)
                .filter(a -> q.kind() == null || ContentViews.contract(a.kind()) == q.kind())
                .sorted(ContentViews.NEWEST_FIRST)
                .limit(q.limit())
                .map(ContentViews::summary)
                .toList()));
  }
}
