package org.jobsite.content.application;

import java.util.List;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.content.application.command.EvictContentCacheHandler;
import org.jobsite.content.application.command.SubmitHelpFeedbackHandler;
import org.jobsite.content.application.query.ContentViews;
import org.jobsite.content.application.query.FindArticleUrlHandler;
import org.jobsite.content.application.query.GetAudienceNewsHandler;
import org.jobsite.content.application.query.GetContextHelpHandler;
import org.jobsite.content.application.query.GetDashboardNewsHandler;
import org.jobsite.content.application.query.GetFeaturedJobPostingIdsHandler;
import org.jobsite.content.application.query.GetGuidedToursHandler;
import org.jobsite.content.application.query.GetHelpArticleHandler;
import org.jobsite.content.application.query.GetHelpFeedbackSummaryHandler;
import org.jobsite.content.application.query.GetLatestNewsHandler;
import org.jobsite.content.application.query.GetNewsArticleHandler;
import org.jobsite.content.application.query.GetPolicyPageHandler;
import org.jobsite.content.application.query.ListHelpFeedbackSummariesHandler;
import org.jobsite.content.application.query.SearchHelpHandler;
import org.jobsite.content.application.query.SearchNewsHandler;
import org.jobsite.content.contracts.api.ContentQueries;
import org.jobsite.content.domain.policy.AccessibleMediaPolicy;
import org.jobsite.content.domain.port.ContentReader;
import org.jobsite.content.domain.service.HelpFeedbackFactory;

/** The single place BC-06 handlers are constructed (Foundations §5.6; trace TS-4). */
public final class ContentApplicationModule {

  public static final ModuleId MODULE = new ModuleId("content");

  private ContentApplicationModule() {}

  public static HandlerSet handlers(ContentDependencies deps) {
    ContentSettings settings = deps.settings();
    ContentReader reader =
        new CachingContentReader(
            deps.reader(),
            deps.cache(),
            deps.clock(),
            settings.cacheTtl(),
            settings.cacheMaxStale());
    ContentViews views =
        new ContentViews(deps.sanitizer(), new AccessibleMediaPolicy(settings.embedAllowedHosts()));
    return new HandlerSet(
        MODULE,
        List.of(
            new SubmitHelpFeedbackHandler(
                reader, deps.helpFeedback(), new HelpFeedbackFactory(deps.clock(), deps.ids())),
            new EvictContentCacheHandler(deps.cache()::evictAll)),
        List.of(
            new SearchNewsHandler(reader),
            new GetNewsArticleHandler(reader, views),
            new GetLatestNewsHandler(reader),
            new GetDashboardNewsHandler(reader),
            new GetAudienceNewsHandler(reader),
            new SearchHelpHandler(reader),
            new GetHelpArticleHandler(reader, views),
            new GetContextHelpHandler(reader, views),
            new GetGuidedToursHandler(reader),
            new GetPolicyPageHandler(reader, views),
            new GetHelpFeedbackSummaryHandler(deps.helpFeedback()),
            new ListHelpFeedbackSummariesHandler(deps.helpFeedback()),
            new GetFeaturedJobPostingIdsHandler(reader, deps.clock(), settings.featuredJobsMax()),
            new FindArticleUrlHandler(reader, settings.publicBaseUrl())),
        List.of());
  }

  /** The public {@link ContentQueries} over the query bus (K-47). */
  public static ContentQueries contentQueries(QueryBus queries) {
    return new ContentQueryService(queries);
  }
}
