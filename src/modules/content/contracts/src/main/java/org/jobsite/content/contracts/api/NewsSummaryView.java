package org.jobsite.content.contracts.api;

import java.time.Instant;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * An article summary (package §9.3).
 *
 * @param ref CMS reference
 * @param slug URL slug
 * @param kind article kind
 * @param language article language
 * @param title title
 * @param summary summary
 * @param categories categories
 * @param tags tags
 * @param publishedAt publication time
 */
public record NewsSummaryView(
    String ref,
    String slug,
    ArticleKind kind,
    Language language,
    String title,
    String summary,
    List<String> categories,
    List<String> tags,
    Instant publishedAt) {}
