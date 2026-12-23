package org.jobsite.taxonomy.domain.model;

import java.net.URI;
import java.util.Locale;

/** Input rules shared by the label, term, provider and external-reference checks. */
public final class TextRules {

  /** Column size of {@code skill.external_ref} / {@code occupation.external_ref}. */
  public static final int MAX_EXTERNAL_REF_LENGTH = 512;

  private TextRules() {}

  /**
   * Whether the text contains a control character (NUL, C0, DEL, C1). PostgreSQL rejects NUL in
   * {@code text} and {@code jsonb}; the others would be stored and exported (code review S6).
   */
  public static boolean hasControl(String text) {
    return text != null && text.chars().anyMatch(Character::isISOControl);
  }

  /**
   * An external reference (ESCO URI) is optional; when given it must be an absolute {@code http} or
   * {@code https} URI with a host and at most {@value #MAX_EXTERNAL_REF_LENGTH} characters (code
   * review S3: no {@code javascript:} links, no overflow of the column at publish).
   */
  public static boolean isValidExternalRef(URI uri) {
    if (uri == null) {
      return true;
    }
    String scheme = uri.getScheme();
    return scheme != null
        && ("http".equals(scheme.toLowerCase(Locale.ROOT))
            || "https".equals(scheme.toLowerCase(Locale.ROOT)))
        && uri.getHost() != null
        && uri.toString().length() <= MAX_EXTERNAL_REF_LENGTH;
  }
}
