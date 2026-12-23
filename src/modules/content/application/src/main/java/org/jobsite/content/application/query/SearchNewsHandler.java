package org.jobsite.content.application.query;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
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
public final class SearchNewsHandler
    implements NonTransactionalQueryHandler<SearchNews, Page<NewsSummaryView>> {

  private static final Logger LOG = System.getLogger(SearchNewsHandler.class.getName());
  static final LocalDate MIN_DATE = LocalDate.of(2000, 1, 1);
  static final LocalDate MAX_DATE = LocalDate.of(2100, 12, 31);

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
    if (outOfRange(q.from()) || outOfRange(q.to())) {
      return Result.failure(ContentErrors.invalidQuery("dates must be between 2000 and 2100"));
    }
    Result<Page<NewsSummaryView>> badFilter = Reads.checkFilter(q.category(), "category");
    if (badFilter == null) {
      badFilter = Reads.checkFilter(q.tag(), "tag");
    }
    if (badFilter != null) {
      return badFilter;
    }
    NewsSearchCriteria criteria =
        new NewsSearchCriteria(
            Reads.keyword(q.q()),
            Reads.filter(q.category()),
            Reads.filter(q.tag()),
            q.from(),
            q.to(),
            ContentViews.domain(q.kind()),
            q.lang(),
            q.page(),
            q.size());
    return Reads.guarded(() -> {
      ContentPage<NewsArticle> page = reader.searchNews(criteria);
      List<NewsSummaryView> items =
          page.items().stream()
              .filter(ContentVisibilityPolicy::isVisible)
              .map(ContentViews::summary)
              .toList();
      if (items.size() != page.items().size()) {
        LOG.log(
            Level.WARNING,
            "CMS returned {0} invisible news items in a search page (Q-BC06-PL-11)",
            page.items().size() - items.size());
      }
      return Result.success(new Page<>(items, q.page(), q.size(), Math.max(0, page.totalItems())));
    });
  }

  private static boolean outOfRange(LocalDate day) {
    return day != null && (day.isBefore(MIN_DATE) || day.isAfter(MAX_DATE));
  }
}
