package org.jobsite.content.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.contracts.api.ArticleKind;
import org.jobsite.content.contracts.api.NewsSummaryView;

/**
 * Newest published articles (homepage, AC-BC06-08).
 *
 * @param kind kind ({@code null} = both)
 * @param lang language
 * @param limit 1-20
 */
public record GetLatestNews(ArticleKind kind, Language lang, int limit)
    implements Query<List<NewsSummaryView>> {}
