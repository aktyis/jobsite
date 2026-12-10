package org.jobsite.content.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.content.contracts.api.NewsSummaryView;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.ContentPage;
import org.jobsite.content.domain.model.NewsArticle;
import org.jobsite.content.domain.model.NewsSearchCriteria;
import org.jobsite.content.domain.policy.ContentVisibilityPolicy;
import org.jobsite.content.domain.port.ContentReader;

/**
 * SearchNews: validation, the CMS query, visibility re-applied on the page (INV-01, Q-BC06-PL-11);
 * no age filter (INV-03).
 */
public final class SearchNewsHandler implements QueryHandler<SearchNews, Page<NewsSummaryView>> {

  private final ContentReader reader;

  public SearchNewsHandler(ContentReader reader) {
    this.reader = Objects.requireNonNull(reader, "reader");
  }

  @Override
  public Class<SearchNews> queryType() {
    return SearchNews.class;
  }

  @Override
  public Result<Page<NewsSummaryView>> handle(SearchNews q) {
    Result<Page<NewsSummaryView>> invalid = Reads.checkSearch(q.q(), q.lang(), q.page(), q.size());
    if (invalid != null) {
      return invalid;
    }
    if (q.from() != null && q.to() != null && q.from().isAfter(q.to())) {
      return Result.failure(ContentErrors.invalidQuery("from must not be after to"));
    }
    NewsSearchCriteria criteria =
        new NewsSearchCriteria(
            Reads.keyword(q.q()),
            q.category(),
            q.tag(),
            q.from(),
            q.to(),
            ContentViews.domain(q.kind()),
            q.lang(),
            q.page(),
            q.size());
    return Reads.guarded(() -> {
      ContentPage<NewsArticle> page = reader.searchNews(criteria);
      return Result.success(
          new Page<>(
              page.items().stream()
                  .filter(ContentVisibilityPolicy::isVisible)
                  .map(ContentViews::summary)
                  .toList(),
              q.page(),
              q.size(),
              Math.max(0, page.totalItems())));
    });
  }
}
