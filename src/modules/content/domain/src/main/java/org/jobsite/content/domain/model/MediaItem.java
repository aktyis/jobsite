package org.jobsite.content.domain.model;

import java.net.URI;
import java.util.Objects;

/**
 * Media attached to news or help (package §5.2).
 *
 * @param type media type
 * @param url media address ({@code null} for a PLACEHOLDER)
 * @param altText alternative text
 * @param captionsUrl captions file (nullable)
 * @param transcript transcript text (nullable)
 */
public record MediaItem(
    MediaType type, URI url, String altText, URI captionsUrl, String transcript) {

  /** Requires a type. */
  public MediaItem {
    Objects.requireNonNull(type, "type");
  }

  /** The placeholder shown instead of an inaccessible video (INV-05, Q-BC06-PL-07). */
  public static MediaItem placeholder(String altText) {
    return new MediaItem(MediaType.PLACEHOLDER, null, altText, null, null);
  }
}
