package org.jobsite.content.application.query;

import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * Served context help.
 *
 * @param pageKey page
 * @param fieldKey field ({@code null} = page level)
 * @param language language
 * @param title title
 * @param body sanitized body
 * @param helpArticleRef linked help article (nullable)
 */
public record ContextHelpView(
    String pageKey,
    String fieldKey,
    Language language,
    String title,
    String body,
    String helpArticleRef) {}
