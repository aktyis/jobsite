package org.jobsite.content.domain.port;

/**
 * Sanitizes CMS rich text to an allow-list of HTML (INV-06): no scripts, no inline event handlers,
 * no {@code javascript:} URLs, embeds only from allow-listed hosts.
 */
public interface RichTextSanitizer {

  /** The safe HTML ({@code null} becomes the empty string). */
  String sanitize(String html);
}
