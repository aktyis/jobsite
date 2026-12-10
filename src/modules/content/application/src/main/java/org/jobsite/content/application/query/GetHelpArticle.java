package org.jobsite.content.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * One help article by slug or ref (slug first, Q-BC06-PL-09).
 *
 * @param refOrSlug slug or CMS ref
 * @param lang requested language
 */
public record GetHelpArticle(String refOrSlug, Language lang) implements Query<HelpArticleView> {}
