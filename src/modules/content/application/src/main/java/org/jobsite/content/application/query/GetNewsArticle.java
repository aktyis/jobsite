package org.jobsite.content.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * One article by slug in the requested language, with fallback (INV-02).
 *
 * @param slug slug
 * @param lang requested language
 */
public record GetNewsArticle(String slug, Language lang) implements Query<NewsArticleView> {}
