package org.jobsite.content.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.contracts.api.ArticleKind;

/**
 * {@code GET /news-articles/{slug}}.
 *
 * @param ref ref
 * @param slug slug
 * @param kind kind (contract enum)
 * @param language language served
 * @param availableLanguages all versions
 * @param title title (plain text)
 * @param summary summary (plain text)
 * @param bodyHtml sanitized HTML
 * @param categories categories
 * @param tags tags
 * @param media accessible media
 * @param publishedAt published
 * @param updatedAt updated
 */
public record NewsArticleResponse(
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
    List<MediaResponse> media,
    Instant publishedAt,
    Instant updatedAt) {}
