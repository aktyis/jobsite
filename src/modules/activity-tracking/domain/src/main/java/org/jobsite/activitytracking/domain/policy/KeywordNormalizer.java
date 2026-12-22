package org.jobsite.activitytracking.domain.policy;

import java.util.Locale;

/** Search keywords as stored: trimmed, lower-cased, whitespace collapsed, cut at 100 characters. */
public final class KeywordNormalizer {

  public static final int MAX_LENGTH = 100;

  private KeywordNormalizer() {}

  /** The normalised text; empty for null or blank input. */
  public static String normalize(String raw) {
    if (raw == null) {
      return "";
    }
    String collapsed = raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    return collapsed.length() > MAX_LENGTH ? collapsed.substring(0, MAX_LENGTH) : collapsed;
  }
}
