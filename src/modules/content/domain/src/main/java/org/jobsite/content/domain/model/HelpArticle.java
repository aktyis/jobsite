package org.jobsite.content.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * One language version of a help article (package §5.2); {@code lastUpdatedAt} is required
 * (INV-09).
 *
 * @param ref canonical CMS ref
 * @param slug URL slug
 * @param kind kind
 * @param topic topic
 * @param audienceRoles audience roles (empty = ALL)
 * @param language language of this version
 * @param availableLanguages all language versions
 * @param title title
 * @param bodyHtml raw rich text
 * @param media media
 * @param status publication status
 * @param retired retired flag
 * @param lastUpdatedAt last change
 */
public record HelpArticle(
    ContentRef ref,
    String slug,
    HelpKind kind,
    String topic,
    Set<AudienceRole> audienceRoles,
    Language language,
    Set<Language> availableLanguages,
    String title,
    String bodyHtml,
    List<MediaItem> media,
    PublicationStatus status,
    boolean retired,
    Instant lastUpdatedAt) {

  /** Copies collections; requires {@code lastUpdatedAt} (INV-09). */
  public HelpArticle {
    audienceRoles = audienceRoles == null ? Set.of() : Set.copyOf(audienceRoles);
    availableLanguages = availableLanguages == null ? Set.of() : Set.copyOf(availableLanguages);
    media = media == null ? List.of() : List.copyOf(media);
    Objects.requireNonNull(lastUpdatedAt, "lastUpdatedAt");
  }
}
