package org.jobsite.content.domain.model;

import java.util.Optional;

/**
 * The CMS key of a content item (package §5.2, BC06-Q02): non-blank, at most 128 characters.
 *
 * @param value the key
 */
public record ContentRef(String value) {

  public static final int MAX_LENGTH = 128;

  /** Rejects a blank or too long value. */
  public ContentRef {
    if (!valid(value)) {
      throw new IllegalArgumentException("ContentRef must be 1-128 non-blank characters");
    }
  }

  /** A ref for a valid value, empty otherwise (untrusted input). */
  public static Optional<ContentRef> parse(String value) {
    return valid(value) ? Optional.of(new ContentRef(value)) : Optional.empty();
  }

  private static boolean valid(String value) {
    return value != null && !value.isBlank() && value.length() <= MAX_LENGTH;
  }

  @Override
  public String toString() {
    return value;
  }
}
