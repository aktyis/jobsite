package org.jobsite.content.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.content.domain.model.ContentPage;
import org.jobsite.content.domain.model.HelpArticle;
import org.jobsite.content.domain.model.HelpSearchCriteria;
import org.jobsite.content.domain.policy.ContentVisibilityPolicy;
import org.jobsite.content.domain.port.ContentReader;

/** SearchHelp: validation, CMS query, visibility re-applied (retired, draft; INV-01). */
public final class SearchHelpHandler implements QueryHandler<SearchHelp, Page<HelpSummaryView>> {

  private final ContentReader reader;

  public SearchHelpHandler(ContentReader reader) {
    this.reader = Objects.requireNonNull(reader, "reader");
  }

  @Override
  public Class<SearchHelp> queryType() {
    return SearchHelp.class;
  }

  @Override
  public Result<Page<HelpSummaryView>> handle(SearchHelp q) {
    Result<Page<HelpSummaryView>> invalid = Reads.checkSearch(q.q(), q.lang(), q.page(), q.size());
    if (invalid != null) {
      return invalid;
    }
    HelpSearchCriteria criteria =
        new HelpSearchCriteria(
            Reads.keyword(q.q()),
            q.topic(),
            ContentViews.domain(q.role()),
            q.kind(),
            q.lang(),
            q.page(),
            q.size());
    return Reads.guarded(() -> {
      ContentPage<HelpArticle> page = reader.searchHelp(criteria);
      return Result.success(
          new Page<>(
              page.items().stream()
                  .filter(ContentVisibilityPolicy::isVisible)
                  .map(ContentViews::helpSummary)
                  .toList(),
              q.page(),
              q.size(),
              Math.max(0, page.totalItems())));
    });
  }
}
