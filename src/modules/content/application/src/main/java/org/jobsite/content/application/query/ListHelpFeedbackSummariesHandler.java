package org.jobsite.content.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.ContentPage;
import org.jobsite.content.domain.model.HelpFeedbackSort;
import org.jobsite.content.domain.model.HelpFeedbackSummary;
import org.jobsite.content.domain.repository.HelpFeedbackRepository;

/** ListHelpFeedbackSummaries: INV-08 check, sort and paging, refs with feedback only. */
public final class ListHelpFeedbackSummariesHandler
    implements QueryHandler<ListHelpFeedbackSummaries, Page<HelpFeedbackSummaryView>> {

  static final int RECENT_COMMENTS = 3;

  private final HelpFeedbackRepository repository;

  public ListHelpFeedbackSummariesHandler(HelpFeedbackRepository repository) {
    this.repository = Objects.requireNonNull(repository, "repository");
  }

  @Override
  public Class<ListHelpFeedbackSummaries> queryType() {
    return ListHelpFeedbackSummaries.class;
  }

  @Override
  public Result<Page<HelpFeedbackSummaryView>> handle(ListHelpFeedbackSummaries q) {
    Error denied = FeedbackAccess.check(q.actor());
    if (denied != null) {
      return Result.failure(denied);
    }
    HelpFeedbackSort sort;
    if ("notHelpfulRatio".equals(q.sort())) {
      sort = HelpFeedbackSort.NOT_HELPFUL_RATIO;
    } else if ("total".equals(q.sort())) {
      sort = HelpFeedbackSort.TOTAL;
    } else {
      return Result.failure(ContentErrors.invalidQuery("sort must be notHelpfulRatio or total"));
    }
    if (q.page() < 0 || q.size() < 1 || q.size() > Reads.MAX_PAGE_SIZE) {
      return Result.failure(ContentErrors.invalidQuery("page >= 0 and 1 <= size <= 100"));
    }
    ContentPage<HelpFeedbackSummary> page =
        repository.summaries(sort, q.page(), q.size(), RECENT_COMMENTS);
    return Result.success(
        new Page<>(
            page.items().stream().map(HelpFeedbackSummaryView::of).toList(),
            q.page(),
            q.size(),
            page.totalItems()));
  }
}
