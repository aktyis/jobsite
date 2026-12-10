package org.jobsite.content.application.query;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.HelpKind;

/**
 * A served help article; always with {@code lastUpdatedAt} (INV-09).
 *
 * @param ref ref
 * @param slug slug
 * @param kind kind
 * @param topic topic
 * @param language language served
 * @param availableLanguages all versions
 * @param title title
 * @param bodyHtml sanitized body
 * @param media media
 * @param lastUpdatedAt last change
 */
public record HelpArticleView(
    String ref,
    String slug,
    HelpKind kind,
    String topic,
    Language language,
    Set<Language> availableLanguages,
    String title,
    String bodyHtml,
    List<MediaView> media,
    Instant lastUpdatedAt) {}
