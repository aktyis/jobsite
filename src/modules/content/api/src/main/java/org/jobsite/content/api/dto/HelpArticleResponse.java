package org.jobsite.content.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * {@code GET /help-articles/{refOrSlug}}.
 *
 * @param ref ref
 * @param slug slug
 * @param kind FAQ, HELP, LAW_REGULATION or CONTRACT_TYPE
 * @param topic topic
 * @param language language served
 * @param availableLanguages all versions
 * @param title title (plain text)
 * @param bodyHtml sanitized HTML
 * @param media accessible media
 * @param lastUpdatedAt last change
 */
public record HelpArticleResponse(
    String ref,
    String slug,
    String kind,
    String topic,
    Language language,
    Set<Language> availableLanguages,
    String title,
    String bodyHtml,
    List<MediaResponse> media,
    Instant lastUpdatedAt) {}
