package org.jobsite.content.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * One language version of a news article as read from the CMS (package §5.2).
 *
 * @param ref canonical CMS ref
 * @param slug URL slug
 * @param kind kind
 * @param language language of this version
 * @param availableLanguages all language versions
 * @param title title
 * @param summary summary
 * @param bodyHtml raw rich text (sanitized before serving)
 * @param categories categories
 * @param tags tags
 * @param audience audience
 * @param media media
 * @param status publication status
 * @param publishedAt publication time
 * @param updatedAt last change
 */
public record NewsArticle(
    ContentRef ref,
    String slug,
    ArticleKind kind,
    Language language,
    Set<Language> availableLanguages,
    String title,
    String summary,
    String bodyHtml,
    List<String> categories,
    List<String> tags,
    Audience audience,
    List<MediaItem> media,
    PublicationStatus status,
    Instant publishedAt,
    Instant updatedAt) {

  /** Copies collections ({@code null} = empty). */
  public NewsArticle {
    availableLanguages = availableLanguages == null ? Set.of() : Set.copyOf(availableLanguages);
    categories = categories == null ? List.of() : List.copyOf(categories);
    tags = tags == null ? List.of() : List.copyOf(tags);
    audience = audience == null ? Audience.everyone() : audience;
    media = media == null ? List.of() : List.copyOf(media);
  }
}
