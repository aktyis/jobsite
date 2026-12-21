package org.jobsite.content.application.query;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.contracts.api.ArticleKind;

/**
 * A served news article (sanitized body, accessible media).
 *
 * @param ref ref
 * @param slug slug
 * @param kind kind
 * @param language language served
 * @param availableLanguages all versions
 * @param title title
 * @param summary summary
 * @param bodyHtml sanitized body
 * @param categories categories
 * @param tags tags
 * @param media media
 * @param publishedAt published
 * @param updatedAt updated
 */
public record NewsArticleView(
    String ref,
    String slug,
    ArticleKind kind,
    Language language,
    Set<Language> availableLanguages,
    String title,
    String summary,
    String bodyHtml,
    List<String> categories,
    List<String> tags,
    List<MediaView> media,
    Instant publishedAt,
    Instant updatedAt) {}
