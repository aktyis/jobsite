package org.jobsite.content.domain.model;

import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * Short guidance for a page and optionally a field (package §5.2, US-76).
 *
 * @param pageKey page key
 * @param fieldKey field key ({@code null} = page level)
 * @param language language
 * @param title title
 * @param body body
 * @param helpArticleRef linked help article (nullable)
 */
public record ContextHelp(
    String pageKey,
    String fieldKey,
    Language language,
    String title,
    String body,
    ContentRef helpArticleRef) {}
