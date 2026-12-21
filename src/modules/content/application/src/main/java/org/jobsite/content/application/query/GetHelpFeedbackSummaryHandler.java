package org.jobsite.content.application.query;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.repository.HelpFeedbackRepository;

/** GetHelpFeedbackSummary: INV-08 check, then the local counts (zeros if none, Q-BC06-PL-14). */
public final class GetHelpFeedbackSummaryHandler
    implements QueryHandler<GetHelpFeedbackSummary, HelpFeedbackSummaryView> {

  static final int MAX_RECENT_COMMENTS = 50;

  private final HelpFeedbackRepository repository;

  public GetHelpFeedbackSummaryHandler(HelpFeedbackRepository repository) {
    this.repository = Objects.requireNonNull(repository, "repository");
  }

  @Override
  public Class<GetHelpFeedbackSummary> queryType() {
    return GetHelpFeedbackSummary.class;
  }

  @Override
  public Result<HelpFeedbackSummaryView> handle(GetHelpFeedbackSummary q) {
    Error denied = FeedbackAccess.check(q.actor());
    if (denied != null) {
      return Result.failure(denied);
    }
    if (q.recentComments() < 0 || q.recentComments() > MAX_RECENT_COMMENTS) {
      return Result.failure(ContentErrors.invalidQuery("recentComments must be 0-50"));
    }
    Optional<ContentRef> ref = ContentRef.parse(q.helpArticleRef());
    if (ref.isEmpty()) {
      return Result.failure(ContentErrors.invalidQuery("invalid help article ref"));
    }
    return Result.success(
        HelpFeedbackSummaryView.of(repository.summaryFor(ref.get(), q.recentComments())));
  }
}
